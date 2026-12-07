package cc.social.model;

import cc.social.api.Audience;
import cc.social.api.PrivacySetting;

/** One account's privacy and notification settings. Immutable; invalid audiences for a setting are rejected or clamped. */
public record Privacy(Audience friendRequests, Audience partyInvites, Audience onlineStatus, boolean notifyFriendJoin,
                      boolean notifyRequests, boolean notifyPartyInvites, Audience publicStats) {

    public static final Privacy DEFAULTS = new Privacy(Audience.EVERYONE, Audience.FRIENDS, Audience.EVERYONE, true, true, true, Audience.EVERYONE);

    public Privacy {
        if (friendRequests == Audience.FRIENDS) {
            friendRequests = Audience.NOBODY; // "friends only" requests make no sense: friends need no request
        }
    }

    /** Value of one setting as shown in events and menus. */
    public String valueOf(PrivacySetting s) {
        return switch (s) {
            case FRIEND_REQUESTS -> friendRequests.name();
            case PARTY_INVITES -> partyInvites.name();
            case ONLINE_STATUS -> onlineStatus.name();
            case NOTIFY_FRIEND_JOIN -> Boolean.toString(notifyFriendJoin);
            case NOTIFY_REQUESTS -> Boolean.toString(notifyRequests);
            case NOTIFY_PARTY_INVITES -> Boolean.toString(notifyPartyInvites);
            case PUBLIC_STATS -> publicStats.name();
        };
    }

    /** Returns a copy with {@code s} set to {@code value}, or null when the value is not valid for that setting. */
    public Privacy with(PrivacySetting s, String value) {
        try {
            return switch (s) {
                case FRIEND_REQUESTS -> {
                    Audience a = Audience.valueOf(value);
                    yield a == Audience.FRIENDS ? null : new Privacy(a, partyInvites, onlineStatus, notifyFriendJoin, notifyRequests, notifyPartyInvites, publicStats);
                }
                case PARTY_INVITES -> new Privacy(friendRequests, Audience.valueOf(value), onlineStatus, notifyFriendJoin, notifyRequests, notifyPartyInvites, publicStats);
                case ONLINE_STATUS -> new Privacy(friendRequests, partyInvites, Audience.valueOf(value), notifyFriendJoin, notifyRequests, notifyPartyInvites, publicStats);
                case PUBLIC_STATS -> new Privacy(friendRequests, partyInvites, onlineStatus, notifyFriendJoin, notifyRequests, notifyPartyInvites, Audience.valueOf(value));
                case NOTIFY_FRIEND_JOIN -> new Privacy(friendRequests, partyInvites, onlineStatus, bool(value), notifyRequests, notifyPartyInvites, publicStats);
                case NOTIFY_REQUESTS -> new Privacy(friendRequests, partyInvites, onlineStatus, notifyFriendJoin, bool(value), notifyPartyInvites, publicStats);
                case NOTIFY_PARTY_INVITES -> new Privacy(friendRequests, partyInvites, onlineStatus, notifyFriendJoin, notifyRequests, bool(value), publicStats);
            };
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean bool(String v) {
        if (!"true".equals(v) && !"false".equals(v)) {
            throw new IllegalArgumentException(v);
        }
        return Boolean.parseBoolean(v);
    }

    public static Audience parseAudience(String s, Audience fallback) {
        if (s == null) {
            return fallback;
        }
        try {
            return Audience.valueOf(s);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
