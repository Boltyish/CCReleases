package cc.social.it;

import static cc.social.it.Harness.anySays;
import static cc.social.it.Harness.said;
import static org.junit.jupiter.api.Assertions.*;

import org.mockbukkit.mockbukkit.entity.PlayerMock;
import cc.social.Settings;
import cc.social.api.Answer;
import cc.social.api.ChatStatus;
import cc.social.api.FriendList;
import cc.social.api.event.FriendRequestCreatedEvent;
import cc.social.api.event.FriendshipCreatedEvent;
import cc.social.api.event.FriendshipRemovedEvent;
import cc.social.api.event.PartyCreatedEvent;
import cc.social.api.event.PartyDisbandEvent;
import cc.social.api.event.PartyMemberJoinEvent;
import cc.social.api.event.SocialPrivacyChangedEvent;
import cc.social.core.ApiImpl;
import cc.social.model.Status;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.metadata.FixedMetadataValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Mock-server tests (MockBukkit, fake login plugin) of commands, privacy, parties, events and persistence. Not a real Paper server. */
class ServiceIT {
    @TempDir
    Path dir;
    Harness h;
    PlayerMock alice, bob, carol;

    @BeforeEach
    void up() {
        h = new Harness(dir);
        alice = h.join("Alice");
        bob = h.join("Bob");
        carol = h.join("Carol");
    }

    @AfterEach
    void down() {
        h.close();
    }

    UUID id(PlayerMock p) {
        return p.getUniqueId();
    }

    void befriend(PlayerMock a, PlayerMock b) {
        h.run(a, "/friend add " + b.getName());
        h.run(b, "/friend accept " + a.getName());
        assertTrue(h.svc.stateOf(id(a)).orElseThrow().isFriend(id(b)));
        said(a);
        said(b);
    }

    // ------------------------------------------------------------------------------------------------ friends

    @Test
    void friendRequestFlowThroughCommands() {
        h.run(alice, "/friend add Bob");
        assertTrue(anySays(said(alice), "request"));
        List<String> bobMsgs = said(bob);
        assertTrue(anySays(bobMsgs, "Alice"), "the recipient is notified: " + bobMsgs);
        assertTrue(anySays(bobMsgs, "/friend accept"), "the notice always shows the typed command fallback");
        assertEquals(1, h.svc.stateOf(id(bob)).orElseThrow().incoming().size());

        h.run(bob, "/friend accept Alice");
        assertTrue(h.svc.stateOf(id(alice)).orElseThrow().isFriend(id(bob)));
        assertTrue(h.svc.stateOf(id(bob)).orElseThrow().isFriend(id(alice)));
        assertTrue(anySays(said(alice), "Bob"), "the sender learns the request was accepted");
        assertTrue(h.events.stream().anyMatch(e -> e instanceof FriendRequestCreatedEvent));
        assertTrue(h.events.stream().anyMatch(e -> e instanceof FriendshipCreatedEvent));
    }

    @Test
    void acceptWithoutNameUsesTheOnlyPendingRequest() {
        h.run(alice, "/friend add Bob");
        said(bob);
        h.run(bob, "/friend accept");
        assertTrue(h.svc.stateOf(id(bob)).orElseThrow().isFriend(id(alice)));
    }

    @Test
    void declineAndCancel() {
        h.run(alice, "/friend add Bob");
        h.run(bob, "/friend deny Alice");
        assertFalse(h.svc.stateOf(id(bob)).orElseThrow().isFriend(id(alice)));
        assertTrue(h.svc.stateOf(id(bob)).orElseThrow().incoming().isEmpty());
        h.now += 11 * 60_000L; // re-request cooldown
        h.run(alice, "/friend add Bob");
        h.run(alice, "/friend cancel Bob");
        assertTrue(h.svc.stateOf(id(bob)).orElseThrow().incoming().isEmpty());
    }

    @Test
    void removalIsMutualAndEmitsAnEvent() {
        befriend(alice, bob);
        h.run(alice, "/friend remove Bob");
        assertFalse(h.svc.stateOf(id(bob)).orElseThrow().isFriend(id(alice)));
        assertTrue(h.events.stream().anyMatch(e -> e instanceof FriendshipRemovedEvent r && r.getReason() == FriendshipRemovedEvent.Reason.REMOVED));
    }

