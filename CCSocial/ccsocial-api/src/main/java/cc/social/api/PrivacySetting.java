package cc.social.api;

/** The privacy and notification settings every account owns. Only the account owner changes them (in the settings menu). */
public enum PrivacySetting {
    /** EVERYONE or NOBODY. Default EVERYONE. */
    FRIEND_REQUESTS,
    /** EVERYONE, FRIENDS or NOBODY. Default FRIENDS. Also governs gamemode invitations. */
    PARTY_INVITES,
    /** Who may see that this account is online: EVERYONE, FRIENDS or NOBODY (hidden). Default EVERYONE. */
    ONLINE_STATUS,
    /** Boolean ("true"/"false"): tell friends when this account's friends come online. Default true. */
    NOTIFY_FRIEND_JOIN,
    /** Boolean: notify about incoming friend requests. Default true. */
    NOTIFY_REQUESTS,
    /** Boolean: notify about incoming party invitations. Default true. */
    NOTIFY_PARTY_INVITES,
    /** Who may see gamemode statistics on this account's profile: EVERYONE, FRIENDS or NOBODY. Default EVERYONE. */
    PUBLIC_STATS
}
