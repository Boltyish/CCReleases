package cc.social.api.event;

import java.util.UUID;
import org.bukkit.event.HandlerList;

/** An account joined a party (accepted an invitation, or returned within the reconnection grace period is NOT a join). */

public final class PartyMemberJoinEvent extends SocialEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID partyId;
    private final UUID member;

    public PartyMemberJoinEvent(UUID partyId, UUID member) {
        this.partyId = partyId;
        this.member = member;
    }

    public UUID getPartyId() {
        return partyId;
    }

    public UUID getMember() {
        return member;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
