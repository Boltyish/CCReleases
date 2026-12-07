package cc.social.core;

import cc.social.model.AccountState;
import cc.social.model.Privacy;
import cc.social.model.PrivacyRules;
import cc.social.platform.Identity;
import cc.social.platform.Vanish;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Who may see whom as online. A target is shown online to a viewer only when ALL hold: the target is online with a verified
 * (authenticated) identity, is not vanished or otherwise hidden from the viewer, no block exists between them, and the
 * target's online-status setting allows this viewer. Everything else looks exactly like "offline", so neither vanished staff,
 * players still logging in, blocked players nor privacy-hidden players can be detected through CCSocial.
 */
public final class Presence {
    private final Identity identity;
    private final Vanish vanish;
    private final Function<UUID, AccountState> states;
    private final Supplier<Privacy> defaults;
    private final Function<UUID, Player> players;

    public Presence(Identity identity, Vanish vanish, Function<UUID, AccountState> states, Supplier<Privacy> defaults) {
        this(identity, vanish, states, defaults, Bukkit::getPlayer);
    }

    public Presence(Identity identity, Vanish vanish, Function<UUID, AccountState> states, Supplier<Privacy> defaults, Function<UUID, Player> players) {
        this.identity = identity;
        this.vanish = vanish;
        this.states = states;
        this.defaults = defaults;
        this.players = players;
    }

    /** The online player for this account if (and only if) they are visibly online to {@code viewer}; null viewer = no viewer-specific checks (internal use). */
    public Player visiblePlayer(Player viewer, UUID target) {
        Player t = players.apply(target);
        if (t == null || !t.isOnline() || !identity.isVerified(t)) {
            return null;
        }
        boolean self = viewer != null && viewer.getUniqueId().equals(target);
        if (self) {
            return t;
        }
        if (viewer != null && vanish.hiddenFrom(viewer, t)) {
            return null;
        }
        if (viewer == null && vanish.isVanished(t)) {
            return null;
        }
        AccountState ts = states.apply(target);
        AccountState vs = viewer == null ? null : states.apply(viewer.getUniqueId());
        Privacy privacy = ts != null ? ts.privacy() : defaults.get();
        boolean friends = ts != null ? viewer != null && ts.isFriend(viewer.getUniqueId()) : vs != null && vs.isFriend(target);
        boolean blocked = viewer != null && ((ts != null && ts.blockedEitherWay(viewer.getUniqueId())) || (vs != null && vs.blockedEitherWay(target)));
        return PrivacyRules.onlineVisibleTo(false, blocked, friends, privacy) ? t : null;
    }

    public boolean visibleOnline(Player viewer, UUID target) {
        return visiblePlayer(viewer, target) != null;
    }

    /** May {@code viewer} see {@code subject}'s public gamemode stats? */
    public boolean statsVisible(UUID viewer, UUID subject, AccountState subjectState) {
        boolean self = viewer.equals(subject);
        Privacy privacy = subjectState != null ? subjectState.privacy() : defaults.get();
        boolean friends = subjectState != null && subjectState.isFriend(viewer);
        boolean blocked = subjectState != null && subjectState.blockedEitherWay(viewer);
        return PrivacyRules.statsVisibleTo(self, blocked, friends, privacy);
    }
}
