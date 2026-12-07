package cc.social.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.plugin.Plugin;

/**
 * The CCSocial public API, version {@value #API_VERSION}. Obtain it from Bukkit's ServicesManager (see {@link Social#api()}).
 *
 * <p><b>Rules.</b> Accounts are canonical UUIDs, never names. Every method that takes a UUID treats an unknown or offline
 * account as "no data" rather than guessing. All results are immutable. Methods are safe to call on the main thread: the
 * immediate ones read memory only; the {@link CompletableFuture} ones complete on an internal thread, so hop back to the
 * main thread before touching Bukkit. Nothing here ever returns a name-to-UUID guess, an IP address, a location, a vanish
 * state or another account's private settings.
 *
 * <p><b>Trust.</b> Bukkit has no plugin sandbox: every enabled plugin on the server can call this API, so it exposes only
 * what a gamemode legitimately needs and no operation that changes friendships, blocks or privacy. Friendship or party
 * membership is NEVER a permission: a gamemode keeps its own authority over islands, containers and arenas.
 */
public interface SocialApi {
    int API_VERSION = 1;

    enum State {
        STARTING,
        /** Storage and caches are healthy. */
        READY,
        /** Running without persistent storage (storage failed): parties work, friends/blocks/privacy answers are NOT_READY/UNKNOWN. */
        DEGRADED,
        STOPPED
    }

    int apiVersion();

    State state();

    /** True only when {@link #state()} is {@link State#READY}. Check this before relying on any answer. */
    default boolean isReady() {
        return state() == State.READY;
    }

    // ------------------------------------------------------------------------------------------ friendships

    /** Authoritative (reads the database) and works for offline accounts. Completes {@code false} for unknown accounts or on failure. */
    CompletableFuture<Boolean> areFriends(UUID a, UUID b);

    /** Immediate answer from memory; {@link Answer#UNKNOWN} when neither account is online and loaded. */
    Answer areFriendsCached(UUID a, UUID b);

    /** Friend lists are private: only {@code requester == subject} is authorised. Immediate; the account must be online. */
    FriendList friendsOf(UUID requester, UUID subject);

    /** The requester's friends that are online, authenticated, not vanished and whose online-status setting allows the requester to see them. */
    List<UUID> onlineFriends(UUID requester);

    // ------------------------------------------------------------------------------------------ blocking

    /** True when either account has blocked the other. Do not tell players which direction. Unknown data answers {@link Answer#UNKNOWN}. */
    Answer isBlockedEitherWay(UUID a, UUID b);

    // ------------------------------------------------------------------------------------------ parties

    Optional<PartyView> partyOf(UUID member);

    boolean isInParty(UUID account);

    boolean isPartyLeader(UUID account);

    boolean inSameParty(UUID a, UUID b);

    // ------------------------------------------------------------------------------------------ invitations

    /** Immediate, privacy-aware check using loaded data (the invitee must be online). See {@link Eligibility} for why the answer is coarse. */
    Eligibility canInvite(UUID inviter, UUID invitee, InviteKind kind);

    /** Authoritative version that also works for offline invitees. */
    CompletableFuture<Eligibility> canInviteAsync(UUID inviter, UUID invitee, InviteKind kind);

    // ------------------------------------------------------------------------------------------ extension points

    /**
     * Registers a gamemode section for player profiles. The registration ends when {@code owner} disables.
     *
     * @throws IllegalArgumentException when the id is invalid or already registered
     */
    Registration registerProfileProvider(Plugin owner, ProfileProvider provider);

    /**
     * Registers a moderation source CCSocial must consult before delivering party chat. Registered by a moderation plugin
     * (CCSMPControl); the registration ends when {@code owner} disables.
     *
     * @throws IllegalArgumentException when the id is invalid or already registered
     */
    Registration registerChatRestrictionProvider(Plugin owner, ChatRestrictionProvider provider);

    /** The public username CCSocial last saw for an account that has logged in, from memory only. */
    Optional<String> knownName(UUID account);
}
