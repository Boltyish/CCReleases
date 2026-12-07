package cc.social.api;

import java.util.Objects;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** A button a gamemode adds to a profile section (for example "Open island stats"). It runs on the main thread when the viewer clicks. */
public record ProfileAction(String label, Material icon, Handler handler) {
    @FunctionalInterface
    public interface Handler {
        /** {@code viewer} is the online player who clicked; {@code subject} is the profile owner. Re-check your own permissions here. */
        void run(Player viewer, UUID subject);
    }

    public ProfileAction {
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(icon, "icon");
        Objects.requireNonNull(handler, "handler");
    }
}
