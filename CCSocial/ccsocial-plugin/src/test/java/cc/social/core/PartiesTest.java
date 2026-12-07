package cc.social.core;

import static org.junit.jupiter.api.Assertions.*;

import cc.social.Settings;
import cc.social.api.Answer;
import cc.social.api.Eligibility;
import cc.social.api.PartyView;
import cc.social.api.event.PartyDisbandEvent;
import cc.social.api.event.PartyLeaderChangedEvent;
import cc.social.api.event.PartyMemberLeaveEvent;
import cc.social.core.Parties.PStatus;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Automated: party rules with a fake world (no Bukkit). Parties are session-only and main-thread only. */
class PartiesTest {
    final Set<UUID> online = new HashSet<>();
    final Set<UUID> hidden = new HashSet<>();           // viewer cannot see them
    final Set<String> blocks = new HashSet<>();         // "a>b"
    final Set<UUID> notEligible = new HashSet<>();      // privacy says no
    final List<String> log = new ArrayList<>();
    long now = 1_000_000;
    Settings settings = Settings.defaults();
    Parties parties;

    UUID leader = id(), m1 = id(), m2 = id(), outsider = id();

    static UUID id() {
        return UUID.randomUUID();
    }

    @BeforeEach
    void setUp() {
        online.addAll(List.of(leader, m1, m2, outsider));
        parties = new Parties(() -> settings, () -> now, new Parties.Env() {
            public boolean online(UUID a) { return online.contains(a); }
            public boolean visibleTo(UUID viewer, UUID target) { return !hidden.contains(target); }
            public Eligibility eligibility(UUID inviter, UUID invitee) { return notEligible.contains(invitee) ? Eligibility.UNAVAILABLE : Eligibility.ALLOWED; }
            public Answer blockedEitherWay(UUID a, UUID b) { return blocks.contains(a + ">" + b) || blocks.contains(b + ">" + a) ? Answer.YES : Answer.NO; }
            public boolean hasBlocked(UUID blocker, UUID target) { return blocks.contains(blocker + ">" + target); }
        }, Sched.DIRECT, new Parties.Listener() {
            public void created(PartyView v) { log.add("created"); }
            public void joined(PartyView v, UUID m) { log.add("joined"); }
            public void left(PartyView v, UUID m, PartyMemberLeaveEvent.Reason r) { log.add("left:" + r); }
            public void leaderChanged(PartyView v, UUID o, UUID n, PartyLeaderChangedEvent.Reason r) { log.add("leader:" + r); }
            public void disbanded(UUID p, List<UUID> f, PartyDisbandEvent.Reason r) { log.add("disbanded:" + r); }
            public void inviteExpired(UUID a, UUID b) { log.add("expired"); }
        });
    }

    void join(UUID who) {
        assertTrue(parties.invite(leader, who).ok());
        assertTrue(parties.accept(who, leader).ok());
    }

    @Test
    void invitingCreatesThePartyAndAcceptingJoins() {
        assertTrue(parties.invite(leader, m1).ok());
        assertTrue(parties.isLeader(leader));
        assertEquals(1, parties.invitesFor(m1).size());
        Parties.Result r = parties.accept(m1, leader);
        assertTrue(r.ok());
        assertTrue(parties.sameParty(leader, m1));
        assertEquals(2, parties.viewOf(leader).orElseThrow().size());
        assertTrue(parties.invitesFor(m1).isEmpty());
    }

    @Test
    void cannotBeInTwoPartiesAndSelfInviteIsRejected() {
        join(m1);
        assertEquals(PStatus.ALREADY_IN_PARTY, parties.create(leader).status());
        assertEquals(PStatus.SELF, parties.invite(leader, leader).status());
        assertEquals(PStatus.ALREADY_MEMBER, parties.invite(leader, m1).status());
        UUID other = id();
        online.add(other);
        assertTrue(parties.invite(other, outsider).ok());
        assertTrue(parties.accept(outsider, other).ok());
        assertEquals(PStatus.TARGET_IN_PARTY, parties.invite(leader, outsider).status());
        assertEquals(PStatus.ALREADY_IN_PARTY, parties.accept(m1, other).status());
    }

    @Test
    void invitesExpireAfterSixtySeconds() {
        parties.invite(leader, m1);
        now += settings.inviteExpiryMillis - 1;
        assertEquals(1, parties.invitesFor(m1).size());
        now += 2;
        assertEquals(PStatus.NO_INVITE, parties.accept(m1, leader).status());
        assertFalse(parties.sameParty(leader, m1));
    }

