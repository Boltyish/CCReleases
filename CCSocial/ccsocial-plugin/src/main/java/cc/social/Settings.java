package cc.social;

import cc.social.api.Audience;
import cc.social.model.Privacy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;

/** Immutable, validated snapshot of config.yml. Invalid values fall back to the safe default and are listed in {@link #warnings}. */
public final class Settings {
    public final String prefix;
    public final int maxFriends;
    public final int maxOutgoing;
    public final int maxIncoming;
    public final int maxFavorites;
    public final int maxBlocked;
    public final long requestExpiryMillis;
    public final int requestsPerMinute;
    public final long reRequestCooldownMillis;
    public final int partyMax;
    public final long inviteExpiryMillis;
    public final long graceMillis;
    public final boolean membersCanInvite;
    public final int invitesPerMinute;
    public final boolean chatEnabled;
    public final int chatMaxLength;
    public final long chatMinIntervalMillis;
    public final boolean chatLogToConsole;
    public final List<String> chatRequiredSources;
    public final boolean clickable;
    public final int notifyPerMinute;
    public final long dedupeMillis;
    public final Privacy defaults;
    public final boolean requireOfflineUuid;
    public final String authProvider;
    public final String authPlugin;
    public final int loginWindowSeconds;
    public final boolean heads;
    public final boolean sounds;
    public final int searchMinChars;
    public final boolean titlesEnabled;
    public final boolean essentialsEnabled;
    public final boolean smpControlEnabled;
    public final boolean updatesEnabled;
    public final boolean reportsEnabled;
    public final String reportCommand;
    public final List<String> reportReasons;
    public final int backupsKeep;
    public final long backupIntervalMillis;
    public final int nameCacheSize;
    public final List<UUID> adminOwners;
    public final List<String> warnings;

