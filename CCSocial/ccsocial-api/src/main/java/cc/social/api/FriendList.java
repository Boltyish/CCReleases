package cc.social.api;

import java.util.List;
import java.util.UUID;

/** A friend list the requester is allowed to see. Immutable. */
public record FriendList(Status status, List<UUID> friends) {
    public enum Status {
        OK,
        /** Friend lists are private: only an account's own list can be requested. */
        NOT_AUTHORIZED,
        /** The account's data is not loaded (not online, or CCSocial is not ready). */
        NOT_READY
    }

    public FriendList {
        java.util.Objects.requireNonNull(status, "status");
        friends = List.copyOf(friends);
    }

    public static FriendList of(Status s) {
        return new FriendList(s, List.of());
    }
}