    @Test
    void expiredInvitesAreSweptAndAnnounced() {
        parties.invite(leader, m1);
        now += settings.inviteExpiryMillis + 1;
        parties.sweep();
        assertTrue(log.contains("expired"));
    }

    @Test
    void declineRemovesTheInvite() {
        parties.invite(leader, m1);
        assertTrue(parties.decline(m1, leader).ok());
        assertEquals(PStatus.NO_INVITE, parties.accept(m1, leader).status());
        assertEquals(PStatus.NO_INVITE, parties.decline(m1, leader).status());
    }

    @Test
    void duplicateInviteIsRejected() {
        parties.invite(leader, m1);
        assertEquals(PStatus.ALREADY_INVITED, parties.invite(leader, m1).status());
    }

    @Test
    void capacityCountsPendingInvitesAndMembers() {
        settings = settingsWithMax(3);
        join(m1);
        assertTrue(parties.invite(leader, m2).ok());
        assertEquals(PStatus.PARTY_FULL, parties.invite(leader, outsider).status(), "member + member + pending = 3");
        assertTrue(parties.accept(m2, leader).ok());
        assertEquals(3, parties.viewOf(leader).orElseThrow().size());
    }

    @Test
    void onlyTheLeaderInvitesKicksPromotesAndDisbands() {
        join(m1);
        assertEquals(PStatus.NOT_LEADER, parties.invite(m1, outsider).status());
        assertEquals(PStatus.NOT_LEADER, parties.kick(m1, leader).status());
        assertEquals(PStatus.NOT_LEADER, parties.promote(m1, m1).status());
        assertEquals(PStatus.NOT_LEADER, parties.disband(m1).status());
        assertTrue(parties.sameParty(leader, m1));
    }

    @Test
    void memberInvitesWhenConfigured() {
        settings = settingsWith("party.members-can-invite", true);
        join(m1);
        assertTrue(parties.invite(m1, outsider).ok());
    }

    @Test
    void kickRemovesAndPromoteTransfersLeadership() {
        join(m1);
        join(m2);
        assertTrue(parties.promote(leader, m1).ok());
        assertTrue(parties.isLeader(m1));
        assertEquals(PStatus.NOT_LEADER, parties.kick(leader, m2).status());
        assertTrue(parties.kick(m1, m2).ok());
        assertFalse(parties.inParty(m2));
        assertTrue(log.contains("left:KICKED"));
        assertEquals(PStatus.NOT_MEMBER, parties.kick(m1, outsider).status());
        assertEquals(PStatus.SELF, parties.kick(m1, m1).status());
    }

    @Test
    void leaderLeavingPassesLeadershipToTheLongestMember() {
        join(m1);
        join(m2);
        assertTrue(parties.leave(leader).ok());
        assertTrue(parties.isLeader(m1), "oldest remaining member takes over");
        assertTrue(log.contains("leader:LEADER_LEFT"));
        assertTrue(parties.sameParty(m1, m2));
    }

    @Test
    void lastMemberLeavingDisbandsTheParty() {
        join(m1);
        parties.leave(m1);
        assertTrue(parties.inParty(leader), "leader alone still holds a party");
        parties.leave(leader);
        assertEquals(0, parties.partyCount());
        assertTrue(log.stream().anyMatch(l -> l.startsWith("disbanded:")));
        assertEquals(PStatus.NOT_IN_PARTY, parties.leave(leader).status());
    }

    @Test
    void disbandRemovesEveryone() {
        join(m1);
        assertTrue(parties.disband(leader).ok());
        assertFalse(parties.inParty(m1));
        assertFalse(parties.inParty(leader));
        assertTrue(log.contains("disbanded:DISBANDED_BY_LEADER"));
    }

    @Test
    void disconnectedMemberReturnsWithinGraceWithoutAnInvite() {
        join(m1);
        online.remove(m1);
        parties.onQuit(m1);
        assertTrue(parties.isDisconnected(m1));
        now += settings.graceMillis - 1000;
        parties.sweep();
        assertTrue(parties.inParty(m1));
        online.add(m1);
        parties.onReconnect(m1);
        assertFalse(parties.isDisconnected(m1));
        assertTrue(parties.sameParty(leader, m1));
    }

    @Test
    void disconnectedMemberIsRemovedAfterGrace() {
        join(m1);
        online.remove(m1);
        parties.onQuit(m1);
        now += settings.graceMillis + 1;
        parties.sweep();
        assertFalse(parties.inParty(m1));
        assertTrue(log.contains("left:DISCONNECT_TIMEOUT"));
    }

