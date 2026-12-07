package cc.social.platform;

import cc.social.Settings;
import java.util.function.Function;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;

/**
 * Abuse-report entry point. CCSMPControl owns reports ({@code /report <player> <reason>}); this class only runs that command
 * as the reporting player, with that player's own permissions, so CCSMPControl applies its normal checks, cooldowns and
 * audit. CCSocial can verify that the command exists and belongs to CCSMPControl; it cannot see whether CCSMPControl accepted
 * the report, so the player is told to read CCSMPControl's reply. Without CCSMPControl the report entry is shown as unavailable.
 */
public final class Reports {
    private final Supplier<Settings> settings;
    private final Function<String, PluginRef> plugins;
    private final Function<String, String> commandOwner;

    public Reports(Supplier<Settings> settings, Function<String, PluginRef> plugins) {
        this(settings, plugins, label -> {
            PluginCommand c = Bukkit.getPluginCommand(label);
            return c == null ? null : c.getPlugin().getName();
        });
    }

    public Reports(Supplier<Settings> settings, Function<String, PluginRef> plugins, Function<String, String> commandOwner) {
        this.settings = settings;
        this.plugins = plugins;
        this.commandOwner = commandOwner;
    }

    public boolean available() {
        return reason() == null;
    }

    /** Why reporting is unavailable, or null when it is available. */
    public String reason() {
        Settings s = settings.get();
        if (!s.reportsEnabled) {
            return "Reports are turned off in the CCSocial config.";
        }
        if (!s.smpControlEnabled) {
            return "The CCSMPControl integration is turned off.";
        }
        PluginRef ref = plugins.apply("CCSMPControl");
        if (ref == null || !ref.enabled()) {
            return "CCSMPControl is not running, so reports cannot be sent from here.";
        }
        String owner = commandOwner.apply(s.reportCommand);
        if (owner == null || !Plugins.norm(owner).equals("ccsmpcontrol")) {
            return "CCSMPControl's /" + s.reportCommand + " command was not found.";
        }
        return null;
    }

    /** Runs {@code /report <name> <reason>} as the player. True only means the command was handed to CCSMPControl. */
    public boolean submit(Player reporter, String subjectName, String reason) {
        if (!available() || !subjectName.matches("[A-Za-z0-9_.-]{1,24}")) {
            return false;
        }
        String clean = reason.replaceAll("[\\p{Cntrl}§]", "").trim();
        if (clean.isEmpty()) {
            return false;
        }
        return reporter.performCommand(settings.get().reportCommand + " " + subjectName + " [CCSocial] " + clean);
    }
}
