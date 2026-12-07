package cc.social.core;

import cc.social.Settings;
import cc.social.model.AccountState;
import cc.social.platform.Identity;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * Every player-directed notification goes through here: recipient preference, authenticated recipient, per-recipient rate
 * limit and de-duplication. There is no way to send unrestricted notifications. Clickable buttons are optional and always have a
 * typed-command fallback in the same message, so clients that cannot click still know the command.
 */
public final class Notifier {
    public enum Kind { FRIEND_REQUEST, FRIEND_ACCEPTED, PARTY_INVITE, PARTY_EVENT, FRIEND_JOIN, SYSTEM }

    private final Supplier<Settings> settings;
    private final Identity identity;
    private final Function<UUID, AccountState> states;
    private final Function<UUID, Player> players;
    private final LongSupplier clock;
    private final RateLimiter limiter;
    private final Map<String, Long> dedupe = new LinkedHashMap<>(64, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> e) {
            return size() > 2000;
        }
    };
    private final AtomicLong sent = new AtomicLong();
    private final AtomicLong droppedRate = new AtomicLong();
    private final AtomicLong droppedDuplicate = new AtomicLong();
    private final AtomicLong droppedPreference = new AtomicLong();

    public Notifier(Supplier<Settings> settings, Identity identity, Function<UUID, AccountState> states, LongSupplier clock) {
        this(settings, identity, states, clock, Bukkit::getPlayer);
    }

    public Notifier(Supplier<Settings> settings, Identity identity, Function<UUID, AccountState> states, LongSupplier clock, Function<UUID, Player> players) {
        this.settings = settings;
        this.identity = identity;
        this.states = states;
        this.clock = clock;
        this.players = players;
        this.limiter = new RateLimiter(clock, 4096);
    }

    /** Returns true when the notice was delivered. {@code about} identifies the event (for example "join:" + uuid): the de-duplication key. */
    public boolean send(UUID to, Kind kind, String about, Notice notice) {
        Player p = players.apply(to);
        if (p == null || !identity.isVerified(p)) {
            return false;
        }
        AccountState st = states.apply(to);
        boolean allowed = switch (kind) {
            case FRIEND_REQUEST, FRIEND_ACCEPTED -> st == null || st.privacy().notifyRequests();
            case PARTY_INVITE -> st == null || st.privacy().notifyPartyInvites();
            case FRIEND_JOIN -> st == null || st.privacy().notifyFriendJoin();
            case PARTY_EVENT, SYSTEM -> true;
        };
        if (!allowed) {
            droppedPreference.incrementAndGet();
            return false;
        }
        Settings s = settings.get();
        long now = clock.getAsLong();
        String key = to + "|" + kind + "|" + about;
        synchronized (dedupe) {
            Long prev = dedupe.get(key);
            if (prev != null && now - prev < s.dedupeMillis) {
                droppedDuplicate.incrementAndGet();
                return false;
            }
            if (!limiter.tryAcquire("n:" + to, s.notifyPerMinute, 60_000L)) {
                droppedRate.incrementAndGet();
                return false;
            }
            dedupe.put(key, now);
        }
        deliver(p, s, notice);
        if (s.sounds) {
            ping(p);
        }
        sent.incrementAndGet();
        return true;
    }

    private void deliver(Player p, Settings s, Notice n) {
        String prefix = ChatColor.translateAlternateColorCodes('&', s.prefix);
        if (s.clickable && !n.buttons().isEmpty()) {
            try {
                ComponentBuilder b = new ComponentBuilder("");
                b.append(TextComponent.fromLegacyText(prefix + ChatColor.translateAlternateColorCodes('&', n.text() + " ")), ComponentBuilder.FormatRetention.NONE);
                for (Notice.Button btn : n.buttons()) {
                    TextComponent t = new TextComponent(ChatColor.translateAlternateColorCodes('&', "&a[" + btn.label() + "] "));
                    t.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, btn.command()));
                    t.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(ChatColor.translateAlternateColorCodes('&', "&7" + btn.hover() + "\n&8" + btn.command()))));
                    b.append(new BaseComponent[] {t}, ComponentBuilder.FormatRetention.NONE);
                }
                // Typed fallback in the same line, for clients that do not render click events (some Eaglercraft builds).
                b.append(TextComponent.fromLegacyText(ChatColor.translateAlternateColorCodes('&', "&8(" + n.buttons().get(0).command() + ")")), ComponentBuilder.FormatRetention.NONE);
                p.spigot().sendMessage(b.create());
                return;
            } catch (RuntimeException | LinkageError e) {
                // clients/servers without component support fall through to the typed-command version
            }
        }
        p.sendMessage(ChatColor.translateAlternateColorCodes('&', prefix + n.plain()));
    }

    private static void ping(Player p) {
        try {
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.4f);
        } catch (RuntimeException ignored) {
            // sounds are cosmetic
        }
    }

    public long sent() {
        return sent.get();
    }

    public long droppedRate() {
        return droppedRate.get();
    }

    public long droppedDuplicate() {
        return droppedDuplicate.get();
    }

    public long droppedPreference() {
        return droppedPreference.get();
    }
}
