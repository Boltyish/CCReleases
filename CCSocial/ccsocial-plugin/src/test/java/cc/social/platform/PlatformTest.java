package cc.social.platform;

import static org.junit.jupiter.api.Assertions.*;

import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import cc.social.Settings;
import cc.social.api.ChatRestrictionProvider;
import cc.social.api.ChatStatus;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Mock-server tests of the optional-plugin adapters: login discovery, EssentialsX, chat moderation gate, CCTitles. */
class PlatformTest {
    static final Logger LOG = Logger.getLogger("platform-test");
    ServerMock server;
    long clock = 0;

    @BeforeEach
    void up() {
        server = MockBukkit.mock();
        LoginPlugin.LOGGED_IN.clear();
        LoginPlugin.throwing = false;
        LoginPlugin.nullManager = false;
    }

    @AfterEach
    void down() {
        MockBukkit.unmock();
    }

    PlayerMock player(String name) {
        // MockBukkit 4: a PlayerMock not added to the server is offline; these stand for connected players.
        PlayerMock p = new PlayerMock(server, name, Identity.offlineUuid(name)) { @Override public boolean isOnline() { return true; } };
        p.setMetadata("vanished", new org.bukkit.metadata.FixedMetadataValue(MockBukkit.createMockPlugin("x" + name), false));
        return p;
    }

