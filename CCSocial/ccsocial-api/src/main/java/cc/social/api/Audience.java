package cc.social.api;

/**
 * Who a privacy setting applies to. Which values a given {@link PrivacySetting} accepts is documented on the setting.
 * For online-status visibility {@link #NOBODY} means "hidden".
 */
public enum Audience {
    EVERYONE, FRIENDS, NOBODY
}
