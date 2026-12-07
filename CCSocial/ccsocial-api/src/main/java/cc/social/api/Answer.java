package cc.social.api;

/** A three-valued answer for cache-backed queries. {@link #UNKNOWN} means "cannot say right now"; callers must treat it as "no" for anything privileged. */
public enum Answer {
    YES, NO, UNKNOWN;

    public boolean isYes() {
        return this == YES;
    }

    public static Answer of(boolean b) {
        return b ? YES : NO;
    }
}
