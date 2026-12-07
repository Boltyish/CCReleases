package cc.social.api.event;

import java.util.UUID;
import org.bukkit.event.HandlerList;

/** An account is no longer in a party. */

public final class PartyMemberLeaveEvent extends SocialEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    public enum Reason { LEFT, KICKED, DISCONNECT_TIMEOUT }

    private final UUID partyId;
    private final UUID member;
    private final Reason reason;

    public PartyMemberLeaveEvent(UUID partyId, UUID member, Reason reason) {
        this.partyId = partyId;
        this.member = member;
        this.reason = reason;
    }

    public UUID getPartyId() {
        return partyId;
    }

    public UUID getMember() {
        return member;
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
