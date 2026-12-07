package cc.social.model;

import java.util.UUID;

/** Small immutable rows of an {@link AccountState}. Names are the public usernames CCSocial last saw (never UUID-derived guesses). */
public final class Entries {
    private Entries() {
    }

    public record Friend(UUID id, String name, long since, boolean favorite) {
    }

    public record Request(UUID other, String name, long createdAt, long expiresAt) {
    }

    public record Blocked(UUID id, String name, long since) {
    }

    /** A known account (has logged in with a verified identity at least once). */
    public record Known(UUID id, String name, long lastSeen) {
    }
}
