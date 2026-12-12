package cc.social.it;

import static org.junit.jupiter.api.Assertions.*;

import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import cc.social.SocialPlugin;
import cc.social.api.Social;
import cc.social.api.SocialApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Mock-server (MockBukkit 1.16): the real plugin class, real plugin.yml and config.yml. NOT a real Paper server. */
class PluginLoadTest {
    ServerMock server;
    SocialPlugin plugin;

    @BeforeEach
    void up() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(SocialPlugin.class);
    }

    @AfterEach
    void down() {
        server.getPluginManager().disablePlugin(plugin); // cancels our repeating tasks; MockBukkit would otherwise wait on them forever
        MockBukkit.unmock();
    }

    @Test
    void pluginEnablesAndRegistersTheApiService() {
        assertTrue(plugin.isEnabled());
        SocialApi api = Social.api().orElseThrow();
        assertEquals(SocialApi.API_VERSION, api.apiVersion());
    }

    @Test
    void withoutALoginPluginTheServiceIsReadyButNobodyIsVerified() {
        SocialApi api = Social.api().orElseThrow();
        assertEquals(SocialApi.State.READY, api.state(), "storage is fine even though nobody can be verified");
        assertFalse(api.isInParty(java.util.UUID.randomUUID()));
    }

    @Test
    void allCommandsAreRegistered() {
        for (String c : new String[] {"social", "friend", "friends", "party", "pc", "profile"}) {
            assertNotNull(plugin.getCommand(c), c);
            assertNotNull(plugin.getCommand(c).getExecutor(), c);
        }
    }

    @Test
    void disableUnregistersTheServiceAndClosesStorage() {
        assertTrue(Social.api().isPresent());
        server.getPluginManager().disablePlugin(plugin);
        assertTrue(Social.api().isEmpty(), "the service is gone after disable");
    }

    @Test
    void permissionDefaultsAreSafe() {
        var perms = new java.util.HashMap<String, org.bukkit.permissions.Permission>();
        plugin.getDescription().getPermissions().forEach(p -> perms.put(p.getName(), p));
        var use = perms.get("ccsocial.use");
        assertEquals(org.bukkit.permissions.PermissionDefault.TRUE, use.getDefault());
        for (String child : new String[] {"ccsocial.friends", "ccsocial.party", "ccsocial.party.chat", "ccsocial.profile", "ccsocial.block"}) {
            assertTrue(use.getChildren().getOrDefault(child, false), child + " is granted by ccsocial.use");
        }
        var admin = perms.get("ccsocial.admin");
        assertEquals(org.bukkit.permissions.PermissionDefault.FALSE, admin.getDefault(), "admin is never granted by default");
        assertFalse(use.getChildren().containsKey("ccsocial.admin"));
        assertTrue(admin.getChildren().isEmpty());
        for (var perm : plugin.getDescription().getPermissions()) {
            assertFalse(perm.getName().contains("*"), "no wildcard permissions are declared");
            assertNotEquals(org.bukkit.permissions.PermissionDefault.OP, perm.getDefault());
        }
    }

    @Test
    void defaultConfigHasNoWarnings() {
        var s = cc.social.Settings.from(plugin.getConfig());
        assertTrue(s.warnings.isEmpty(), s.warnings.toString());
        assertEquals(100, s.maxFriends);
        assertEquals(8, s.partyMax);
    }
}
