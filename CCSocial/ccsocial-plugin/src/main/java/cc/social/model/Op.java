package cc.social.model;

import java.util.UUID;

/** Result of one social operation: what happened, and to whom (name is the public username as stored by CCSocial). */
public record Op(Status status, UUID other, String otherName, long extra) {
    public boolean ok() {
        return status.ok();
    }

    public static Op of(Status s) {
        return new Op(s, null, "", 0);
    }

    public static Op of(Status s, UUID other, String name) {
        return new Op(s, other, name == null ? "" : name, 0);
    }
}