    @Test
    void duplicatesSelfAndUnknownNamesGetClearMessages() {
        h.run(alice, "/friend add Alice");
        assertTrue(anySays(said(alice), "yourself"));
        h.run(alice, "/friend add Nobody");
        assertTrue(anySays(said(alice), "don't know a player"));
        h.run(alice, "/friend add Bob");
        said(alice);
        h.run(alice, "/friend add Bob");
        assertTrue(anySays(said(alice), "already"));
        assertEquals(1, h.svc.stateOf(id(bob)).orElseThrow().incoming().size());
    }

    @Test
    void invalidNamesAreRejectedBeforeAnyLookup() {
        h.run(alice, "/friend add ';DROP");
        assertTrue(anySays(said(alice), "valid"));
        h.run(alice, "/friend add " + "x".repeat(40));
        assertTrue(anySays(said(alice), "valid"));
    }

    @Test
    void favoritesPersistAndSortFirst() {
        befriend(alice, bob);
        befriend(alice, carol);
        h.run(alice, "/friend favorite Carol");
        var st = h.svc.stateOf(id(alice)).orElseThrow();
        assertTrue(st.friend(id(carol)).favorite());
        assertFalse(st.friend(id(bob)).favorite());
    }

    @Test
    void requestsAreRateLimitedPerSender() {
        h = rebuild(settingsWith("friends.requests-per-minute", 2));
        PlayerMock a = h.join("Alice");
        for (String n : List.of("Bob", "Carol", "Dave", "Erin")) {
            h.join(n);
        }
        h.run(a, "/friend add Bob");
        h.run(a, "/friend add Carol");
        said(a);
        h.run(a, "/friend add Dave");
        assertTrue(anySays(said(a), "slow down"));
        h.now += 61_000;
        h.run(a, "/friend add Dave");
        assertFalse(anySays(said(a), "slow down"));
    }

    @Test
    void expiredRequestsCannotBeAccepted() {
        h.run(alice, "/friend add Bob");
        h.now += 8L * 86_400_000L;
        h.run(bob, "/friend accept Alice");
        assertFalse(h.svc.stateOf(id(bob)).orElseThrow().isFriend(id(alice)));
    }

    // ------------------------------------------------------------------------------------------------ identity

    @Test
    void anUnauthenticatedPlayerCannotDoAnything() {
        PlayerMock eve = h.connect("Eve");
        h.run(eve, "/friend add Alice");
        assertTrue(anySays(said(eve), "log in"));
        assertTrue(h.svc.stateOf(id(eve)).isEmpty());
        h.run(eve, "/party create");
        assertTrue(anySays(said(eve), "log in"));
        h.run(eve, "/social");
        assertTrue(anySays(said(eve), "log in"));
        assertNull(eve.getOpenInventory().getTopInventory() == null ? null : eve.getOpenInventory().getTopInventory().getHolder() instanceof cc.social.gui.Menu m ? m : null);
    }

    @Test
    void aSpoofedUuidIsNotVerifiedEvenWhenLoggedIn() {
        PlayerMock fake = new PlayerMock(h.server, "Mallory", UUID.randomUUID()); // not the canonical offline UUID
        h.loggedIn.add(fake.getUniqueId());
        assertFalse(h.svc.identity().isVerified(fake));
        assertTrue(h.svc.identity().verified(fake).isEmpty());
    }

    @Test
    void loggingOutLocksTheAccountAtOnce() {
        befriend(alice, bob);
        h.loggedIn.remove(id(alice));
        h.run(alice, "/friend remove Bob");
        assertTrue(anySays(said(alice), "log in"));
        assertTrue(h.svc.stateOf(id(bob)).orElseThrow().isFriend(id(alice)), "nothing changed");
    }

    // ------------------------------------------------------------------------------------------------ blocking & privacy

    @Test
    void blockingRemovesFriendshipAndNeverRevealsItToTheBlockedPlayer() {
        befriend(alice, bob);
        h.run(alice, "/social block Bob");
        assertTrue(anySays(said(alice), "block"));
        assertFalse(h.svc.stateOf(id(bob)).orElseThrow().isFriend(id(alice)));
        h.run(bob, "/friend add Alice");
        List<String> msgs = said(bob);
        assertTrue(anySays(msgs, "unavailable") || anySays(msgs, "can't"), msgs.toString());
        assertFalse(anySays(msgs, "block"), "the blocked player is never told they were blocked: " + msgs);
        // party invites look the same as any other unavailable player
        h.run(bob, "/party invite Alice");
        assertFalse(anySays(said(bob), "block"));
        assertEquals(0, h.svc.parties().partyCount(), "a failed invite does not even create a party");
    }

