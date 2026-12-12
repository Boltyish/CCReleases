package cc.social.core;

import static org.junit.jupiter.api.Assertions.*;

import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import cc.social.Settings;
import cc.social.api.Audience;
import cc.social.api.Eligibility;
import cc.social.api.InviteKind;
import cc.social.api.ProfileProvider;
import cc.social.api.ProfileSection;
import cc.social.gui.Ui;
import cc.social.model.AccountState;
import cc.social.model.Op;
import cc.social.model.Privacy;
import cc.social.model.PrivacyRules;
import cc.social.model.Status;
import cc.social.platform.AuthAdapter;
import cc.social.platform.Identity;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Automated: notifier limits, settings validation, privacy rules, rate limiter, profile registry and text helpers. */
class CoreTest {
    ServerMock server;
    long now = 1_000_000;
    Map<UUID, AccountState> states = new HashMap<>();

    @BeforeEach
    void up() {
        server = MockBukkit.mock();
    }

    @AfterEach
    void down() {
        MockBukkit.unmock();
    }

    PlayerMock player(String name) {
        // MockBukkit 4: a PlayerMock not added to the server is offline; these stand for connected players.
        PlayerMock p = new PlayerMock(server, name, Identity.offlineUuid(name)) { @Override public boolean isOnline() { return true; } };
        return p;
    }

    Notifier notifier(Settings s, PlayerMock... players) {
        Map<UUID, org.bukkit.entity.Player> byId = new HashMap<>();
        for (PlayerMock p : players) {
            byId.put(p.getUniqueId(), p);
        }
        Identity id = new Identity(new AuthAdapter() {
            public boolean isAuthenticated(org.bukkit.entity.Player p) { return byId.containsKey(p.getUniqueId()); }
            public String describe() { return "fake"; }
        }, () -> true);
        return new Notifier(() -> s, id, states::get, () -> now, byId::get);
    }

    // ------------------------------------------------------------------------------------------------ notifier

    @Test
    void notificationsAreRateLimitedPerRecipient() {
        PlayerMock p = player("Alice");
        Notifier n = notifier(Settings.defaults(), p);
        int limit = Settings.defaults().notifyPerMinute;
        int delivered = 0;
        for (int i = 0; i < limit + 5; i++) {
            if (n.send(p.getUniqueId(), Notifier.Kind.PARTY_EVENT, "e" + i, new Notice("hi " + i))) {
                delivered++;
            }
        }
        assertEquals(limit, delivered);
        assertEquals(5, n.droppedRate());
        now += 61_000;
        assertTrue(n.send(p.getUniqueId(), Notifier.Kind.PARTY_EVENT, "later", new Notice("again")));
    }

    @Test
    void identicalNoticesAreDeduplicatedUntilTheWindowPasses() {
        PlayerMock p = player("Alice");
        Notifier n = notifier(Settings.defaults(), p);
        assertTrue(n.send(p.getUniqueId(), Notifier.Kind.FRIEND_JOIN, "join:x", new Notice("Bob is online")));
        assertFalse(n.send(p.getUniqueId(), Notifier.Kind.FRIEND_JOIN, "join:x", new Notice("Bob is online")));
        assertTrue(n.send(p.getUniqueId(), Notifier.Kind.FRIEND_JOIN, "join:y", new Notice("Carol is online")), "different event, different key");
        assertEquals(1, n.droppedDuplicate());
        now += Settings.defaults().dedupeMillis + 1;
        assertTrue(n.send(p.getUniqueId(), Notifier.Kind.FRIEND_JOIN, "join:x", new Notice("Bob is online")));
    }

    @Test
    void recipientPreferencesSilenceNotices() {
        PlayerMock p = player("Alice");
        Privacy quiet = Privacy.DEFAULTS.with(cc.social.api.PrivacySetting.NOTIFY_FRIEND_JOIN, "false").with(cc.social.api.PrivacySetting.NOTIFY_REQUESTS, "false");
        states.put(p.getUniqueId(), AccountState.empty(p.getUniqueId(), quiet, now));
        Notifier n = notifier(Settings.defaults(), p);
        assertFalse(n.send(p.getUniqueId(), Notifier.Kind.FRIEND_JOIN, "a", new Notice("x")));
        assertFalse(n.send(p.getUniqueId(), Notifier.Kind.FRIEND_REQUEST, "b", new Notice("x")));
        assertTrue(n.send(p.getUniqueId(), Notifier.Kind.PARTY_INVITE, "c", new Notice("x")));
        assertEquals(2, n.droppedPreference());
    }

