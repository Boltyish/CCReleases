package cc.social.api.event;

import java.util.UUID;
import org.bukkit.event.HandlerList;

/** A party has a new leader. */

public final class PartyLeaderChangedEvent extends SocialEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    public enum Reason { PROMOTED, LEADER_LEFT, GRACE_EXPIRED }

    private final UUID partyId;
    private final UUID oldLeader;
    private final UUID newLeader;
    private final Reason reason;

    public PartyLeaderChangedEvent(UUID partyId, UUID oldLeader, UUID newLeader, Reason reason) {
        this.partyId = partyId;
        this.oldLeader = oldLeader;
        this.newLeader = newLeader;
        this.reason = reason;
    }

    public UUID getPartyId() {
        return partyId;
    }

    public UUID getOldLeader() {
        return oldLeader;
    }

    public UUID getNewLeader() {
        return newLeader;
    }

    public Reason getReason() {
        return reason;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
