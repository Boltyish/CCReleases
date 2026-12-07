package cc.social.api.event;

import java.util.UUID;
import org.bukkit.event.HandlerList;

import cc.social.api.PrivacySetting;
/** An account changed one of its privacy settings. Carries the setting and its new value only, never the rest of the account's settings. */

public final class SocialPrivacyChangedEvent extends SocialEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID account;
    private final PrivacySetting setting;
    private final String newValue;

    public SocialPrivacyChangedEvent(UUID account, PrivacySetting setting, String newValue) {
        this.account = account;
        this.setting = setting;
        this.newValue = newValue;
    }

    public UUID getAccount() {
        return account;
    }

    public PrivacySetting getSetting() {
        return setting;
    }

    /** An {@link cc.social.api.Audience} name or "true"/"false". */
    public String getNewValue() {
        return newValue;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