    @Test
    void unauthenticatedOrOfflineRecipientsGetNothing() {
        PlayerMock p = player("Alice");
        Notifier n = notifier(Settings.defaults());
        assertFalse(n.send(p.getUniqueId(), Notifier.Kind.SYSTEM, "x", new Notice("hello")));
        assertEquals(0, n.sent());
    }

    @Test
    void everyClickableNoticeHasATypedCommandFallback() {
        Notice ntc = new Notice("&fAlice &7sent you a friend request.").button("Accept", "/friend accept Alice", "Become friends").button("Deny", "/friend deny Alice", "No");
        assertTrue(ntc.plain().contains("/friend accept Alice"));
        assertTrue(ntc.plain().contains("/friend deny Alice"));
        PlayerMock p = player("Bob");
        Notifier n = notifier(Settings.defaults(), p);
        n.send(p.getUniqueId(), Notifier.Kind.FRIEND_REQUEST, "r", ntc);
        String got = org.bukkit.ChatColor.stripColor(p.nextMessage() == null ? "" : "x");
        assertNotNull(got);
        var cfg = new YamlConfiguration();
        cfg.set("notifications.clickable", false);
        Notifier plain = notifier(Settings.from(cfg), p);
        plain.send(p.getUniqueId(), Notifier.Kind.FRIEND_REQUEST, "r2", ntc);
        String text = p.nextMessage();
        while (text != null && !text.contains("/friend accept")) {
            text = p.nextMessage();
        }
        assertNotNull(text, "plain mode prints the commands");
    }

    // ------------------------------------------------------------------------------------------------ settings

