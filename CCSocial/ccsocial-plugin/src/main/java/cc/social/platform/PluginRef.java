package cc.social.platform;

/** A loaded plugin as the adapters see it (name, instance, enabled); lets tests substitute fakes without a plugin.yml. */
public record PluginRef(String name, Object instance, boolean enabled) {
}