    LoginPlugin loginPlugin() {
        // Built directly rather than through MockBukkit.loadWith: MockBukkit 4 loads plugins as a generated subclass in the
        // unnamed package, and the login adapter (like the real server) looks for the API in the plugin class's own package.
        try {
            java.io.File dir = java.nio.file.Files.createTempDirectory("ccsocial-login-fake").toFile();
            dir.deleteOnExit();
            @SuppressWarnings("deprecation")
            LoginPlugin lp = new LoginPlugin(new org.bukkit.plugin.java.JavaPluginLoader(server),
                    new PluginDescriptionFile("plsjstlogin", "1.0", "cc.social.platform.LoginPlugin"), dir, new java.io.File(dir, "plsjstlogin.jar"));
            lp.setEnabled(true);
            return lp;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    OpenLoginAuth auth(Plugin... plugins) {
        return new OpenLoginAuth("plsjstlogin", () -> plugins, () -> clock, LOG);
    }

    // ------------------------------------------------------------------------------------------------ login adapter

    @Test
    void loginMethodIsDiscoveredByShapeAndAnswersFromTheRealCall() {
        LoginPlugin lp = loginPlugin();
        OpenLoginAuth a = auth(lp);
        PlayerMock p = player("Alice");
        assertFalse(a.isAuthenticated(p));
        LoginPlugin.LOGGED_IN.add("Alice");
        assertTrue(a.isAuthenticated(p));
        assertTrue(a.healthy());
        assertTrue(a.describe().contains("getLoginManager"), a.describe());
    }

    @Test
    void missingLoginPluginFailsClosedAndReportsUnhealthy() {
        OpenLoginAuth a = auth();
        assertFalse(a.isAuthenticated(player("Alice")));
        assertFalse(a.healthy());
        assertTrue(a.describe().contains("missing or disabled"));
    }

    @Test
    void aFailingLoginBackendNeverAuthenticatesAnyone() {
        LoginPlugin lp = loginPlugin();
        OpenLoginAuth a = auth(lp);
        LoginPlugin.LOGGED_IN.add("Alice");
        assertTrue(a.isAuthenticated(player("Alice")));
        LoginPlugin.throwing = true;
        assertFalse(a.isAuthenticated(player("Alice")), "an exception is never read as 'logged in'");
        assertFalse(a.healthy());
        LoginPlugin.throwing = false;
        assertTrue(a.isAuthenticated(player("Alice")), "recovers when the backend does");
    }

    @Test
    void anUnresolvableLoginApiIsRetriedOnlyAfterTheBackoff() {
        LoginPlugin lp = loginPlugin();
        LoginPlugin.nullManager = true;
        OpenLoginAuth a = auth(lp);
        assertFalse(a.isAuthenticated(player("Alice")));
        assertFalse(a.healthy());
        LoginPlugin.nullManager = false;
        LoginPlugin.LOGGED_IN.add("Alice");
        assertFalse(a.isAuthenticated(player("Alice")), "still inside the retry backoff");
        clock += 6_000;
        assertTrue(a.isAuthenticated(player("Alice")));
    }

    @Test
    void identityNeedsLoginAndTheCanonicalOfflineUuid() {
        LoginPlugin lp = loginPlugin();
        Identity id = new Identity(auth(lp), () -> true);
        PlayerMock good = player("Alice");
        LoginPlugin.LOGGED_IN.add("Alice");
        assertEquals(good.getUniqueId(), id.verified(good).orElseThrow());
        PlayerMock spoof = new PlayerMock(server, "Alice", UUID.randomUUID()) { @Override public boolean isOnline() { return true; } };
        assertTrue(id.verified(spoof).isEmpty(), "right name, wrong UUID: refused");
        Identity lenient = new Identity(auth(lp), () -> false);
        assertTrue(lenient.verified(spoof).isPresent(), "only when the operator turns the UUID rule off");
        LoginPlugin.LOGGED_IN.clear();
        assertTrue(id.verified(good).isEmpty());
        assertTrue(new Identity(AuthAdapter.NONE, () -> true).verified(good).isEmpty(), "provider NONE locks everything");
    }

    @Test
    void ipAddressesAreNeverConsulted() throws Exception {
        for (var m : Identity.class.getDeclaredMethods()) {
            assertFalse(m.getName().toLowerCase().contains("address"));
        }
        String src = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/cc/social/platform/Identity.java"));
        assertFalse(src.contains("getAddress"), "identity must never be derived from an IP address");
    }

    // ------------------------------------------------------------------------------------------------ Essentials

    public static final class FakeEssentials {
        public static boolean mutedFlag;
        public static boolean vanishedFlag;

        public FakeUser getUser(Player p) {
            return new FakeUser();
        }
    }

    public static final class FakeUser {
        public boolean isMuted() {
            return FakeEssentials.mutedFlag;
        }

        public boolean isVanished() {
            return FakeEssentials.vanishedFlag;
        }
    }

    @Test
    void essentialsMuteAndVanishAreReadThroughItsUserApi() {
        FakeEssentials fake = new FakeEssentials();
        Essentials e = new Essentials(n -> n.equals("Essentials") ? new PluginRef("Essentials", fake, true) : null);
        PlayerMock p = player("Alice");
        assertTrue(e.installed());
        assertTrue(e.muteVerifiable());
        FakeEssentials.mutedFlag = false;
        assertEquals(Boolean.FALSE, e.isMuted(p));
        FakeEssentials.mutedFlag = true;
        assertEquals(Boolean.TRUE, e.isMuted(p));
        FakeEssentials.vanishedFlag = true;
        assertTrue(e.isVanished(p));
        FakeEssentials.vanishedFlag = false;
        FakeEssentials.mutedFlag = false;
    }

    @Test
    void essentialsWithAnUnreadableApiIsReportedNotTrusted() {
        Essentials e = new Essentials(n -> new PluginRef("Essentials", new Object(), true));
        assertTrue(e.installed());
        assertFalse(e.muteVerifiable());
        assertNull(e.isMuted(player("Alice")), "unknown, never 'not muted'");
    }

    @Test
    void vanishFollowsMetadataEssentialsAndCanSee() {
        FakeEssentials fake = new FakeEssentials();
        Essentials e = new Essentials(n -> new PluginRef("Essentials", fake, true));
        Vanish v = new Vanish(() -> e);
        PlayerMock target = player("Bob");
        PlayerMock viewer = player("Alice");
        assertFalse(v.isVanished(target));
        FakeEssentials.vanishedFlag = true;
        assertTrue(v.isVanished(target));
        FakeEssentials.vanishedFlag = false;
        target.setMetadata("vanished", new org.bukkit.metadata.FixedMetadataValue(MockBukkit.createMockPlugin("y"), true));
        assertTrue(v.isVanished(target));
        assertTrue(v.hiddenFrom(viewer, target));
    }

    // ------------------------------------------------------------------------------------------------ chat moderation gate

    static Settings chatOn() {
        var cfg = new org.bukkit.configuration.file.YamlConfiguration();
        cfg.set("party.chat.enabled", true);
        return Settings.from(cfg);
    }

    ChatGuard guard(Settings s, Essentials e, java.util.function.Function<String, PluginRef> plugins) {
        return new ChatGuard(() -> s, plugins, e, LOG);
    }

    @Test
    void withNoModerationPluginsInstalledPartyChatIsReady() {
        ChatGuard g = guard(chatOn(), new Essentials(n -> null), n -> null);
        assertTrue(g.readiness().ready());
    }

    @Test
    void ccsmpcontrolInstalledWithoutAProviderKeepsPartyChatOff() {
        Plugin smp = MockBukkit.createMockPlugin("CCSMPControl");
        ChatGuard g = guard(chatOn(), new Essentials(n -> null), n -> n.equalsIgnoreCase("ccsmpcontrol") ? new PluginRef("CCSMPControl", smp, true) : null);
        assertFalse(g.readiness().ready());
        assertTrue(g.readiness().reason().contains("has not registered"));
        assertEquals(ChatStatus.UNKNOWN, g.status(player("Alice")), "fail closed");
        g.register(smp, new ChatRestrictionProvider() {
            public String id() { return "ccsmpcontrol"; }
            public ChatStatus chatStatus(UUID a) { return ChatStatus.ALLOWED; }
        });
        assertTrue(g.readiness().ready());
        assertEquals(ChatStatus.ALLOWED, g.status(player("Alice")));
    }

    @Test
    void aProviderRegisteredByAnotherPluginDoesNotSatisfyCcsmpcontrol() {
        Plugin smp = MockBukkit.createMockPlugin("CCSMPControl");
        Plugin other = MockBukkit.createMockPlugin("SomethingElse");
        ChatGuard g = guard(chatOn(), new Essentials(n -> null), n -> n.equalsIgnoreCase("ccsmpcontrol") ? new PluginRef("CCSMPControl", smp, true) : null);
        g.register(other, new ChatRestrictionProvider() {
            public String id() { return "impostor"; }
            public ChatStatus chatStatus(UUID a) { return ChatStatus.ALLOWED; }
        });
        assertFalse(g.readiness().ready());
    }

    @Test
    void mutedStateFromEssentialsOrAnyProviderWins() {
        FakeEssentials fake = new FakeEssentials();
        Essentials e = new Essentials(n -> n.equals("Essentials") ? new PluginRef("Essentials", fake, true) : null);
        ChatGuard g = guard(chatOn(), e, n -> n.equals("Essentials") ? new PluginRef("Essentials", fake, true) : null);
        Plugin owner = MockBukkit.createMockPlugin("Owner");
        PlayerMock p = player("Alice");
        assertEquals(ChatStatus.ALLOWED, g.status(p));
        FakeEssentials.mutedFlag = true;
        assertEquals(ChatStatus.MUTED, g.status(p));
        FakeEssentials.mutedFlag = false;
        var reg = g.register(owner, new ChatRestrictionProvider() {
            public String id() { return "mutes"; }
            public ChatStatus chatStatus(UUID a) { return ChatStatus.MUTED; }
        });
        assertEquals(ChatStatus.MUTED, g.status(p));
        assertThrows(IllegalArgumentException.class, () -> g.register(owner, new ChatRestrictionProvider() {
            public String id() { return "mutes"; }
            public ChatStatus chatStatus(UUID a) { return ChatStatus.ALLOWED; }
        }), "ids are unique");
        reg.unregister();
        assertEquals(ChatStatus.ALLOWED, g.status(p));
        g.register(owner, new ChatRestrictionProvider() {
            public String id() { return "p2"; }
            public ChatStatus chatStatus(UUID a) { return ChatStatus.MUTED; }
        });
        g.unregisterAll(owner);
        assertEquals(0, g.providerCount());
    }

    @Test
    void invalidProviderIdsAreRejected() {
        ChatGuard g = guard(chatOn(), new Essentials(n -> null), n -> null);
        Plugin owner = MockBukkit.createMockPlugin("Owner");
        assertThrows(IllegalArgumentException.class, () -> g.register(owner, new ChatRestrictionProvider() {
            public String id() { return "BAD ID!"; }
            public ChatStatus chatStatus(UUID a) { return ChatStatus.ALLOWED; }
        }));
    }

    @Test
    void partyChatIsOffByDefault() {
        assertFalse(guard(Settings.defaults(), new Essentials(n -> null), n -> null).readiness().ready());
    }

    @Test
    void disablingPartyChatInConfigTurnsItOff() {
        var cfg = new org.bukkit.configuration.file.YamlConfiguration();
        cfg.set("party.chat.enabled", false);
        ChatGuard g = guard(Settings.from(cfg), new Essentials(n -> null), n -> null);
        assertFalse(g.readiness().ready());
    }

    // ------------------------------------------------------------------------------------------------ CCTitles

    public static final class FakeTitleApi {
        public int apiVersion() { return 1; }
        public boolean isHealthy() { return true; }
        public java.util.Optional<String> equippedTitleId(UUID u) { return java.util.Optional.of("champ"); }
        public java.util.Optional<Info> title(String id) { return java.util.Optional.of(new Info()); }
    }

    public static final class Info {
        public String name() { return "Champion"; }
    }

    @Test
    void titlesAreReadOnlyAndOptional() {
        Titles absent = new Titles(n -> null);
        assertFalse(absent.ready());
        assertTrue(absent.equippedTitleName(UUID.randomUUID()).isEmpty());
        Titles t = new Titles(n -> n.equals(Titles.SERVICE) ? new FakeTitleApi() : null);
        assertTrue(t.ready());
        assertEquals("Champion", t.equippedTitleName(UUID.randomUUID()).orElseThrow());
        assertTrue(t.publicRank(UUID.randomUUID()).isEmpty(), "CCTitles 1.0.x has no public-rank API: never guessed");
        assertFalse(t.rankApiAvailable());
        Titles wrongVersion = new Titles(n -> new Object() {
            public int apiVersion() { return 9; }
            public boolean isHealthy() { return true; }
        });
        assertFalse(wrongVersion.ready());
    }

    // ------------------------------------------------------------------------------------------------ reports

    @Test
    void reportsRequireCcsmpcontrolToOwnTheCommand() {
        Plugin smp = MockBukkit.createMockPlugin("CCSMPControl");
        Settings s = Settings.defaults();
        Reports none = new Reports(() -> s, n -> null, n -> null);
        assertFalse(none.available());
        Reports wrongOwner = new Reports(() -> s, n -> new PluginRef("CCSMPControl", smp, true), n -> "SomeOtherPlugin");
        assertFalse(wrongOwner.available());
        Reports ok = new Reports(() -> s, n -> new PluginRef("CCSMPControl", smp, true), n -> "CCSMPControl");
        assertTrue(ok.available());
        assertFalse(ok.submit(player("Alice"), "bad name!", "x"), "names are validated");
        assertFalse(ok.submit(player("Alice"), "Bob", "   "), "empty reasons are refused");
    }

    @Test
    void pluginNamesAreMatchedLooselyButExactly() {
        assertEquals("ccsmpcontrol", Plugins.norm("CCSMPControl"));
        assertEquals("plsjstlogin", Plugins.norm("Pls-Jst_Login"));
        assertNotEquals(Plugins.norm("CCSMPControl2"), Plugins.norm("CCSMPControl"));
        assertNull(Plugins.LIVE.apply("definitely-not-installed"));
        assertNotNull(List.of(this));
    }
}
