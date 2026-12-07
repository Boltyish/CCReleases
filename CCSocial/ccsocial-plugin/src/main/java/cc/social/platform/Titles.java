package cc.social.platform;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Read-only CCTitles adapter. CCTitles stays authoritative for titles and rank visibility: this class only READS the
 * equipped title through the versioned service {@code cc.titles.api.CCTitlesApi} (looked up by name, called by reflection, so
 * CCSocial has no compile-time dependency on the CCTitles jar). It cannot grant, revoke or edit anything.
 *
 * <p>Public rank: CCTitles 1.0.x exposes no API for it. {@link #publicRank(UUID)} therefore uses a method CCTitles does not
 * have yet ({@code publicRankTag(UUID) -> Optional<String>}, documented in docs/INTEGRATION_REQUESTS.md) and answers empty
 * until it exists; a rank is never derived from LuckPerms groups because that could expose a staff member's hidden rank.
 */
public final class Titles {
    public static final String SERVICE = "cc.titles.api.CCTitlesApi";

    private final Function<String, Object> services;
    private volatile String status = "not probed";

    public Titles() {
        this(Titles::liveService);
    }

    public Titles(Function<String, Object> services) {
        this.services = services;
    }

    private static Object liveService(String className) {
        for (Class<?> c : Bukkit.getServicesManager().getKnownServices()) {
            if (c.getName().equals(className)) {
                RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(c);
                return rsp == null ? null : rsp.getProvider();
            }
        }
        return null;
    }

    public String status() {
        return status;
    }

    private Object api() {
        Object api = services.apply(SERVICE);
        if (api == null) {
            status = "CCTitles service not registered";
            return null;
        }
        try {
            Integer v = (Integer) api.getClass().getMethod("apiVersion").invoke(api);
            Boolean healthy = (Boolean) api.getClass().getMethod("isHealthy").invoke(api);
            if (v == null || v != 1 || healthy == null || !healthy) {
                status = "CCTitles API unsupported (v" + v + ") or unhealthy";
                return null;
            }
            status = "CCTitles API v1 ready";
            return api;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            status = "CCTitles API unreadable: " + e.getClass().getSimpleName();
            return null;
        }
    }

    public boolean ready() {
        return api() != null;
    }

    /** The display name of the account's equipped title, if any. */
    public Optional<String> equippedTitleName(UUID account) {
        Object api = api();
        if (api == null) {
            return Optional.empty();
        }
        try {
            Optional<?> id = (Optional<?>) invoke(api, "equippedTitleId", UUID.class, account);
            if (id == null || id.isEmpty()) {
                return Optional.empty();
            }
            Optional<?> info = (Optional<?>) invoke(api, "title", String.class, id.get());
            if (info == null || info.isEmpty()) {
                return Optional.empty();
            }
            Object name = info.get().getClass().getMethod("name").invoke(info.get());
            return name instanceof String s && !s.isBlank() ? Optional.of(s) : Optional.empty();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            status = "CCTitles call failed: " + e.getClass().getSimpleName();
            return Optional.empty();
        }
    }

    /** The account's PUBLIC rank tag as decided by CCTitles, or empty (including whenever CCTitles has no such API). */
    public Optional<String> publicRank(UUID account) {
        Object api = api();
        if (api == null) {
            return Optional.empty();
        }
        try {
            Method m = api.getClass().getMethod("publicRankTag", UUID.class);
            Object r = m.invoke(api, account);
            if (r instanceof Optional<?> o && o.isPresent() && o.get() instanceof String s && !s.isBlank()) {
                return Optional.of(s);
            }
            return Optional.empty();
        } catch (NoSuchMethodException e) {
            return Optional.empty(); // CCTitles 1.0.x: no public-rank API yet
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return Optional.empty();
        }
    }

    /** True when this CCTitles can answer {@link #publicRank}. */
    public boolean rankApiAvailable() {
        Object api = api();
        if (api == null) {
            return false;
        }
        try {
            api.getClass().getMethod("publicRankTag", UUID.class);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static Object invoke(Object api, String name, Class<?> argType, Object arg) throws ReflectiveOperationException {
        return api.getClass().getMethod(name, argType).invoke(api, arg);
    }
}
