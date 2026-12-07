package cc.social.core;

import cc.social.Settings;
import cc.social.model.Op;
import cc.social.model.Status;

/** Player-facing wording for operation results. Block and privacy refusals share one generic sentence on purpose. */
public final class Lang {
    private Lang() {
    }

    public static String describe(Op op, Settings s) {
        String n = op.otherName().isEmpty() ? "that player" : op.otherName();
        return switch (op.status()) {
            case OK -> "&aDone.";
            case SENT -> "&aFriend request sent to &f" + n + "&a. It expires in " + (s.requestExpiryMillis / 86_400_000L) + " days.";
            case ACCEPTED_MUTUAL, ACCEPTED -> "&aYou and &f" + n + "&a are now friends!";
            case DECLINED -> "&7Declined the request from &f" + n + "&7.";
            case CANCELLED -> "&7Cancelled your request to &f" + n + "&7.";
            case REMOVED -> "&f" + n + " &7is no longer on your friends list.";
            case FAVORITED -> "&6" + n + " &7is now a favorite.";
            case UNFAVORITED -> "&f" + n + " &7is no longer a favorite.";
            case BLOCKED -> "&7You blocked &f" + n + "&7. They can no longer send you requests or invitations.";
            case UNBLOCKED -> "&7You unblocked &f" + n + "&7.";
            case SETTING_CHANGED -> "&aSetting updated.";
            case SELF -> "&cYou can't do that to yourself.";
            case UNKNOWN_PLAYER -> "&cI don't know a player with that name. They must have logged in before.";
            case ALREADY_FRIENDS -> "&7You are already friends with &f" + n + "&7.";
            case DUPLICATE_REQUEST -> "&7You already sent &f" + n + " &7a friend request.";
            case YOU_BLOCKED -> "&cYou have blocked &f" + n + "&c. Unblock them first: &e/social unblock " + n;
            case UNAVAILABLE -> "&cYou can't do that with &f" + n + " &cright now.";
            case YOU_FULL -> "&cYour friends list is full (" + s.maxFriends + ").";
            case THEY_FULL -> "&f" + n + "&c's friends list is full.";
            case TOO_MANY_PENDING -> "&cYou have too many pending requests (" + s.maxOutgoing + "). Cancel one first.";
            case NO_SUCH_REQUEST -> "&cThere is no pending request with &f" + n + "&c (it may have expired).";
            case NOT_FRIENDS -> "&cYou are not friends with &f" + n + "&c.";
            case FAVORITES_FULL -> "&cYou can only have " + s.maxFavorites + " favorites.";
            case ALREADY_BLOCKED -> "&7You already blocked &f" + n + "&7.";
            case NOT_BLOCKED -> "&7You have not blocked &f" + n + "&7.";
            case BLOCK_LIST_FULL -> "&cYour block list is full (" + s.maxBlocked + ").";
            case RATE_LIMITED -> "&cSlow down a little and try again in a moment.";
            case STORAGE_UNAVAILABLE -> "&cFriends are unavailable right now (storage problem). Please try again later.";
            case NOT_VERIFIED -> "&cPlease log in first, then try again.";
            case INVALID -> "&cThat value is not valid.";
        };
    }

    public static String party(cc.social.core.Parties.PStatus st, String name, Settings s) {
        String n = name == null || name.isEmpty() ? "that player" : name;
        return switch (st) {
            case OK -> "&aDone.";
            case ALREADY_IN_PARTY -> "&cYou are already in a party. Leave it first: &e/party leave";
            case NOT_IN_PARTY -> "&cYou are not in a party. Start one with &e/party create";
            case NOT_LEADER -> "&cOnly the party leader can do that.";
            case TARGET_NOT_FOUND -> "&cThere is no player called &f" + n + " &conline right now.";
            case TARGET_IN_PARTY -> "&f" + n + " &cis already in a party.";
            case ALREADY_MEMBER -> "&f" + n + " &7is already in your party.";
            case ALREADY_INVITED -> "&f" + n + " &7already has an invitation from your party.";
            case PARTY_FULL -> "&cThat party is full (" + s.partyMax + ").";
            case UNAVAILABLE -> "&cYou can't invite &f" + n + " &cright now.";
            case NO_INVITE -> "&cYou have no party invitation" + (name == null || name.isEmpty() ? "" : " from &f" + name) + "&c (it may have expired).";
            case SELF -> "&cYou can't do that to yourself.";
            case NOT_MEMBER -> "&f" + n + " &cis not in your party.";
            case RATE_LIMITED -> "&cSlow down a little and try again in a moment.";
            case NOT_READY -> "&cParty features are not ready for that player yet. Try again in a moment.";
        };
    }

    public static boolean isSuccess(Status s) {
        return s.ok();
    }
}
