package cc.social.model;

/** Outcome of a social operation. Failures that involve privacy or blocking collapse into {@link #UNAVAILABLE} so nobody learns who blocked whom. */
public enum Status {
    // ---- success
    OK(true), SENT(true), ACCEPTED_MUTUAL(true), ACCEPTED(true), DECLINED(true), CANCELLED(true), REMOVED(true),
    FAVORITED(true), UNFAVORITED(true), BLOCKED(true), UNBLOCKED(true), SETTING_CHANGED(true),
    // ---- failure
    SELF(false), UNKNOWN_PLAYER(false), ALREADY_FRIENDS(false), DUPLICATE_REQUEST(false), YOU_BLOCKED(false), UNAVAILABLE(false),
    YOU_FULL(false), THEY_FULL(false), TOO_MANY_PENDING(false), NO_SUCH_REQUEST(false), NOT_FRIENDS(false), FAVORITES_FULL(false),
    ALREADY_BLOCKED(false), NOT_BLOCKED(false), BLOCK_LIST_FULL(false), RATE_LIMITED(false), STORAGE_UNAVAILABLE(false),
    NOT_VERIFIED(false), INVALID(false);

    private final boolean ok;

    Status(boolean ok) {
        this.ok = ok;
    }

    public boolean ok() {
        return ok;
    }
}