    @Test
    void blockedPlayersCannotBeSeenOnlineByEachOther() {
        h.run(alice, "/social block Bob");
        assertEquals(Answer.YES, new ApiImpl(h.svc, h.profiles).isBlockedEitherWay(id(alice), id(bob)));
        assertEquals(Answer.YES, new ApiImpl(h.svc, h.profiles).isBlockedEitherWay(id(bob), id(alice)));
        assertFalse(h.svc.presence().visibleOnline(bob, id(alice)));
        assertFalse(h.svc.presence().visibleOnline(alice, id(bob)));
        assertTrue(h.svc.presence().visibleOnline(carol, id(alice)));
    }

    @Test
    void unblockRestoresNormalBehaviourWithoutRestoringFriendship() {
        befriend(alice, bob);
        h.run(alice, "/social block Bob");
        h.run(alice, "/social unblock Bob");
        assertFalse(h.svc.stateOf(id(alice)).orElseThrow().isFriend(id(bob)));
        h.run(bob, "/friend add Alice");
        assertEquals(1, h.svc.stateOf(id(alice)).orElseThrow().incoming().size());
    }

    @Test
    void friendRequestPrivacyNobodyBlocksRequestsGenerically() {
        h.svc.setPrivacy(id(bob), cc.social.api.PrivacySetting.FRIEND_REQUESTS, "NOBODY");
        h.run(alice, "/friend add Bob");
        List<String> msgs = said(alice);
        assertTrue(anySays(msgs, "unavailable") || anySays(msgs, "can't"), msgs.toString());
        assertTrue(h.svc.stateOf(id(bob)).orElseThrow().incoming().isEmpty());
        assertTrue(h.events.stream().anyMatch(e -> e instanceof SocialPrivacyChangedEvent));
    }

    @Test
    void partyInvitePrivacyFriendsOnlyIsTheDefault() {
        h.run(alice, "/party invite Bob");
        assertTrue(anySays(said(alice), "can't invite"));
        befriend(alice, bob);
        h.run(alice, "/party invite Bob");
        assertEquals(1, h.svc.parties().invitesFor(id(bob)).size());
    }

    @Test
    void onlineStatusNobodyHidesAPlayerFromEveryone() {
        befriend(alice, bob);
        assertTrue(h.svc.presence().visibleOnline(alice, id(bob)));
        h.svc.setPrivacy(id(bob), cc.social.api.PrivacySetting.ONLINE_STATUS, "NOBODY");
        assertFalse(h.svc.presence().visibleOnline(alice, id(bob)));
        assertFalse(h.tab(alice, "/profile ").contains("Bob"));
        // and a friends-only setting still shows them to friends but not strangers
        h.svc.setPrivacy(id(bob), cc.social.api.PrivacySetting.ONLINE_STATUS, "FRIENDS");
        assertTrue(h.svc.presence().visibleOnline(alice, id(bob)));
        assertFalse(h.svc.presence().visibleOnline(carol, id(bob)));
    }

    @Test
    void vanishedPlayersLookOfflineEverywhere() {
        bob.setMetadata("vanished", new FixedMetadataValue(h.owner, true));
        assertFalse(h.svc.presence().visibleOnline(alice, id(bob)));
        assertFalse(h.tab(alice, "/friend add ").contains("Bob"), "tab completion does not leak vanished players");
        assertFalse(h.tab(alice, "/party invite ").contains("Bob"));
        h.run(alice, "/party invite Bob");
        assertTrue(anySays(said(alice), "no player called"));
        assertEquals(0, h.svc.parties().partyCount());
        assertFalse(h.svc.visibleOnlineNames(alice).contains("Bob"));
    }

    @Test
    void tabCompletionNeverOffersUnverifiedPlayers() {
        h.connect("Eve");
        assertFalse(h.tab(alice, "/profile ").contains("Eve"), "a connected but not logged-in player is never offered");
        assertTrue(h.tab(alice, "/friend add ").containsAll(List.of("Bob", "Carol")));
    }

    // ------------------------------------------------------------------------------------------------ parties

    @Test
    void partyFlowThroughCommands() {
        befriend(alice, bob);
        h.run(alice, "/party invite Bob");
        assertTrue(anySays(said(bob), "/party accept"));
        h.run(bob, "/party accept");
        assertTrue(h.svc.parties().sameParty(id(alice), id(bob)));
        assertTrue(h.events.stream().anyMatch(e -> e instanceof PartyCreatedEvent));
        assertTrue(h.events.stream().anyMatch(e -> e instanceof PartyMemberJoinEvent));
        h.run(bob, "/party leave");
        assertFalse(h.svc.parties().inParty(id(bob)));
        h.run(alice, "/party disband");
        assertTrue(h.events.stream().anyMatch(e -> e instanceof PartyDisbandEvent));
    }

