package cc.social.api;

import java.util.Optional;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Entry point: {@code Social.api().ifPresent(api -> ...)}. Empty when CCSocial is not installed, not enabled or has a different API major version. */
public final class Social {
    private Social() {
    }

    public static Optional<SocialApi> api() {
        RegisteredServiceProvider<SocialApi> rsp = Bukkit.getServicesManager().getRegistration(SocialApi.class);
        if (rsp == null) {
            return Optional.empty();
        }
        SocialApi api = rsp.getProvider();
        return api.apiVersion() == SocialApi.API_VERSION ? Optional.of(api) : Optional.empty();
    }
}
