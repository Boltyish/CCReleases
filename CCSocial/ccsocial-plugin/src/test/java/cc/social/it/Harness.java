package cc.social.it;

import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import cc.social.Settings;
import cc.social.command.AdminCommand;
import cc.social.command.SocialCommands;
import cc.social.core.ProfileRegistry;
import cc.social.core.Sched;
import cc.social.core.SocialService;
import cc.social.gui.Gui;
import cc.social.gui.MenuListener;
import cc.social.platform.AuthAdapter;
import cc.social.platform.ChatGuard;
import cc.social.platform.Essentials;
import cc.social.platform.Identity;
import cc.social.platform.Reports;
import cc.social.platform.Titles;
import cc.social.platform.UpdatesBridge;
import cc.social.platform.Vanish;
import cc.social.storage.Storage;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;

/**
 * Mock-server fixture (MockBukkit 1.16, NOT a real Paper server). Wires the real CCSocial classes together with a fake login
 * plugin, in-memory clock and a synchronous scheduler so tests are deterministic. MockBukkit 1.5.2 cannot fire PlayerJoinEvent
 * against this Paper API build, so players are registered straight into its player list.
 */
final class Harness implements AutoCloseable {
    final ServerMock server;
    final Plugin owner;
    final Set<UUID> loggedIn = new HashSet<>();
    final List<Event> events = new ArrayList<>();
    final Logger log = Logger.getLogger("harness");
    final Storage storage;
    final SocialService svc;
    final Gui gui;
    final ChatGuard chatGuard;
    final SocialCommands commands;
    final ProfileRegistry profiles;
    final Identity identity;
    long now = 1_700_000_000_000L;
    volatile Settings settings;
    boolean vanishAll;

    Harness(Path dir, Settings s) {
        this.settings = s;
        server = MockBukkit.mock();
        owner = MockBukkit.createMockPlugin("Harness");
        cc.social.gui.Ui.init(new org.bukkit.NamespacedKey(owner, "menu"));
        storage = Storage.open(dir, false, log);
        AuthAdapter auth = new AuthAdapter() {
            public boolean isAuthenticated(org.bukkit.entity.Player p) { return loggedIn.contains(p.getUniqueId()); }
            public String describe() { return "fake login"; }
        };
        identity = new Identity(auth, () -> settings.requireOfflineUuid);
        Essentials essentials = new Essentials(n -> null);
        Vanish vanish = new Vanish(() -> null);
        chatGuard = new ChatGuard(() -> settings, n -> null, essentials, log);
        profiles = new ProfileRegistry(log);
        svc = new SocialService(() -> settings, storage, identity, vanish, chatGuard, Sched.DIRECT, () -> now, events::add, Bukkit::getPlayer, log);
        gui = new Gui(svc, () -> settings, new Titles(n -> null), new Reports(() -> settings, n -> null, n -> null), profiles);
        long[] clickClock = {0};
        server.getPluginManager().registerEvents(new MenuListener(() -> clickClock[0] += 1000), owner);
        AdminCommand admin = new AdminCommand(new AdminCommand.Context("test", svc, new Titles(n -> null), essentials, new UpdatesBridge(owner), profiles, List::of));
        commands = new SocialCommands(svc, gui, admin);
    }

    static Settings chatOn() {
        var cfg = new org.bukkit.configuration.file.YamlConfiguration();
        cfg.set("party.chat.enabled", true); // shipped default is false; chat tests opt in
        return Settings.from(cfg);
    }

    Harness(Path dir) {
        this(dir, chatOn());
    }

    /** A player with the canonical offline UUID, registered online (not yet logged in). */
    PlayerMock connect(String name) {
        UUID id = Identity.offlineUuid(name);
        PlayerMock p = new PlayerMock(server, name, id);
        // plugin.yml makes these default-true on a real server (verified in PluginLoadTest); the mock does not load plugin.yml here
        for (String node : List.of("ccsocial.use", "ccsocial.friends", "ccsocial.party", "ccsocial.party.chat", "ccsocial.profile", "ccsocial.block")) {
            p.addAttachment(owner, node, true);
        }
        // MockBukkit's metadata table throws on an unknown key (real Bukkit returns an empty list)
        p.setMetadata("vanished", new org.bukkit.metadata.FixedMetadataValue(owner, false));
        try {
            Field f = ServerMock.class.getDeclaredField("playerList");
            f.setAccessible(true);
            Object list = f.get(server);
            list.getClass().getMethod("addPlayer", PlayerMock.class).invoke(list, p);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return p;
    }

    /** Connected, logged in and handed to CCSocial, as the plugin's verification poll would do. */
    PlayerMock join(String name) {
        PlayerMock p = connect(name);
        loggedIn.add(p.getUniqueId());
        svc.onVerified(p);
        return p;
    }

    void quit(PlayerMock p) {
        svc.onQuit(p.getUniqueId());
        loggedIn.remove(p.getUniqueId());
        try {
            Field f = ServerMock.class.getDeclaredField("playerList");
            f.setAccessible(true);
            Object list = f.get(server);
            Field on = list.getClass().getDeclaredField("onlinePlayers");
            on.setAccessible(true);
            ((java.util.Collection<?>) on.get(list)).remove(p);   // a Set in MockBukkit 4, a List in 1.16
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Runs a command line as the sender through the real executor. */
    void run(org.bukkit.command.CommandSender who, String line) {
        String[] parts = line.startsWith("/") ? line.substring(1).split(" ") : line.split(" ");
        Command cmd = new Command(parts[0]) {
            @Override
            public boolean execute(org.bukkit.command.CommandSender s, String l, String[] a) {
                return false;
            }
        };
        commands.onCommand(who, cmd, parts[0], java.util.Arrays.copyOfRange(parts, 1, parts.length));
    }

    List<String> tab(org.bukkit.command.CommandSender who, String line) {
        String[] parts = (line.startsWith("/") ? line.substring(1) : line).split(" ", -1);
        Command cmd = new Command(parts[0]) {
            @Override
            public boolean execute(org.bukkit.command.CommandSender s, String l, String[] a) {
                return false;
            }
        };
        return commands.onTabComplete(who, cmd, parts[0], java.util.Arrays.copyOfRange(parts, 1, parts.length));
    }

    /** All chat lines a player received, colour codes stripped. */
    static List<String> said(org.mockbukkit.mockbukkit.command.MessageTarget p) {
        List<String> out = new ArrayList<>();
        String m;
        while ((m = p.nextMessage()) != null) {
            out.add(org.bukkit.ChatColor.stripColor(m));
        }
        return out;
    }

    static boolean anySays(List<String> lines, String needle) {
        return lines.stream().anyMatch(l -> l.toLowerCase().contains(needle.toLowerCase()));
    }

    @Override
    public void close() {
        MenuListener.closeAll();
        svc.parties().shutdown();
        svc.stop();
        storage.close();
        MockBukkit.unmock();
    }
}
