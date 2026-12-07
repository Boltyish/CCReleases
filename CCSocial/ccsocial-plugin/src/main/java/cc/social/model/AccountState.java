package cc.social.model;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Everything the menus and cache-backed API answers need about ONE online account, loaded in a single database transaction.
 * Immutable: a new snapshot replaces the old one after every change. {@code blockedBy} only holds accounts that blocked this
 * one; it is used to answer "is there a block either way" and is never shown to the player.
 */
public final class AccountState {
    private final UUID account;
    private final Privacy privacy;
    private final List<Entries.Friend> friends;
    private final List<Entries.Request> incoming;
    private final List<Entries.Request> outgoing;
    private final List<Entries.Blocked> blocked;
    private final Set<UUID> friendIds = new HashSet<>();
    private final Set<UUID> blockedIds = new HashSet<>();
    private final Set<UUID> blockedBy;
    private final long loadedAt;

    public AccountState(UUID account, Privacy privacy, List<Entries.Friend> friends, List<Entries.Request> incoming,
                        List<Entries.Request> outgoing, List<Entries.Blocked> blocked, Set<UUID> blockedBy, long loadedAt) {
        this.account = account;
        this.privacy = privacy;
        this.friends = List.copyOf(friends);
        this.incoming = List.copyOf(incoming);
        this.outgoing = List.copyOf(outgoing);
        this.blocked = List.copyOf(blocked);
        this.blockedBy = Set.copyOf(blockedBy);
        this.loadedAt = loadedAt;
        for (Entries.Friend f : this.friends) {
            friendIds.add(f.id());
        }
        for (Entries.Blocked b : this.blocked) {
            blockedIds.add(b.id());
        }
    }

    public static AccountState empty(UUID account, Privacy privacy, long now) {
        return new AccountState(account, privacy, List.of(), List.of(), List.of(), List.of(), Set.of(), now);
    }

    public UUID account() {
        return account;
    }

    public Privacy privacy() {
        return privacy;
    }

    public List<Entries.Friend> friends() {
        return friends;
    }

    public List<Entries.Request> incoming() {
        return incoming;
    }

    public List<Entries.Request> outgoing() {
        return outgoing;
    }

    public List<Entries.Blocked> blocked() {
        return blocked;
    }

    public long loadedAt() {
        return loadedAt;
    }

    public boolean isFriend(UUID other) {
        return friendIds.contains(other);
    }

    public boolean hasBlocked(UUID other) {
        return blockedIds.contains(other);
    }

    public boolean isBlockedBy(UUID other) {
        return blockedBy.contains(other);
    }

    public boolean blockedEitherWay(UUID other) {
        return hasBlocked(other) || isBlockedBy(other);
    }

    public Entries.Friend friend(UUID other) {
        for (Entries.Friend f : friends) {
            if (f.id().equals(other)) {
                return f;
            }
        }
        return null;
    }

    public boolean hasIncomingFrom(UUID other) {
        return incoming.stream().anyMatch(r -> r.other().equals(other));
    }

    public boolean hasOutgoingTo(UUID other) {
        return outgoing.stream().anyMatch(r -> r.other().equals(other));
    }
}
