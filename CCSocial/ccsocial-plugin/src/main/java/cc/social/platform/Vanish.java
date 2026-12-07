package cc.social.platform;

import java.util.function.Supplier;
import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;

/**
 * Is this online player hidden from {@code viewer}? Three independent signals, any of which hides the player: the
 * conventional {@code vanished} metadata (EssentialsX and most vanish plugins set it), EssentialsX's own flag, and Bukkit's
 * {@code viewer.canSee(target)} (which also hides players the login plugin keeps invisible until they authenticate).
 * Hidden players are treated exactly like offline players everywhere in CCSocial. Never exposed through any API.
 */
public final class Vanish {
    private final Supplier<Essentials> essentials;

    public Vanish(Supplier<Essentials> essentials) {
        this.essentials = essentials;
    }

    public boolean isVanished(Player target) {
        for (MetadataValue v : target.getMetadata("vanished")) {
            if (v.asBoolean()) {
                return true;
            }
        }
        Essentials e = essentials.get();
        return e != null && e.isVanished(target);
    }

    public boolean hiddenFrom(Player viewer, Player target) {
        if (viewer != null && viewer != target && !viewer.canSee(target)) {
            return true;
        }
        return isVanished(target);
    }
}
