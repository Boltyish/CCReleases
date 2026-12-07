package cc.social.api;

/** Handle returned by provider registration. Providers are also removed automatically when their owning plugin disables. */
public interface Registration {
    String id();

    boolean isActive();

    void unregister();
}
