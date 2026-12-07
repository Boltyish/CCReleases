package cc.social.api.event;

import java.util.UUID;
import org.bukkit.event.HandlerList;

/** A party was created; the leader is its only member. */

public final class PartyCreatedEvent extends SocialEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID partyId;
    private final UUID leader;

    public PartyCreatedEvent(UUID partyId, UUID leader) {
        this.partyId = partyId;
        this.leader = leader;
    }

    public UUID getPartyId() {
        return partyId;
    }

    public UUID getLeader() {
        return leader;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
