package cc.social.platform;

import java.lang.reflect.Method;
import java.util.function.Function;
import org.bukkit.entity.Player;

/**
 * Read-only reflective view of EssentialsX: {@code Essentials#getUser(Player)} then {@code User#isMuted()} (or
 * {@code getMuted()}) and {@code User#isVanished()}. Nothing is called until it is verified that the methods exist, so an
 * EssentialsX that changes shape results in "unverified", never in a guess.
 */
public final class Essentials {
    private final Function<String, PluginRef> plugins;
    private volatile String problem = "not probed";
    private Object boundInstance;
    private Method getUser;
    private Method muted;
    private Method vanished;

    public Essentials(Function<String, PluginRef> plugins) {
        this.plugins = plugins;
    }

    public boolean installed() {
        PluginRef r = plugins.apply("Essentials");
        return r != null && r.enabled();
    }

    /** True when the mute query is bound and callable. */
    public synchronized boolean muteVerifiable() {
        bind();
        return muted != null;
    }

    public synchronized String describe() {
        bind();
        return muted != null ? "EssentialsX user API bound (" + muted.getName() + (vanished != null ? ", isVanished" : ", no isVanished") + ")" : problem;
    }

    private void bind() {
        PluginRef r = plugins.apply("Essentials");
        if (r == null || !r.enabled()) {
            boundInstance = null;
            getUser = null;
            muted = null;
            vanished = null;
            problem = "EssentialsX not installed or not enabled";
            return;
        }
        if (r.instance() == boundInstance && muted != null) {
            return;
        }
        boundInstance = r.instance();
        getUser = null;
        muted = null;
        vanished = null;
        try {
            for (Method m : r.instance().getClass().getMethods()) {
                if (m.getName().equals("getUser") && m.getParameterCount() == 1 && m.getParameterTypes()[0].isAssignableFrom(Player.class)
                        && m.getParameterTypes()[0] != Object.class) {
                    getUser = m;
                    break;
                }
            }
            if (getUser == null) {
                problem = "Essentials#getUser(Player) not found";
                return;
            }
            Class<?> userType = getUser.getReturnType();
            muted = noArgBoolean(userType, "isMuted");
            if (muted == null) {
                muted = noArgBoolean(userType, "getMuted");
            }
            vanished = noArgBoolean(userType, "isVanished");
            if (muted == null) {
                problem = "Essentials user has neither isMuted() nor getMuted()";
                getUser = null;
            } else {
                problem = "ok";
            }
        } catch (RuntimeException | LinkageError e) {
            problem = "Essentials probe failed: " + e.getClass().getSimpleName();
            muted = null;
        }
    }

    private static Method noArgBoolean(Class<?> c, String name) {
        try {
            Method m = c.getMethod(name);
            return m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class ? m : null;
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /** Muted = true, not muted = false, null = cannot tell (caller must fail closed). */
    public synchronized Boolean isMuted(Player p) {
        bind();
        if (muted == null) {
            return null;
        }
        try {
            Object user = getUser.invoke(boundInstance, p);
            return user == null ? null : (Boolean) muted.invoke(user);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** True when Essentials says the player is vanished. A failed or unavailable query answers false (the metadata and canSee checks still apply). */
    public synchronized boolean isVanished(Player p) {
        bind();
        if (vanished == null || getUser == null) {
            return false;
        }
        try {
            Object user = getUser.invoke(boundInstance, p);
            return user != null && Boolean.TRUE.equals(vanished.invoke(user));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }
}
