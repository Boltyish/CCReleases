package cc.social.platform;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;

/**
 * Registers a CCUpdates changelog entry (IN_DEVELOPMENT) through reflection on the CCUpdates API
 * ({@code com.clarkcounty.ccupdates.api.UpdatesApi#get()}), so there is no compile-time dependency. Publishing the entry
 * ("release") stays an owner step after live verification; CCSocial never releases its own changelog entry.
 */
public final class UpdatesBridge {
    public static final String UPDATE_ID = "ccsocial-1-0-0";   // CCUpdates ids allow only [a-z0-9_-]; the dotted id was always rejected
    private final Plugin plugin;
    private final Logger log;
    private volatile boolean registered;
    private volatile String status = "not attempted";

    public UpdatesBridge(Plugin plugin) {
        this.plugin = plugin;
        this.log = plugin.getLogger();
    }

    public boolean isRegistered() {
        return registered;
    }

    public String status() {
        return status;
    }

    /** Idempotent; returns true once CCUpdates has answered. A missing CCUpdates is not an error (the caller may retry later). */
    public boolean registerInDevelopment(String version, List<String> lines) {
        if (registered) {
            return true;
        }
        try {
            Class<?> apiClass = Class.forName("com.clarkcounty.ccupdates.api.UpdatesApi", false, plugin.getClass().getClassLoader());
            Optional<?> svc = (Optional<?>) apiClass.getMethod("get").invoke(null);
            if (svc == null || svc.isEmpty()) {
                status = "CCUpdates service not available";
                return false;
            }
            Class<?> specClass = Class.forName("com.clarkcounty.ccupdates.api.UpdateSpec", false, plugin.getClass().getClassLoader());
            Method inDev = specClass.getMethod("inDevelopment", String.class, String.class, String.class, List.class);
            Object spec = inDev.invoke(null, UPDATE_ID, "Social System", version, lines);
            Method register = svc.get().getClass().getMethod("register", Plugin.class, specClass);
            Object r = register.invoke(svc.get(), plugin, spec);
            registered = true;
            status = "registered (" + r + ")";
            log.info("[updates] changelog entry " + UPDATE_ID + ": " + r);
            return true;
        } catch (ClassNotFoundException e) {
            status = "CCUpdates API not present";
            return false;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            status = "CCUpdates call failed: " + e.getClass().getSimpleName();
            return false;
        }
    }
}
