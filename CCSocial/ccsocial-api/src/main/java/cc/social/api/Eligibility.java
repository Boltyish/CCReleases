package cc.social.api;

/**
 * Whether one account may invite another. Deliberately coarse: {@link Result#UNAVAILABLE} covers blocks, privacy settings and
 * every other restriction so a caller can never learn WHY (and so never tell a blocked player who blocked them).
 */
public record Eligibility(Result result) {
    public enum Result {
        ALLOWED,
        /** Not possible right now. Show a generic message such as "That player is unavailable". */
        UNAVAILABLE,
        /** Inviter and invitee are the same account. */
        SELF,
        /** CCSocial is not ready, or the answer needs data that is not loaded. Treat as "no". */
        NOT_READY
    }

    public Eligibility {
        java.util.Objects.requireNonNull(result, "result");
    }

    public boolean allowed() {
        return result == Result.ALLOWED;
    }

    public static final Eligibility ALLOWED = new Eligibility(Result.ALLOWED);
    public static final Eligibility UNAVAILABLE = new Eligibility(Result.UNAVAILABLE);
    public static final Eligibility SELF = new Eligibility(Result.SELF);
    public static final Eligibility NOT_READY = new Eligibility(Result.NOT_READY);
}