    @Test
    void partyChatReachesMembersOnlyAndHonoursBlocks() {
        befriend(alice, bob);
        befriend(alice, carol);
        h.run(alice, "/party invite Bob");
        h.run(bob, "/party accept");
        h.run(alice, "/party invite Carol");
        h.run(carol, "/party accept");
        PlayerMock dave = h.join("Dave");
        said(alice); said(bob); said(carol); said(dave);
        h.svc.block(id(bob), id(carol)); // blocked pair share a party only if it predates the block
        h.run(alice, "/pc hello team");
        assertTrue(anySays(said(alice), "hello team"));
        assertTrue(anySays(said(bob), "hello team"));
        assertFalse(anySays(said(dave), "hello"), "non-members never see party chat");
        h.now += 2000;
        h.run(bob, "/pc from bob");
        assertTrue(anySays(said(alice), "from bob"));
        assertFalse(anySays(said(carol), "from bob"), "a blocked pair does not exchange party chat");
    }

    @Test
    void partyChatRefusesMutedPlayersThroughARegisteredProvider() {
        befriend(alice, bob);
        h.run(alice, "/party invite Bob");
        h.run(bob, "/party accept");
        Set<UUID> muted = new java.util.HashSet<>(List.of(id(alice)));
        h.chatGuard.register(h.owner, new cc.social.api.ChatRestrictionProvider() {
            public String id() { return "harness"; }
            public ChatStatus chatStatus(UUID account) { return muted.contains(account) ? ChatStatus.MUTED : ChatStatus.ALLOWED; }
        });
        said(alice); said(bob);
        h.run(alice, "/pc muted message");
        assertTrue(anySays(said(alice), "muted"));
        assertFalse(anySays(said(bob), "muted message"));
        h.now += 2000;
        h.run(bob, "/pc fine");
        assertTrue(anySays(said(alice), "fine"));
    }

    @Test
    void partyChatFailsClosedWhenAProviderCannotAnswer() {
        befriend(alice, bob);
        h.run(alice, "/party invite Bob");
        h.run(bob, "/party accept");
        h.chatGuard.register(h.owner, new cc.social.api.ChatRestrictionProvider() {
            public String id() { return "broken"; }
            public ChatStatus chatStatus(UUID account) { throw new IllegalStateException("down"); }
        });
        said(alice); said(bob);
        h.run(alice, "/pc should not send");
        assertFalse(anySays(said(bob), "should not send"));
        assertTrue(anySays(said(alice), "unavailable") || anySays(said(alice), "can't") || anySays(said(alice), "could not"), "player is told: " + said(alice));
    }

    @Test
    void partyChatNeedsAParty() {
        h.run(alice, "/pc hello");
        assertTrue(anySays(said(alice), "not in a party"));
    }

    @Test
    void leaderDisconnectAndReconnectKeepsThePartyWithinGrace() {
        befriend(alice, bob);
        h.run(alice, "/party invite Bob");
        h.run(bob, "/party accept");
        h.quit(alice);
        assertTrue(h.svc.parties().isDisconnected(id(alice)));
        h.now += 60_000;
        h.svc.parties().sweep();
        assertTrue(h.svc.parties().inParty(id(alice)));
        PlayerMock again = h.join("Alice");
        assertFalse(h.svc.parties().isDisconnected(id(alice)));
        assertTrue(h.svc.parties().isLeader(id(alice)));
        assertTrue(h.svc.parties().sameParty(id(alice), id(bob)));
        assertNotNull(again);
    }

    @Test
    void leaderGraceExpiryHandsLeadershipToTheNextMember() {
        befriend(alice, bob);
        h.run(alice, "/party invite Bob");
        h.run(bob, "/party accept");
        h.quit(alice);
        h.now += 125_000;
        h.svc.parties().sweep();
        assertTrue(h.svc.parties().isLeader(id(bob)));
        assertFalse(h.svc.parties().inParty(id(alice)));
    }

    @Test
    void partiesDoNotSurviveARestart() {
        befriend(alice, bob);
        h.run(alice, "/party invite Bob");
        h.run(bob, "/party accept");
        h.close();
        h = new Harness(dir);
        alice = h.join("Alice");
        assertFalse(h.svc.parties().inParty(id(alice)), "parties are session-only by design");
    }

    // ------------------------------------------------------------------------------------------------ persistence, API, admin

