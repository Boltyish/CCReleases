package cc.social.platform;

import cc.social.Settings;
import cc.social.api.ChatRestrictionProvider;
import cc.social.api.ChatStatus;
import cc.social.api.Registration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Party chat is only allowed while EVERY installed moderation source can be verified: EssentialsX through its user API, and
 * every other required source (CCSMPControl by default) through a registered {@link ChatRestrictionProvider}. If an installed
 * source cannot be verified, party chat is disabled (and says why); there is no bypass, and no way to turn the check off.
 */
public final class ChatGuard {
    public record Readiness(boolean ready, String reason) {
    }

    private record Entry(Plugin owner, ChatRestrictionProvider provider) {
    }

    private final Supplier<Settings> settings;
    private final Function<String, PluginRef> plugins;
    private final Essentials essentials;
    private final Logger log;
    private final Map<String, Entry> providers = new ConcurrentHashMap<>();

    public ChatGuard(Supplier<Settings> settings, Function<String, PluginRef> plugins, Essentials essentials, Logger log) {
        this.settings = settings;
        this.plugins = plugins;
        this.essentials = essentials;
        this.log = log;
    }

    public Registration register(Plugin owner, ChatRestrictionProvider p) {
        String id = p.id();
        if (id == null || !id.matches("[a-z0-9_-]{2,24}")) {
            throw new IllegalArgumentException("provider id must match [a-z0-9_-]{2,24}");
        }
        Entry e = new Entry(owner, p);
        if (providers.putIfAbsent(id, e) != null) {
            throw new IllegalArgumentException("chat restriction provider '" + id + "' is already registered");
        }
        log.info("[chat] moderation provider registered: " + id + " (by " + owner.getName() + ")");
        return new Registration() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public boolean isActive() {
                return providers.get(id) == e;
            }

            @Override
            public void unregister() {
                providers.remove(id, e);
            }
        };
    }

    public void unregisterAll(Plugin owner) {
        providers.entrySet().removeIf(en -> en.getValue().owner() == owner);
    }

    public int providerCount() {
        return providers.size();
    }

    public List<String> providerIds() {
        return new ArrayList<>(providers.keySet());
    }

    public Readiness readiness() {
        Settings s = settings.get();
        if (!s.chatEnabled) {
            return new Readiness(false, "party chat is disabled in config.yml");
        }
        List<String> problems = new ArrayList<>();
        for (String src : s.chatRequiredSources) {
            if (src.equals("essentials")) {
                if (essentials.installed() && !essentials.muteVerifiable()) {
                    problems.add("EssentialsX is installed but its mute state cannot be read (" + essentials.describe() + ")");
                }
                continue;
            }
            PluginRef ref = plugins.apply(src);
            if (ref == null || !ref.enabled()) {
                continue; // not installed: it cannot mute anyone
            }
            boolean has = providers.values().stream().anyMatch(en -> Plugins.norm(en.owner().getName()).equals(Plugins.norm(ref.name())));
            if (!has) {
                problems.add(ref.name() + " is installed but has not registered a chat-restriction provider with CCSocial");
            }
        }
        return problems.isEmpty() ? new Readiness(true, "ok") : new Readiness(false, String.join("; ", problems));
    }

    /** Fails closed: anything unverifiable is {@link ChatStatus#UNKNOWN}. */
    public ChatStatus status(Player p) {
        if (!readiness().ready()) {
            return ChatStatus.UNKNOWN;
        }
        ChatStatus worst = ChatStatus.ALLOWED;
        if (settings.get().chatRequiredSources.contains("essentials") && essentials.installed()) {
            Boolean m = essentials.isMuted(p);
            if (m == null) {
                worst = ChatStatus.UNKNOWN;
            } else if (m) {
                return ChatStatus.MUTED;
            }
        }
        for (Entry e : providers.values()) {
            ChatStatus st;
            try {
                st = e.provider().chatStatus(p.getUniqueId());
            } catch (RuntimeException | LinkageError ex) {
                st = ChatStatus.UNKNOWN;
            }
            if (st == null) {
                st = ChatStatus.UNKNOWN;
            }
            if (st == ChatStatus.MUTED) {
                return ChatStatus.MUTED;
            }
            if (st == ChatStatus.UNKNOWN) {
                worst = ChatStatus.UNKNOWN;
            }
        }
        return worst;
    }

    public String describe() {
        Readiness r = readiness();
        return (r.ready() ? "READY" : "DISABLED") + " - " + r.reason() + "; sources=" + settings.get().chatRequiredSources.stream().map(s -> s.toLowerCase(Locale.ROOT)).toList()
                + " providers=" + providerIds();
    }
}
