package cc.social;

import cc.social.api.SocialApi;
import cc.social.command.AdminCommand;
import cc.social.command.SocialCommands;
import cc.social.core.ApiImpl;
import cc.social.core.ProfileRegistry;
import cc.social.core.Sched;
import cc.social.core.SocialService;
import cc.social.gui.Gui;
import cc.social.gui.MenuListener;
import cc.social.gui.Ui;
import cc.social.platform.AuthAdapter;
import cc.social.platform.ChatGuard;
import cc.social.platform.Essentials;
import cc.social.platform.Identity;
import cc.social.platform.OpenLoginAuth;
import cc.social.platform.Plugins;
import cc.social.platform.Reports;
import cc.social.platform.Titles;
import cc.social.platform.UpdatesBridge;
import cc.social.platform.Vanish;
import cc.social.storage.Storage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Composition root. Startup order: config, storage, adapters, service, API registration, listeners, commands, tasks. Shutdown
 * is the reverse and always leaves the database closed cleanly. A storage or login-plugin problem never stops the plugin from
 * enabling: social features pause (DEGRADED) and the admin command reports why.
 */
// Not final only because MockBukkit 4 (the Paper 1.21.11 test server) loads a plugin through a generated subclass.
public class SocialPlugin extends JavaPlugin implements Listener {
    private volatile Settings settings = Settings.defaults();
    private Storage storage;
    private SocialService service;
    private Gui gui;
    private ProfileRegistry profiles;
    private ChatGuard chatGuard;
    private Identity identity;
    private UpdatesBridge updates;
    private ApiImpl api;
    private final Set<UUID> active = new HashSet<>();
    private final Map<UUID, Long> joinedAt = new HashMap<>();
    private final List<BukkitTask> tasks = new ArrayList<>();
    private int updateAttempts;
    private long tick;

    public SocialPlugin() {
        super();
    }