    @Test
    void friendshipsBlocksAndPrivacySurviveARestart() {
        befriend(alice, bob);
        h.run(alice, "/friend favorite Bob");
        h.run(alice, "/social block Carol");
        h.svc.setPrivacy(id(alice), cc.social.api.PrivacySetting.PARTY_INVITES, "NOBODY");
        h.close();
        h = new Harness(dir);
        alice = h.join("Alice");
        var st = h.svc.stateOf(id(alice)).orElseThrow();
        assertTrue(st.isFriend(Harness.class.cast(h) == null ? null : cc.social.platform.Identity.offlineUuid("Bob")));
        assertTrue(st.friend(cc.social.platform.Identity.offlineUuid("Bob")).favorite());
        assertTrue(st.hasBlocked(cc.social.platform.Identity.offlineUuid("Carol")));
        assertEquals(cc.social.api.Audience.NOBODY, st.privacy().partyInvites());
    }

    @Test
    void apiExposesOnlyThePrivacySafeView() {
        befriend(alice, bob);
        befriend(alice, carol);
        ApiImpl api = new ApiImpl(h.svc, h.profiles);
        assertEquals(Answer.YES, api.areFriendsCached(id(alice), id(bob)));
        FriendList own = api.friendsOf(id(alice), id(alice));
        assertEquals(FriendList.Status.OK, own.status());
        assertEquals(2, own.friends().size());
        FriendList others = api.friendsOf(id(bob), id(alice));
        assertEquals(FriendList.Status.NOT_AUTHORIZED, others.status(), "nobody reads another player's friend list");
        assertTrue(others.friends().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> own.friends().add(id(carol)), "results are immutable");
    }

    @Test
    void friendshipsNeverImplyAnyPermission() {
        befriend(alice, bob);
        assertFalse(bob.hasPermission("ccsocial.admin"));
        assertFalse(alice.isOp());
    }

    @Test
    void adminCommandIsConsoleOrPinnedVerifiedOwnersOnly() {
        h.run(alice, "/social admin status");
        assertTrue(anySays(said(alice), "permission"));
        alice.addAttachment(h.owner, "ccsocial.admin", true);
        h.run(alice, "/social admin status");
        assertTrue(anySays(said(alice), "permission"), "the permission alone is not enough: the UUID must be pinned in config");

        h.close();
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("admin.owner-uuids", List.of(cc.social.platform.Identity.offlineUuid("Alice").toString()));
        h = new Harness(dir, Settings.from(cfg));
        alice = h.join("Alice");
        h.run(alice, "/social admin status");
        assertTrue(anySays(said(alice), "permission"), "pinned UUID without the permission node");
        alice.addAttachment(h.owner, "ccsocial.admin", true);
        h.run(alice, "/social admin status");
        List<String> out = said(alice);
        assertTrue(anySays(out, "status"), out.toString());
        assertTrue(anySays(out, "Storage"));
        h.loggedIn.remove(id(alice));
        h.run(alice, "/social admin status");
        assertTrue(anySays(said(alice), "permission"), "an unverified session loses admin access");
    }

    @Test
    void adminOutputContainsNoPlayerNamesOrUuids() {
        befriend(alice, bob);
        var console = new org.mockbukkit.mockbukkit.command.ConsoleCommandSenderMock();
        h.run(console, "/social admin diagnostics");
        h.run(console, "/social admin integrations");
        h.run(console, "/social admin storage");
        h.run(console, "/social admin migrations");
        h.run(console, "/social admin status");
        String text = String.join("\n", said(console));
        assertFalse(text.contains("Alice") || text.contains("Bob") || text.contains("Carol"), text);
        assertFalse(text.matches("(?s).*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}.*"));
        assertTrue(text.contains("friendships") || text.contains("Schema"));
    }

    @Test
    void storageOutageDegradesGracefullyInsteadOfCrashing() throws Exception {
        h.close();
        Path blocker = dir.resolve("file");
        java.nio.file.Files.writeString(blocker, "x");
        h = new Harness(blocker.resolve("sub"));
        assertEquals(cc.social.core.SocialService.State.DEGRADED, h.svc.state());
        PlayerMock a = h.join("Alice");
        h.join("Bob");
        h.run(a, "/friend add Bob");
        List<String> msgs = said(a);
        assertFalse(msgs.isEmpty(), "the player gets an answer, not silence");
        assertFalse(anySays(msgs, "exception"));
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private Harness rebuild(Settings s) {
        h.close();
        return new Harness(dir.resolve("again"), s);
    }

    private static Settings settingsWith(String key, Object value) {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set(key, value);
        return Settings.from(cfg);
    }
}
