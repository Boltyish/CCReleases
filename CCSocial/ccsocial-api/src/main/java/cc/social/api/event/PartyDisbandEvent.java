package cc.social.api.event;

import java.util.UUID;
import org.bukkit.event.HandlerList;

import java.util.List;
/** A party ceased to exist. Fired AFTER the last member left, so {@link #getFormerMembers()} is the membership at that moment. */

public final class PartyDisbandEvent extends SocialEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    public enum Reason { DISBANDED_BY_LEADER, EMPTY, NO_ELIGIBLE_LEADER, SHUTDOWN }

    private final UUID partyId;
    private final List<UUID> formerMembers;
    private final Reason reason;

    public PartyDisbandEvent(UUID partyId, List<UUID> formerMembers, Reason reason) {
        this.partyId = partyId;
        this.formerMembers = List.copyOf(formerMembers);
        this.reason = reason;
    }

    public UUID getPartyId() {
        return partyId;
    }

    public List<UUID> getFormerMembers() {
        return formerMembers;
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
