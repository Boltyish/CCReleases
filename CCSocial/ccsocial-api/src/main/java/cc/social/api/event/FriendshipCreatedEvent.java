package cc.social.api.event;

import java.util.UUID;
import org.bukkit.event.HandlerList;

/** Two accounts became friends. {@code first}/{@code second} are in no meaningful order. */

public final class FriendshipCreatedEvent extends SocialEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID first;
    private final UUID second;

    public FriendshipCreatedEvent(UUID first, UUID second) {
        this.first = first;
        this.second = second;
    }

    public UUID getFirst() {
        return first;
    }

    public UUID getSecond() {
        return second;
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
