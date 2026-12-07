package cc.social.api;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One gamemode's block on a player profile. Only REAL data belongs here: return {@link Optional#empty()} from the provider
 * instead of placeholders. CCSocial clips titles and lines to the tooltip width, strips colour/format characters from the
 * text and shows at most 8 lines, so a provider cannot widen or corrupt the menu.
 */
public record ProfileSection(String title, List<String> lines, Optional<ProfileAction> action) {
    public ProfileSection {
        Objects.requireNonNull(title, "title");
        lines = List.copyOf(lines);
        Objects.requireNonNull(action, "action");
    }

    public static ProfileSection of(String title, List<String> lines) {
        return new ProfileSection(title, lines, Optional.empty());
    }

    public static ProfileSection of(String title, List<String> lines, ProfileAction action) {
        return new ProfileSection(title, lines, Optional.of(action));
    }
}
