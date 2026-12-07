package cc.social.api.event;

import java.util.UUID;
import org.bukkit.event.HandlerList;

/** A friend request was stored (not fired for requests that completed an existing mutual request: those fire {@link FriendshipCreatedEvent}). */

public final class FriendRequestCreatedEvent extends SocialEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID sender;
    private final UUID recipient;
    private final long expiresAtMillis;

    public FriendRequestCreatedEvent(UUID sender, UUID recipient, long expiresAtMillis) {
        this.sender = sender;
        this.recipient = recipient;
        this.expiresAtMillis = expiresAtMillis;
    }

    public UUID getSender() {
        return sender;
    }

    public UUID getRecipient() {
        return recipient;
    }

    public long getExpiresAtMillis() {
        return expiresAtMillis;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
