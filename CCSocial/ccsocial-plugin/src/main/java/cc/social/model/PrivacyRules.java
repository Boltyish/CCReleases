package cc.social.model;

import cc.social.api.Audience;
import cc.social.api.Eligibility;
import cc.social.api.InviteKind;

/**
 * The single place that decides "may A invite B". Used by BOTH the database path (offline invitees) and the cache path
 * (online invitees) so the two can never disagree. The result is deliberately coarse (see {@link Eligibility}).
 */
public final class PrivacyRules {
    private PrivacyRules() {
    }

    public static Eligibility canInvite(boolean same, boolean inviteeKnown, boolean blockedEitherWay, boolean friends, Privacy invitee, InviteKind kind) {
        if (same) {
            return Eligibility.SELF;
        }
        if (!inviteeKnown || blockedEitherWay) {
            return Eligibility.UNAVAILABLE;
        }
        Audience a = kind == InviteKind.FRIEND_REQUEST ? invitee.friendRequests() : invitee.partyInvites();
        return switch (a) {
            case EVERYONE -> Eligibility.ALLOWED;
            case FRIENDS -> friends ? Eligibility.ALLOWED : Eligibility.UNAVAILABLE;
            case NOBODY -> Eligibility.UNAVAILABLE;
        };
    }

    /** May {@code viewer} see that {@code subject} is online? (Self always; blocked pairs never.) */
    public static boolean onlineVisibleTo(boolean self, boolean blockedEitherWay, boolean friends, Privacy subject) {
        if (self) {
            return true;
        }
        if (blockedEitherWay) {
            return false;
        }
        return switch (subject.onlineStatus()) {
            case EVERYONE -> true;
            case FRIENDS -> friends;
            case NOBODY -> false;
        };
    }

    /** May {@code viewer} see {@code subject}'s public gamemode statistics? */
    public static boolean statsVisibleTo(boolean self, boolean blockedEitherWay, boolean friends, Privacy subject) {
        if (self) {
            return true;
        }
        if (blockedEitherWay) {
            return false;
        }
        return switch (subject.publicStats()) {
            case EVERYONE -> true;
            case FRIENDS -> friends;
            case NOBODY -> false;
        };
    }
}