    @Test
    void disconnectedLeaderKeepsLeadershipDuringGraceThenHandsOver() {
        join(m1);
        join(m2);
        online.remove(leader);
        parties.onQuit(leader);
        parties.sweep();
        assertTrue(parties.isLeader(leader), "still the leader inside the grace window");
        now += settings.graceMillis + 1;
        parties.sweep();
        assertFalse(parties.inParty(leader));
        assertTrue(parties.isLeader(m1) || parties.isLeader(m2));
        assertTrue(log.contains("leader:GRACE_EXPIRED") || log.contains("leader:LEADER_LEFT"));
    }

    @Test
    void leaderHandoverSkipsOfflineMembersAndDisbandsWhenNoneEligible() {
        join(m1);
        online.remove(m1);
        parties.onQuit(m1);
        parties.leave(leader);
        // m1 is disconnected so cannot lead: nothing eligible
        assertEquals(0, parties.partyCount());
        assertTrue(log.contains("disbanded:NO_ELIGIBLE_LEADER") || log.stream().anyMatch(l -> l.startsWith("disbanded:")));
    }

    @Test
    void cannotPromoteAnOfflineMember() {
        join(m1);
        online.remove(m1);
        assertEquals(PStatus.TARGET_NOT_FOUND, parties.promote(leader, m1).status());
    }

    @Test
    void quittingInviteeLosesPendingInvites() {
        parties.invite(leader, m1);
        online.remove(m1);
        parties.onQuit(m1);
        assertTrue(parties.invitesFor(m1).isEmpty());
    }

    @Test
    void privacyBlockingAndVisibilityAllLookLikeUnavailableOrNotFound() {
        notEligible.add(m1);
        assertEquals(PStatus.UNAVAILABLE, parties.invite(leader, m1).status());
        hidden.add(m2);
        assertEquals(PStatus.TARGET_NOT_FOUND, parties.invite(leader, m2).status(), "hidden players look offline");
        online.remove(outsider);
        assertEquals(PStatus.TARGET_NOT_FOUND, parties.invite(leader, outsider).status(), "offline looks the same as hidden");
        assertEquals(0, parties.partyCount(), "a failed invite does not create a party");
    }

    @Test
    void blockedPairsCannotShareAParty() {
        blocks.add(m1 + ">" + m2);
        join(m1);
        assertTrue(parties.invite(leader, m2).status() == PStatus.UNAVAILABLE, "blocked either way against any member is generic 'unavailable'");
        assertFalse(parties.inParty(m2));
    }

    @Test
    void blockHappeningAfterInviteStopsAcceptance() {
        join(m1);
        parties.invite(leader, m2);
        blocks.add(m2 + ">" + m1);
        Parties.Result r = parties.accept(m2, leader);
        assertEquals(PStatus.UNAVAILABLE, r.status());
        assertFalse(parties.inParty(m2));
    }

    @Test
    void invitesAreRateLimited() {
        int n = settings.invitesPerMinute;
        List<UUID> targets = new ArrayList<>();
        for (int i = 0; i < n + 2; i++) {
            UUID t = id();
            online.add(t);
            targets.add(t);
        }
        settings = settingsWith("party.max-members", 14);
        int ok = 0;
        PStatus last = null;
        for (UUID t : targets) {
            last = parties.invite(leader, t).status();
            if (last == PStatus.OK) {
                ok++;
            }
        }
        assertEquals(PStatus.RATE_LIMITED, last);
        assertTrue(ok <= n);
        now += 61_000;
        assertTrue(parties.invite(leader, outsider).status() != PStatus.RATE_LIMITED);
    }

    @Test
    void shutdownDissolvesEverythingAndIsNotPersisted() {
        join(m1);
        parties.shutdown();
        assertEquals(0, parties.partyCount());
        assertEquals(0, parties.memberCount());
        assertTrue(log.contains("disbanded:SHUTDOWN"));
    }

    @Test
    void viewsAreImmutableSnapshots() {
        join(m1);
        PartyView v = parties.viewOf(leader).orElseThrow();
        assertThrows(UnsupportedOperationException.class, () -> v.members().add(outsider));
        join(m2);
        assertEquals(2, v.size(), "an old snapshot does not change");
    }

    // ---------------------------------------------------------------- helpers

    private static Settings settingsWithMax(int max) {
        return settingsWith("party.max-members", max);
    }

    private static Settings settingsWith(String key, Object value) {
        var cfg = new org.bukkit.configuration.file.YamlConfiguration();
        cfg.set(key, value);
        return Settings.from(cfg);
    }
}
