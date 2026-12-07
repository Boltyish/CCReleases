package cc.social.api;

import java.util.UUID;

/**
 * Implemented by a moderation plugin (for example CCSMPControl) so CCSocial can honour its mutes in party chat. CCSocial
 * calls {@link #chatStatus} on the main thread before delivering each party message; keep it fast and cache-backed.
 * Without a provider (or EssentialsX) for every installed moderation source, party chat stays disabled: there is no bypass.
 */
public interface ChatRestrictionProvider {
    /** Stable lower-case id, 2-24 characters of [a-z0-9_-], for diagnostics. */
    String id();

    ChatStatus chatStatus(UUID account);
}
