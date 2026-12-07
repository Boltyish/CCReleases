package cc.social.api;

/** A moderation plugin's answer about whether an account may use chat right now. */
public enum ChatStatus {
    ALLOWED, MUTED,
    /** The provider cannot tell. CCSocial treats this as muted (party chat fails closed). */
    UNKNOWN
}
