package cc.social.command;

import cc.social.Settings;
import cc.social.core.ProfileRegistry;
import cc.social.core.SocialService;
import cc.social.gui.Ui;
import cc.social.platform.Essentials;
import cc.social.platform.Titles;
import cc.social.platform.UpdatesBridge;
import cc.social.storage.Schema;
import cc.social.storage.Storage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * {@code /social admin ...}. Read-only diagnostics plus config reload. Output is limited to aggregate counts, versions and
 * health states: never player names, UUIDs, IP addresses, party contents, credentials, file contents or moderation data.
 *
 * <p>Who may use it: the console, or a player who holds {@code ccsocial.admin}, has a verified (authenticated, canonical-UUID)
 * session AND is listed in {@code admin.owner-uuids}. With an empty owner list only the console can use it. The permission
 * alone is never enough, so a mis-granted wildcard cannot expose diagnostics.
 */
public final class AdminCommand {
    public record Context(String version, SocialService svc, Titles titles, Essentials essentials, UpdatesBridge updates, ProfileRegistry profiles,
                          Supplier<List<String>> reloader) {
    }

    public static final List<String> SUBS = List.of("status", "diagnostics", "reload", "integrations", "storage", "migrations");

    private final Context ctx;

    public AdminCommand(Context ctx) {
        this.ctx = ctx;
    }

    public boolean allowed(CommandSender s) {
        if (!(s instanceof Player p)) {
            return true; // the console is the server owner
        }
        if (!p.hasPermission("ccsocial.admin")) {
            return false;
        }
        UUID id = ctx.svc().identity().verified(p).orElse(null);
        return id != null && ctx.svc().settings().adminOwners.contains(id);
    }

    public void run(CommandSender s, String[] args) {
        if (!allowed(s)) {
            send(s, "&cYou don't have permission to do that.");
            return;
        }
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(java.util.Locale.ROOT);
        switch (sub) {
            case "status" -> status(s);
            case "diagnostics", "diag" -> diagnostics(s);
            case "reload" -> reload(s);
            case "integrations", "integration" -> integrations(s);
            case "storage" -> storage(s);
            case "migrations", "migration" -> migrations(s);
            default -> send(s, "&7Usage: &e/social admin <" + String.join("|", SUBS) + ">");
        }
    }

    private void send(CommandSender s, String msg) {
        s.sendMessage(Ui.color(ctx.svc().settings().prefix + msg));
    }

    private void line(CommandSender s, String label, String value) {
        s.sendMessage(Ui.color("&8 - &7" + label + ": &f" + value));
    }

    private void status(CommandSender s) {
        SocialService svc = ctx.svc();
        send(s, "&bCCSocial &f" + ctx.version() + " &7status");
        line(s, "Service", svc.state().name());
        line(s, "Storage", svc.storage().health().name() + (svc.storage().available() ? "" : " (social features paused)"));
        line(s, "Account verification", svc.identity().authHealthy() ? "healthy" : "NOT healthy - social features are paused");
        line(s, "Online accounts loaded", String.valueOf(svc.cachedStates()));
        line(s, "Parties / members", svc.parties().partyCount() + " / " + svc.parties().memberCount());
        line(s, "Party chat", svc.chatGuard().readiness().ready() ? "enabled" : "disabled: " + svc.chatGuard().readiness().reason());
        line(s, "Profile providers", String.valueOf(ctx.profiles().size()));
        for (String w : svc.settings().warnings) {
            line(s, "Config warning", w);
        }
    }

    private void diagnostics(CommandSender s) {
        SocialService svc = ctx.svc();
        send(s, "&bCCSocial &7diagnostics");
        var n = svc.notifier();
        line(s, "Notices sent", String.valueOf(n.sent()));
        line(s, "Notices dropped (rate limit / duplicate / preference)", n.droppedRate() + " / " + n.droppedDuplicate() + " / " + n.droppedPreference());
        if (svc.storage().available()) {
            line(s, "DB queue depth", String.valueOf(svc.storage().db().queued()));
            line(s, "DB failures since start", String.valueOf(svc.storage().db().failures()));
            String err = svc.storage().db().lastError();
            line(s, "Last DB error", err == null || err.isEmpty() ? "none" : Ui.clip(err.replaceAll("[\\p{Cntrl}§]", " "), 100));
        }
        svc.counts().thenAccept(m -> {
            for (Map.Entry<String, Long> e : m.entrySet()) {
                line(s, "Total " + e.getKey(), String.valueOf(e.getValue()));
            }
        });
        line(s, "Account verification", svc.identity().describe());
        line(s, "Verification probe", svc.identity().probe());
    }

    private void reload(CommandSender s) {
        List<String> warnings;
        try {
            warnings = ctx.reloader().get();
        } catch (RuntimeException ex) {
            send(s, "&cReload failed: &7" + Ui.clip(String.valueOf(ex.getMessage()), 100) + " &c- the previous settings stay active.");
            return;
        }
        send(s, "&aConfiguration reloaded.");
        for (String w : warnings) {
            line(s, "Config warning", w);
        }
    }

    private void integrations(CommandSender s) {
        SocialService svc = ctx.svc();
        Settings st = svc.settings();
        send(s, "&bCCSocial &7integrations");
        line(s, "Login plugin", svc.identity().describe());
        line(s, "CCTitles", st.titlesEnabled ? ctx.titles().status() + (ctx.titles().rankApiAvailable() ? "" : " (public rank API not available)") : "disabled in config");
        line(s, "EssentialsX", st.essentialsEnabled ? ctx.essentials().describe() : "disabled in config");
        line(s, "Party chat moderation", svc.chatGuard().describe());
        line(s, "CCUpdates", st.updatesEnabled ? ctx.updates().status() : "disabled in config");
        line(s, "Profile providers", String.join(", ", ctx.profiles().ids()).isEmpty() ? "none registered" : String.join(", ", ctx.profiles().ids()));
        List<String> chat = svc.chatGuard().providerIds();
        line(s, "Chat restriction providers", chat.isEmpty() ? "none registered" : String.join(", ", chat));
    }

    private void storage(CommandSender s) {
        Storage st = ctx.svc().storage();
        send(s, "&bCCSocial &7storage");
        line(s, "Health", st.health().name() + (st.note().isEmpty() ? "" : " - " + Ui.clip(st.note(), 80)));
        line(s, "Database size", st.sizeBytes() / 1024 + " KiB");
        long b = st.newestBackupMillis();
        line(s, "Newest backup", b <= 0 ? "none yet" : Ui.span(System.currentTimeMillis() - b) + " ago");
        line(s, "Backups kept", String.valueOf(ctx.svc().settings().backupsKeep));
    }

    private void migrations(CommandSender s) {
        Storage st = ctx.svc().storage();
        send(s, "&bCCSocial &7migrations");
        line(s, "Schema version (database)", String.valueOf(st.schemaVersion()));
        line(s, "Schema version (this plugin)", String.valueOf(Schema.VERSION));
        line(s, "Migrations applied this start", String.valueOf(st.migrationsApplied()));
        List<String> ids = new ArrayList<>();
        for (Schema.Migration m : Schema.MIGRATIONS) {
            ids.add("v" + m.version() + " " + m.id());
        }
        line(s, "Known migrations", String.join(", ", ids));
    }
}