    private Settings(ConfigurationSection c) {
        List<String> w = new ArrayList<>();
        prefix = str(c, "prefix", "&b&lSocial &8> &7", w);
        maxFriends = num(c, "friends.max-friends", 100, 1, 500, w);
        maxOutgoing = num(c, "friends.max-outgoing-requests", 20, 1, 100, w);
        maxIncoming = num(c, "friends.max-incoming-requests", 50, 1, 200, w);
        maxFavorites = num(c, "friends.max-favorites", 28, 0, 100, w);
        maxBlocked = num(c, "friends.max-blocked", 200, 1, 1000, w);
        requestExpiryMillis = num(c, "friends.request-expiry-days", 7, 1, 90, w) * 86_400_000L;
        requestsPerMinute = num(c, "friends.requests-per-minute", 6, 1, 60, w);
        reRequestCooldownMillis = num(c, "friends.re-request-cooldown-minutes", 10, 0, 1440, w) * 60_000L;
        partyMax = num(c, "party.max-members", 8, 2, 14, w);
        inviteExpiryMillis = num(c, "party.invite-expiry-seconds", 60, 10, 600, w) * 1000L;
        graceMillis = num(c, "party.disconnect-grace-seconds", 120, 10, 1800, w) * 1000L;
        membersCanInvite = bool(c, "party.members-can-invite", false);
        invitesPerMinute = num(c, "party.invites-per-minute", 10, 1, 60, w);
        chatEnabled = bool(c, "party.chat.enabled", false);
        chatMaxLength = num(c, "party.chat.max-length", 200, 20, 256, w);
        chatMinIntervalMillis = num(c, "party.chat.min-interval-ms", 800, 0, 10_000, w);
        chatLogToConsole = bool(c, "party.chat.log-to-console", false);
        chatRequiredSources = lower(c.getStringList("party.chat.required-moderation-sources"), List.of("essentials", "ccsmpcontrol"), c.contains("party.chat.required-moderation-sources"));
        clickable = bool(c, "notifications.clickable", true);
        notifyPerMinute = num(c, "notifications.max-per-minute", 8, 1, 60, w);
        dedupeMillis = num(c, "notifications.dedupe-seconds", 30, 1, 600, w) * 1000L;
        Privacy d = Privacy.DEFAULTS;
        Audience fr = Privacy.parseAudience(c.getString("defaults.friend-requests"), d.friendRequests());
        Audience pi = Privacy.parseAudience(c.getString("defaults.party-invites"), d.partyInvites());
        Audience os = Privacy.parseAudience(c.getString("defaults.online-status"), d.onlineStatus());
        Audience ps = Privacy.parseAudience(c.getString("defaults.public-stats"), d.publicStats());
        defaults = new Privacy(fr, pi, os, bool(c, "defaults.notify-friend-join", true), bool(c, "defaults.notify-requests", true),
                bool(c, "defaults.notify-party-invites", true), ps);
        requireOfflineUuid = bool(c, "identity.require-offline-uuid-match", true);
        String provider = str(c, "identity.auth.provider", "OPENLOGIN", w).toUpperCase(java.util.Locale.ROOT);
        if (!provider.equals("OPENLOGIN") && !provider.equals("NONE")) {
            w.add("identity.auth.provider must be OPENLOGIN or NONE; using OPENLOGIN");
            provider = "OPENLOGIN";
        }
        authProvider = provider;
        authPlugin = str(c, "identity.auth.plugin-name", "plsjstlogin", w);
        loginWindowSeconds = num(c, "identity.login-window-seconds", 300, 30, 1800, w);
        heads = bool(c, "gui.player-heads", true);
        sounds = bool(c, "gui.sounds", true);
        searchMinChars = num(c, "gui.search-min-chars", 2, 1, 16, w);
        titlesEnabled = bool(c, "integrations.cctitles.enabled", true);
        essentialsEnabled = bool(c, "integrations.essentials.enabled", true);
        smpControlEnabled = bool(c, "integrations.ccsmpcontrol.enabled", true);
        updatesEnabled = bool(c, "integrations.ccupdates.enabled", true);
        reportsEnabled = bool(c, "reports.enabled", true);
        reportCommand = str(c, "reports.command", "report", w).replaceAll("[^A-Za-z0-9_:-]", "");
        List<String> reasons = new ArrayList<>();
        for (String r : c.getStringList("reports.reasons")) {
            String t = r == null ? "" : r.replaceAll("[\\p{Cntrl}§&]", "").trim();
            if (!t.isEmpty() && t.length() <= 40 && reasons.size() < 7) {
                reasons.add(t);
            }
        }
        reportReasons = reasons.isEmpty() ? List.of("Harassment in invites or requests", "Spam", "Inappropriate name", "Other") : List.copyOf(reasons);
        backupsKeep = num(c, "storage.backups-keep", 5, 1, 50, w);
        backupIntervalMillis = num(c, "storage.backup-interval-hours", 24, 1, 720, w) * 3_600_000L;
        nameCacheSize = num(c, "storage.name-cache-size", 2048, 128, 20_000, w);
        List<UUID> owners = new ArrayList<>();
        for (String s : c.getStringList("admin.owner-uuids")) {
            try {
                owners.add(UUID.fromString(s.trim()));
            } catch (IllegalArgumentException e) {
                w.add("admin.owner-uuids: ignored invalid UUID");
            }
        }
        adminOwners = List.copyOf(owners);
        warnings = List.copyOf(w);
    }

    public static Settings from(ConfigurationSection c) {
        return new Settings(c);
    }

    public static Settings defaults() {
        return new Settings(new org.bukkit.configuration.file.YamlConfiguration());
    }

    private static String str(ConfigurationSection c, String k, String def, List<String> w) {
        String v = c.getString(k);
        if (v == null) {
            return def;
        }
        return v;
    }

    private static boolean bool(ConfigurationSection c, String k, boolean def) {
        return c.isBoolean(k) ? c.getBoolean(k) : def;
    }

    private static int num(ConfigurationSection c, String k, int def, int min, int max, List<String> w) {
        if (!c.contains(k)) {
            return def;
        }
        if (!c.isInt(k)) {
            w.add(k + " must be a whole number; using " + def);
            return def;
        }
        int v = c.getInt(k);
        if (v < min || v > max) {
            w.add(k + "=" + v + " is outside " + min + ".." + max + "; using " + Math.max(min, Math.min(max, v)));
            return Math.max(min, Math.min(max, v));
        }
        return v;
    }

    private static List<String> lower(List<String> in, List<String> def, boolean present) {
        if (!present) {
            return def;
        }
        List<String> out = new ArrayList<>();
        for (String s : in) {
            if (s != null && !s.isBlank()) {
                out.add(s.trim().toLowerCase(java.util.Locale.ROOT));
            }
        }
        return List.copyOf(out);
    }
}
