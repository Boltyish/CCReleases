package cc.social.platform;

import java.util.Locale;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** Name lookup over the plugin manager (case/punctuation-insensitive). */
public final class Plugins {
    private Plugins() {
    }

    public static final Function<String, PluginRef> LIVE = name -> {
        String want = norm(name);
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            if (norm(p.getName()).equals(want)) {
                return new PluginRef(p.getName(), p, p.isEnabled());
            }
        }
        return null;
    };

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
