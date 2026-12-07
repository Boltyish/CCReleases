package cc.social.core;

import cc.social.api.ProfileAction;
import cc.social.api.ProfileProvider;
import cc.social.api.ProfileSection;
import cc.social.api.Registration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.plugin.Plugin;

/** Registered gamemode profile providers. Their output is sanitised here so a provider can never break or widen a menu. */
public final class ProfileRegistry {
    /** A provider section after sanitising: plain text only, bounded size. */
    public record Shown(String providerId, String gamemode, Material icon, String title, List<String> lines, Optional<ProfileAction> action) {
    }

    private static final int MAX_FAILURES = 3;

    private static final class Entry {
        final Plugin owner;
        final ProfileProvider provider;
        int failures;
        boolean disabled;

        Entry(Plugin owner, ProfileProvider provider) {
            this.owner = owner;
            this.provider = provider;
        }
    }

    private final Map<String, Entry> providers = new ConcurrentHashMap<>();
    private final Logger log;

    public ProfileRegistry(Logger log) {
        this.log = log;
    }

    public Registration register(Plugin owner, ProfileProvider p) {
        String id = p.id();
        if (id == null || !id.matches("[a-z0-9_-]{2,24}")) {
            throw new IllegalArgumentException("provider id must match [a-z0-9_-]{2,24}");
        }
        Entry e = new Entry(owner, p);
        if (providers.putIfAbsent(id, e) != null) {
            throw new IllegalArgumentException("profile provider '" + id + "' is already registered");
        }
        log.info("[profile] provider registered: " + id + " (by " + owner.getName() + ")");
        return new Registration() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public boolean isActive() {
                return providers.get(id) == e && !e.disabled;
            }

            @Override
            public void unregister() {
                providers.remove(id, e);
            }
        };
    }

    public void unregisterAll(Plugin owner) {
        providers.entrySet().removeIf(en -> en.getValue().owner == owner);
    }

    public List<String> ids() {
        List<String> out = new ArrayList<>();
        providers.forEach((k, v) -> out.add(k + (v.disabled ? " (disabled after errors)" : "")));
        return out;
    }

    public int size() {
        return providers.size();
    }

    /** Sections for {@code subject} as seen by {@code viewer}; only real data, failures skipped. The CALLER has already enforced the stats-visibility setting. */
    public List<Shown> sections(UUID viewer, UUID subject) {
        List<Shown> out = new ArrayList<>();
        for (Map.Entry<String, Entry> en : providers.entrySet()) {
            Entry e = en.getValue();
            if (e.disabled) {
                continue;
            }
            try {
                Optional<ProfileSection> s = e.provider.section(viewer, subject);
                e.failures = 0;
                if (s == null || s.isEmpty() || s.get().lines().isEmpty()) {
                    continue; // nothing real to show: omit, never a placeholder
                }
                List<String> lines = new ArrayList<>();
                for (String l : s.get().lines()) {
                    if (lines.size() >= 8) {
                        break;
                    }
                    String clean = plain(l, 40);
                    if (!clean.isEmpty()) {
                        lines.add(clean);
                    }
                }
                if (lines.isEmpty()) {
                    continue;
                }
                Material icon = e.provider.icon();
                out.add(new Shown(en.getKey(), plain(e.provider.displayName(), 20), icon == null || !icon.isItem() ? Material.PAPER : icon,
                        plain(s.get().title(), 24), lines, s.get().action()));
            } catch (RuntimeException | LinkageError ex) {
                if (++e.failures >= MAX_FAILURES) {
                    e.disabled = true;
                    log.warning("[profile] provider '" + en.getKey() + "' disabled after repeated errors: " + ex);
                }
            }
        }
        return out;
    }

    /** Strips colour/format characters and control codes, then clips. */
    static String plain(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.replaceAll("§.?", "").replaceAll("[\\p{Cntrl}]", "").trim();
        return t.length() > max ? t.substring(0, max - 1) + "." : t;
    }
}