    /** Used by the mock-server tests (MockBukkit) to construct the plugin without a class loader. */
    protected SocialPlugin(org.bukkit.plugin.java.JavaPluginLoader loader, org.bukkit.plugin.PluginDescriptionFile description,
                           java.io.File dataFolder, java.io.File file) {
        super(loader, description, dataFolder, file);
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadSettings();
        for (String w : settings.warnings) {
            getLogger().warning("[config] " + w);
        }
        Ui.init(new NamespacedKey(this, "menu"));

        storage = Storage.open(getDataFolder().toPath(), true, getLogger());
        if (!storage.available()) {
            getLogger().severe("[storage] social features are PAUSED: " + storage.note());
        }
        AuthAdapter auth = settings.authProvider.equals("NONE") ? AuthAdapter.NONE : new OpenLoginAuth(settings.authPlugin, getLogger());
        identity = new Identity(auth, () -> settings.requireOfflineUuid);
        Essentials essentials = new Essentials(Plugins.LIVE);
        Vanish vanish = new Vanish(() -> settings.essentialsEnabled ? essentials : null);
        chatGuard = new ChatGuard(() -> settings, Plugins.LIVE, essentials, getLogger());
        Titles titles = new Titles();
        Reports reports = new Reports(() -> settings, Plugins.LIVE, name -> {
            org.bukkit.command.PluginCommand c = Bukkit.getPluginCommand(name);
            return c == null ? null : c.getPlugin().getName();
        });
        profiles = new ProfileRegistry(getLogger());
        updates = new UpdatesBridge(this);

        service = new SocialService(() -> settings, storage, identity, vanish, chatGuard, bukkitSched(), System::currentTimeMillis,
                e -> Bukkit.getPluginManager().callEvent(e), Bukkit::getPlayer, getLogger());
        gui = new Gui(service, () -> settings, titles, reports, profiles);
        api = new ApiImpl(service, profiles);
        getServer().getServicesManager().register(SocialApi.class, api, this, ServicePriority.Normal);

        MenuListener menus = new MenuListener();
        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(this, this);

        AdminCommand admin = new AdminCommand(new AdminCommand.Context(getDescription().getVersion(), service, titles, essentials, updates, profiles, this::reloadFromCommand));
        SocialCommands commands = new SocialCommands(service, gui, admin);
        for (String name : List.of("social", "friend", "friends", "party", "pc", "profile")) {
            PluginCommand c = getCommand(name);
            if (c != null) {
                c.setExecutor(commands);
                c.setTabCompleter(commands);
            }
        }

        // Players who were online before enable (a /reload) are verified by the next poll.
        tasks.add(Bukkit.getScheduler().runTaskTimer(this, this::pollVerification, 20L, 20L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(this, this::maintenance, 20L * 60, 20L * 60 * 5));
        tasks.add(Bukkit.getScheduler().runTaskTimer(this, this::registerUpdates, 100L, 20L * 30));
        getLogger().info("CCSocial " + getDescription().getVersion() + " enabled (" + service.state() + "). Login check: " + identity.describe());
    }

    @Override
    public void onDisable() {
        for (BukkitTask t : tasks) {
            t.cancel();
        }
        tasks.clear();
        if (gui != null) {
            gui.closeAll();
        }
        if (service != null) {
            service.parties().shutdown();
            service.stop();
        }
        getServer().getServicesManager().unregisterAll(this);
        if (storage != null) {
            storage.close();
        }
        active.clear();
        joinedAt.clear();
    }

    private Sched bukkitSched() {
        return new Sched() {
            @Override
            public void main(Runnable r) {
                if (Bukkit.isPrimaryThread()) {
                    r.run();
                } else if (isEnabled()) {
                    Bukkit.getScheduler().runTask(SocialPlugin.this, r);
                }
            }

            @Override
            public Task repeat(Runnable r, long periodTicks) {
                BukkitTask t = Bukkit.getScheduler().runTaskTimer(SocialPlugin.this, r, periodTicks, periodTicks);
                return t::cancel;
            }

            @Override
            public Task later(Runnable r, long delayTicks) {
                BukkitTask t = Bukkit.getScheduler().runTaskLater(SocialPlugin.this, r, delayTicks);
                return t::cancel;
            }
        };
    }

    // ------------------------------------------------------------------------------------------------ configuration

    private void reloadSettings() {
        reloadConfig();
        settings = Settings.from(getConfig());
    }

    private List<String> reloadFromCommand() {
        Settings before = settings;
        reloadSettings();
        List<String> out = new ArrayList<>(settings.warnings);
        if (!before.authProvider.equals(settings.authProvider) || !before.authPlugin.equals(settings.authPlugin)) {
            out.add("identity.auth.* changed: restart the server to apply");
        }
        if (before.titlesEnabled != settings.titlesEnabled || before.updatesEnabled != settings.updatesEnabled) {
            out.add("integrations.* changed: some parts apply after a restart");
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------------ connection lifecycle

    /** Social features are bound to the verified account, so polling the login state is what "joins" a player to CCSocial. */
    private void pollVerification() {
        if (service == null) {
            return;
        }
        tick++;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            joinedAt.putIfAbsent(id, now);
            if (active.contains(id)) {
                continue;
            }
            boolean old = now - joinedAt.get(id) > settings.loginWindowSeconds * 1000L;
            if (old && tick % 5 != 0) {
                continue; // long-unverified players are re-checked less often
            }
            if (identity.verified(p).isPresent()) {
                active.add(id);
                service.onVerified(p);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        joinedAt.remove(id);
        if (active.remove(id) && service != null) {
            service.onQuit(id);
        }
    }

    /** A plugin that registered a provider must not leave a dangling reference when it is disabled. */
    @EventHandler
    public void onPluginDisable(PluginDisableEvent e) {
        if (e.getPlugin() == this || profiles == null) {
            return;
        }
        profiles.unregisterAll(e.getPlugin());
        chatGuard.unregisterAll(e.getPlugin());
    }

    // ------------------------------------------------------------------------------------------------ maintenance

    private void maintenance() {
        if (service == null || !storage.available()) {
            return;
        }
        service.purgeExpired();
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> storage.scheduledBackup(settings.backupIntervalMillis, settings.backupsKeep));
    }

    private void registerUpdates() {
        if (updates == null || !settings.updatesEnabled || updates.isRegistered() || ++updateAttempts > 10) {
            return;
        }
        // CCUpdates entries and changelogs keep the version without the "-mc1.21.11" build suffix, so the 1.21.11 build updates the existing entry.
        updates.registerInDevelopment(getDescription().getVersion().replaceFirst("-mc[0-9.]+$", ""), List.of(
                "Persistent friends with requests, favorites and privacy controls.",
                "Session parties with invitations, leader handover and party chat.",
                "Interactive profiles with gamemode sections and a public API for other plugins."));
    }
}
