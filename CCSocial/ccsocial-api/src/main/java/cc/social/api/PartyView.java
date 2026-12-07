package cc.social.api;

import java.util.List;
import java.util.UUID;

/**
 * An immutable snapshot of a party. Party membership grants NOTHING outside the party system: it is not permission to
 * use a member's items, island, location or permissions. Members are listed in join order; the leader is also a member.
 * Parties are session-based (in memory) and are dissolved on server restart.
 */
public record PartyView(UUID id, UUID leader, List<UUID> members, int capacity, long createdAtMillis) {
    public PartyView {
        java.util.Objects.requireNonNull(id, "id");
        java.util.Objects.requireNonNull(leader, "leader");
        members = List.copyOf(members);
    }

    public boolean isMember(UUID account) {
        return members.contains(account);
    }

    public boolean isLeader(UUID account) {
        return leader.equals(account);
    }

    public int size() {
        return members.size();
    }
}
