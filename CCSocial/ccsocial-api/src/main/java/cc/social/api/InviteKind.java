package cc.social.api;

/** What an invitation is for. All kinds honour blocks; each uses the matching privacy preference. */
public enum InviteKind {
    /** Uses {@link PrivacySetting#FRIEND_REQUESTS}. */
    FRIEND_REQUEST,
    /** Uses {@link PrivacySetting#PARTY_INVITES}. */
    PARTY_INVITE,
    /** A gamemode plugin's own invitation (island, duel...). Uses {@link PrivacySetting#PARTY_INVITES}. The gamemode keeps its own permission authority. */
    GAMEMODE_INVITE
}
