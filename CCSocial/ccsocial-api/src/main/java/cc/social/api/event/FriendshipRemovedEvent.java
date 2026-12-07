package cc.social.api.event;

import java.util.UUID;
import org.bukkit.event.HandlerList;

/** A friendship ended. A gamemode that granted anything because of friendship must revoke it (it should not have granted anything automatically). */

public final class FriendshipRemovedEvent extends SocialEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    public enum Reason { REMOVED, BLOCKED }

    private final UUID first;
    private final UUID second;
    private final Reason reason;

    public FriendshipRemovedEvent(UUID first, UUID second, Reason reason) {
        this.first = first;
        this.second = second;
        this.reason = reason;
    }

    public UUID getFirst() {
        return first;
    }

    public UUID getSecond() {
        return second;
    }

    /** Both causes are shown to players only as "no longer friends". */
    public Reason getReason() {
        return reason;
    }

    public boolean involves(UUID account) {
        return first.equals(account) || second.equals(account);
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
