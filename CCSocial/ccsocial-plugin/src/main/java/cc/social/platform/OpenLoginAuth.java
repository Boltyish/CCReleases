package cc.social.platform;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Login-plugin adapter for plsjstlogin / PlsJustLogin / OpeNLogin style plugins. The plugin is found by normalised name and its
 * "is logged in" method is DISCOVERED by shape (an own-package getter returning an object with a boolean
 * isAuthenticated/isLogged/isLoggedIn/isAuthorized/isLogin taking a name or a Player), never assumed, exactly like
 * CCLobbyGuard, CCSMPControl and CCTitles do. A missing plugin, an undiscoverable API or a failing call yields "not
 * authenticated" and a visible problem report; it never grants access.
 */
public final class OpenLoginAuth implements AuthAdapter {
    static final List<String> CHECKS = List.of("isAuthenticated", "isLogged", "isLoggedIn", "isAuthorized", "isLogin");
    private static final List<String> ALSO_TRY = List.of("PlsJustLogin", "PlsJstLogin", "OpenLogin", "OpeNLogin");
    private static final long RETRY_MS = 5_000L;

    private final String configuredName;
    private final Supplier<Plugin[]> plugins;
    private final LongSupplier millis;
    private final Logger log;
    private Plugin bound;
    private Method getter;
    private Method check;
    private boolean byName;
    private long nextDiscovery;
    private volatile String problem = "not yet used";
    private volatile boolean ok;

    public OpenLoginAuth(String pluginName, Logger log) {
        this(pluginName, () -> Bukkit.getPluginManager().getPlugins(), System::currentTimeMillis, log);
    }

    OpenLoginAuth(String pluginName, Supplier<Plugin[]> plugins, LongSupplier millis, Logger log) {
        this.configuredName = pluginName;
        this.plugins = plugins;
        this.millis = millis;
        this.log = log;
    }

    @Override
    public boolean isAuthenticated(Player player) {
        Binding b = resolve();
        if (b == null) {
            return false;
        }
        try {
            Object manager = b.getter.invoke(b.plugin);
            if (manager == null) {
                throw new IllegalStateException(b.getter.getName() + "() returned null");
            }
            boolean r;
            if (!b.byName) {
                r = truth(b.check.invoke(manager, player));
            } else {
                String name = player.getName();
                r = truth(b.check.invoke(manager, name)) || (!name.toLowerCase(Locale.ROOT).equals(name) && truth(b.check.invoke(manager, name.toLowerCase(Locale.ROOT))));
            }
            report("ok", true);
            return r;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Throwable t = e.getCause() != null ? e.getCause() : e;
            report("login call failed: " + t.getClass().getSimpleName(), false);
            return false;
        }
    }

    @Override
    public String probe() {
        resolve();
        return describe();
    }

    @Override
    public boolean healthy() {
        resolve();
        return ok;
    }

    @Override
    public synchronized String describe() {
        return "OPENLOGIN(" + configuredName + ") " + (check != null ? bound.getClass().getSimpleName() + "#" + getter.getName() + "() -> "
                + check.getDeclaringClass().getSimpleName() + "#" + check.getName() + "(" + check.getParameterTypes()[0].getSimpleName() + ")" : "unresolved") + " last=" + problem;
    }

    private record Binding(Plugin plugin, Method getter, Method check, boolean byName) {
    }

    private synchronized Binding resolve() {
        Plugin p = find();
        if (p == null || !p.isEnabled()) {
            bound = null;
            getter = null;
            check = null;
            report("auth plugin '" + configuredName + "' missing or disabled", false);
            return null;
        }
        if (check != null && p == bound) {
            return new Binding(bound, getter, check, byName);
        }
        long now = millis.getAsLong();
        if (p == bound && now < nextDiscovery) {
            return null;
        }
        bound = p;
        String tried = discover(p);
        if (tried == null) {
            report("ok", true);
            log.info("[auth] bound to " + p.getName() + ": " + describe());
            return new Binding(bound, getter, check, byName);
        }
        nextDiscovery = now + RETRY_MS;
        report(tried, false);
        log.warning("[auth] could not bind to " + p.getName() + ": " + tried);
        return null;
    }

    /** Returns null on success (fields set) or a problem description. */
    private String discover(Plugin p) {
        String root = rootPackage(p.getClass());
        List<Method> getters = new ArrayList<>();
        for (Method m : p.getClass().getMethods()) {
            Class<?> r = m.getReturnType();
            if (m.getParameterCount() == 0 && r != void.class && !r.isPrimitive() && r != String.class && !Modifier.isStatic(m.getModifiers())
                    && m.getName().startsWith("get") && m.getDeclaringClass().getName().startsWith(root)) {
                getters.add(m);
            }
        }
        getters.sort(Comparator.comparing(Method::getName));
        if (getters.isEmpty()) {
            return "no login-manager getter found on " + p.getClass().getSimpleName() + " (package " + root + ")";
        }
        List<String> tried = new ArrayList<>();
        for (Method g : getters) {
            Object manager;
            try {
                g.setAccessible(true);
                manager = g.invoke(p);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                manager = null;
            }
            if (manager == null) {
                tried.add(g.getName() + "()=null");
                continue;
            }
            Method c = findCheck(manager.getClass());
            if (c != null) {
                getter = g;
                check = c;
                byName = c.getParameterTypes()[0] == String.class;
                return null;
            }
            tried.add(g.getName() + "()->" + manager.getClass().getSimpleName());
        }
        return "no " + CHECKS + " method found via " + tried;
    }

    private static Method findCheck(Class<?> c) {
        for (String name : CHECKS) {
            for (Method m : c.getMethods()) {
                if (!m.getName().equals(name) || m.getParameterCount() != 1 || (m.getReturnType() != boolean.class && m.getReturnType() != Boolean.class)) {
                    continue;
                }
                Class<?> pt = m.getParameterTypes()[0];
                if (pt == String.class || (pt != Object.class && pt.isAssignableFrom(Player.class))) {
                    try {
                        m.setAccessible(true);
                    } catch (RuntimeException ignored) {
                        // the invocation reports the real problem
                    }
                    return m;
                }
            }
        }
        return null;
    }

    static String rootPackage(Class<?> c) {
        String[] parts = c.getName().split("\\.");
        if (parts.length >= 4) {
            return String.join(".", Arrays.copyOf(parts, 3));
        }
        if (parts.length > 1) {
            return String.join(".", Arrays.copyOf(parts, parts.length - 1));
        }
        return c.getName();
    }

    private static boolean truth(Object r) {
        return r instanceof Boolean b && b;
    }

    private void report(String text, boolean healthy) {
        problem = text;
        ok = healthy;
    }

    private Plugin find() {
        List<String> wanted = new ArrayList<>();
        wanted.add(norm(configuredName));
        for (String n : ALSO_TRY) {
            wanted.add(norm(n));
        }
        Plugin[] all = plugins.get();
        for (String w : wanted) {
            for (Plugin p : all) {
                if (norm(p.getName()).equals(w)) {
                    return p;
                }
            }
        }
        return null;
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