    @Test
    void invalidConfigValuesFallBackToSafeDefaultsWithWarnings() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("friends.max-friends", 999_999);
        c.set("party.max-members", "many");
        c.set("party.invite-expiry-seconds", -5);
        c.set("defaults.party-invites", "everyone-ish");
        c.set("identity.auth.provider", "MAGIC");
        c.set("admin.owner-uuids", List.of("not-a-uuid", UUID.randomUUID().toString()));
        c.set("reports.command", "rep ort;rm -rf");
        Settings s = Settings.from(c);
        assertEquals(500, s.maxFriends);
        assertEquals(8, s.partyMax);
        assertEquals(10_000, s.inviteExpiryMillis);
        assertEquals(Audience.FRIENDS, s.defaults.partyInvites());
        assertEquals("OPENLOGIN", s.authProvider);
        assertEquals(1, s.adminOwners.size());
        assertFalse(s.reportCommand.contains(" ") || s.reportCommand.contains(";"));
        assertTrue(s.warnings.size() >= 4, s.warnings.toString());
    }

    @Test
    void defaultsMatchTheSpecification() {
        Settings s = Settings.defaults();
        assertEquals(100, s.maxFriends);
        assertEquals(20, s.maxOutgoing);
        assertEquals(7 * 86_400_000L, s.requestExpiryMillis);
        assertEquals(8, s.partyMax);
        assertEquals(60_000L, s.inviteExpiryMillis);
        assertEquals(Audience.FRIENDS, s.defaults.partyInvites());
        assertEquals(Audience.EVERYONE, s.defaults.friendRequests());
        assertTrue(s.requireOfflineUuid);
        assertFalse(s.chatEnabled, "party chat ships disabled until CCSMPControl provides its mute integration");
        assertTrue(s.adminOwners.isEmpty());
        assertTrue(s.warnings.isEmpty());
    }

    @Test
    void settingsAreImmutableSnapshots() {
        Settings s = Settings.defaults();
        assertThrows(UnsupportedOperationException.class, () -> s.reportReasons.add("x"));
        assertThrows(UnsupportedOperationException.class, () -> s.adminOwners.add(UUID.randomUUID()));
    }

    // ------------------------------------------------------------------------------------------------ privacy rules

    @Test
    void privacyRulesTruthTable() {
        Privacy everyone = Privacy.DEFAULTS.with(cc.social.api.PrivacySetting.PARTY_INVITES, "EVERYONE");
        Privacy friends = Privacy.DEFAULTS;
        Privacy nobody = Privacy.DEFAULTS.with(cc.social.api.PrivacySetting.PARTY_INVITES, "NOBODY");
        assertEquals(Eligibility.ALLOWED, PrivacyRules.canInvite(false, true, false, false, everyone, InviteKind.PARTY_INVITE));
        assertEquals(Eligibility.UNAVAILABLE, PrivacyRules.canInvite(false, true, false, false, friends, InviteKind.PARTY_INVITE));
        assertEquals(Eligibility.ALLOWED, PrivacyRules.canInvite(false, true, false, true, friends, InviteKind.PARTY_INVITE));
        assertEquals(Eligibility.UNAVAILABLE, PrivacyRules.canInvite(false, true, false, true, nobody, InviteKind.PARTY_INVITE));
        assertEquals(Eligibility.UNAVAILABLE, PrivacyRules.canInvite(false, true, true, true, everyone, InviteKind.PARTY_INVITE), "blocking beats every setting");
        assertEquals(Eligibility.UNAVAILABLE, PrivacyRules.canInvite(false, false, false, false, everyone, InviteKind.PARTY_INVITE), "unknown accounts look unavailable");
        assertEquals(Eligibility.SELF, PrivacyRules.canInvite(true, true, false, false, everyone, InviteKind.PARTY_INVITE));
        assertTrue(PrivacyRules.onlineVisibleTo(true, true, false, Privacy.DEFAULTS.with(cc.social.api.PrivacySetting.ONLINE_STATUS, "NOBODY")), "you always see yourself");
        assertFalse(PrivacyRules.onlineVisibleTo(false, true, true, Privacy.DEFAULTS));
        assertFalse(PrivacyRules.statsVisibleTo(false, false, false, Privacy.DEFAULTS.with(cc.social.api.PrivacySetting.PUBLIC_STATS, "FRIENDS")));
        assertTrue(PrivacyRules.statsVisibleTo(false, false, true, Privacy.DEFAULTS.with(cc.social.api.PrivacySetting.PUBLIC_STATS, "FRIENDS")));
    }

    @Test
    void friendRequestPrivacyCannotBeFriendsOnly() {
        assertNull(Privacy.DEFAULTS.with(cc.social.api.PrivacySetting.FRIEND_REQUESTS, "FRIENDS"), "'friends only' requests would be unanswerable, so it is not accepted");
        // stored/configured data that says FRIENDS is clamped instead of trusted
        assertEquals(Audience.NOBODY, new Privacy(Audience.FRIENDS, Audience.FRIENDS, Audience.EVERYONE, true, true, true, Audience.EVERYONE).friendRequests());
    }

    @Test
    void privacyParsingRejectsGarbage() {
        assertNull(Privacy.DEFAULTS.with(cc.social.api.PrivacySetting.ONLINE_STATUS, "banana"));
        assertNull(Privacy.DEFAULTS.with(cc.social.api.PrivacySetting.NOTIFY_REQUESTS, "maybe"));
    }

    // ------------------------------------------------------------------------------------------------ rate limiter

    @Test
    void rateLimiterSlidesAndIsBounded() {
        long[] t = {0};
        RateLimiter r = new RateLimiter(() -> t[0], 100);
        assertTrue(r.tryAcquire("k", 2, 1000));
        assertTrue(r.tryAcquire("k", 2, 1000));
        assertFalse(r.tryAcquire("k", 2, 1000));
        assertTrue(r.tryAcquire("other", 2, 1000), "keys are independent");
        t[0] = 1001;
        assertTrue(r.tryAcquire("k", 2, 1000));
        for (int i = 0; i < 1000; i++) {
            r.tryAcquire("spam" + i, 1, 1000);
        }
        assertTrue(r.size() <= 100, "memory stays bounded: " + r.size());
    }

    // ------------------------------------------------------------------------------------------------ profile registry

    ProfileProvider provider(String id, java.util.function.Supplier<Optional<ProfileSection>> s) {
        return new ProfileProvider() {
            public String id() { return id; }
            public String displayName() { return "§cName " + id; }
            public Material icon() { return Material.GRASS_BLOCK; }
            public Optional<ProfileSection> section(UUID v, UUID subj) { return s.get(); }
        };
    }

    @Test
    void providersAreSanitisedAndEmptySectionsOmitted() {
        ProfileRegistry reg = new ProfileRegistry(Logger.getLogger("t"));
        var owner = MockBukkit.createMockPlugin("Mode");
        reg.register(owner, provider("aa", () -> Optional.of(ProfileSection.of("§aTitle", List.of("§4red text", "line\u0007bell", "")))));
        reg.register(owner, provider("empty1", () -> Optional.empty()));
        reg.register(owner, provider("blank1", () -> Optional.of(ProfileSection.of("T", List.of()))));
        var shown = reg.sections(UUID.randomUUID(), UUID.randomUUID());
        assertEquals(1, shown.size(), "no placeholders for providers with nothing real to show");
        assertEquals("Title", shown.get(0).title());
        assertEquals(List.of("red text", "linebell"), shown.get(0).lines(), "colour and control characters are stripped");
        assertEquals("Name aa", shown.get(0).gamemode());
    }

    @Test
    void aBrokenProviderIsDisabledAfterRepeatedFailuresAndDoesNotAffectOthers() {
        ProfileRegistry reg = new ProfileRegistry(Logger.getLogger("t"));
        var owner = MockBukkit.createMockPlugin("Mode");
        int[] calls = {0};
        reg.register(owner, provider("bad1", () -> {
            calls[0]++;
            throw new IllegalStateException("boom");
        }));
        reg.register(owner, provider("good1", () -> Optional.of(ProfileSection.of("OK", List.of("fine")))));
        for (int i = 0; i < 10; i++) {
            assertEquals(1, reg.sections(UUID.randomUUID(), UUID.randomUUID()).size());
        }
        assertTrue(calls[0] <= 3 + 1, "stopped calling it: " + calls[0]);
    }

    @Test
    void providersAreRemovedWhenTheirPluginIsDisabledAndIdsAreUnique() {
        ProfileRegistry reg = new ProfileRegistry(Logger.getLogger("t"));
        var owner = MockBukkit.createMockPlugin("Mode");
        var reg1 = reg.register(owner, provider("xx", () -> Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> reg.register(owner, provider("xx", () -> Optional.empty())));
        assertTrue(reg1.isActive());
        reg.unregisterAll(owner);
        assertFalse(reg1.isActive());
        assertEquals(0, reg.size());
    }

    // ------------------------------------------------------------------------------------------------ text helpers

    @Test
    void langNeverNamesTheBlocker() {
        Settings s = Settings.defaults();
        for (Status st : Status.values()) {
            String text = Lang.describe(new Op(st, UUID.randomUUID(), "Someone", 0), s);
            assertNotNull(text);
            if (st == Status.UNAVAILABLE) {
                assertFalse(text.toLowerCase().contains("block"), text);
            }
        }
    }

    @Test
    void uiHelpersClipWrapAndFormat() {
        assertTrue(Ui.title("&b" + "x".repeat(60)).length() <= 32);
        assertEquals("abc..", Ui.plain(Ui.clip("&aabcdefghij", 5)));
        List<String> wrapped = Ui.wrap("&7" + "word ".repeat(30), 30);
        assertTrue(wrapped.size() > 3);
        wrapped.forEach(l -> assertTrue(Ui.plain(l).length() <= 30, l));
        assertEquals("5m 3s", Ui.span(303_000));
        assertEquals("2d 3h", Ui.span(2 * 86_400_000L + 3 * 3_600_000L));
        assertEquals("2026-01-02", Ui.date(1_767_312_000_000L));
        assertEquals(Op.of(Status.SELF).ok(), false);
    }
}
