package cc.social.api.event;

import org.bukkit.event.Event;

/**
 * Base of every CCSocial lifecycle event. Events are fired on the MAIN thread AFTER the change is complete (they cannot be
 * cancelled) and carry account UUIDs only. Do not store the events; do not treat them as permission for anything.
 */
public abstract class SocialEvent extends Event {
    protected SocialEvent() {
        super(false);
    }
}
