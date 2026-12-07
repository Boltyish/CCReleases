package cc.social.api;

import java.util.Optional;
import java.util.UUID;
import org.bukkit.Material;

/**
 * Lets a gamemode (OneBlock, Duels...) add a section to player profiles. CCSocial only calls the provider when the profile
 * owner's "public statistics" setting allows the viewer (the owner always sees their own), so a provider need not re-check it.
 * It still must not return anything the owner has not made public in its own plugin.
 *
 * <p>Called on the MAIN thread while a profile menu is built: answer from memory, never from the database or network.
 * An exception makes CCSocial skip the section (and disable the provider after repeated failures).
 */
public interface ProfileProvider {
    /** Stable lower-case id, 2-24 characters of [a-z0-9_-]. */
    String id();

    /** Human-readable gamemode name, for example "OneBlock". */
    String displayName();

    /** A vanilla 1.16.5 item used as the section icon. */
    Material icon();

    /** The section for {@code subject} as seen by {@code viewer}, or empty when there is nothing real to show. */
    Optional<ProfileSection> section(UUID viewer, UUID subject);
}
