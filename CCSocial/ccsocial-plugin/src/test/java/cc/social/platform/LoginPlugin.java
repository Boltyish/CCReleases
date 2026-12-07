package cc.social.platform;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.java.JavaPluginLoader;

/** Test double shaped like a login plugin: an own-package getter returning a manager with isAuthenticated(String). */
public class LoginPlugin extends JavaPlugin {
    public static final Set<String> LOGGED_IN = new HashSet<>();
    public static boolean throwing;
    public static boolean nullManager;

    public LoginPlugin() {
        super();
    }

    protected LoginPlugin(JavaPluginLoader l, PluginDescriptionFile d, File f, File g) {
        super(l, d, f, g);
    }

    public Manager getLoginManager() {
        return nullManager ? null : new Manager();
    }

    public static class Manager {
        public boolean isAuthenticated(String name) {
            if (throwing) {
                throw new IllegalStateException("login backend down");
            }
            return LOGGED_IN.contains(name);
        }
    }
}
