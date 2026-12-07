package cc.social.platform;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.bukkit.entity.Player;

/**
 * Canonical account identity. A player is a VERIFIED account only when (1) the login plugin positively reports an
 * authenticated session and (2) on this offline-mode server the UUID equals the offline UUID of the exact username
 * (identity.require-offline-uuid-match). A username alone, an IP address or a permission is never identity. Every doubt
 * answers "not verified", and every persistent social action requires a verified account.
 */
public final class Identity {
    private final AuthAdapter auth;
    private final BooleanSupplier requireOfflineMatch;

    public Identity(AuthAdapter auth, BooleanSupplier requireOfflineMatch) {
        this.auth = auth;
        this.requireOfflineMatch = requireOfflineMatch;
    }

    public static UUID offlineUuid(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    public Optional<UUID> verified(Player p) {
        if (p == null || !p.isOnline()) {
            return Optional.empty();
        }
        if (requireOfflineMatch.getAsBoolean() && !p.getUniqueId().equals(offlineUuid(p.getName()))) {
            return Optional.empty();
        }
        return auth.isAuthenticated(p) ? Optional.of(p.getUniqueId()) : Optional.empty();
    }

    public boolean isVerified(Player p) {
        return verified(p).isPresent();
    }

    /** False when the login check itself is broken (so "please log in" would be the wrong message). */
    public boolean authHealthy() {
        return auth.healthy();
    }

    public String describe() {
        return auth.describe();
    }

    public String probe() {
        return auth.probe();
    }
}
