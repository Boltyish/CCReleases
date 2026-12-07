package cc.social.storage;

import cc.social.api.Audience;
import cc.social.api.Eligibility;
import cc.social.api.InviteKind;
import cc.social.model.AccountState;
import cc.social.model.Entries;
import cc.social.model.Op;
import cc.social.model.Privacy;
import cc.social.model.PrivacyRules;
import cc.social.model.Status;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Every SQL statement of CCSocial. Methods take an open connection and run INSIDE the caller's transaction (see {@link Db}), so
 * each public operation is atomic: validation and write happen together, and UNIQUE/PRIMARY KEY constraints are the last line
 * of defence against duplicates. Nothing here touches Bukkit.
 */
public final class Store {
    /** Configurable limits, copied from the validated settings for one operation. */
    public record Limits(int maxFriends, int maxOutgoing, int maxIncoming, int maxFavorites, int maxBlocked, long expiryMillis) {
    }

    private Store() {
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private static String s(UUID id) {
        return id.toString();
    }

    private static String lo(UUID a, UUID b) {
        return a.toString().compareTo(b.toString()) < 0 ? a.toString() : b.toString();
    }

    private static String hi(UUID a, UUID b) {
        return a.toString().compareTo(b.toString()) < 0 ? b.toString() : a.toString();
    }

    private static long count(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) {
            bind(p, args);
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    private static boolean exists(Connection c, String sql, Object... args) throws SQLException {
        return count(c, "SELECT EXISTS(" + sql + ")", args) > 0;
    }

    private static int update(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) {
            bind(p, args);
            return p.executeUpdate();
        }
    }

    private static void bind(PreparedStatement p, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) {
            Object a = args[i];
            if (a instanceof UUID u) {
                p.setString(i + 1, u.toString());
            } else if (a instanceof Long l) {
                p.setLong(i + 1, l);
            } else if (a instanceof Integer n) {
                p.setInt(i + 1, n);
            } else {
                p.setString(i + 1, (String) a);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ accounts

    public static void upsertPlayer(Connection c, UUID id, String name, long now) throws SQLException {
        update(c, "INSERT INTO player(uuid, name, name_lower, first_seen, last_seen) VALUES(?, ?, ?, ?, ?)"
                + " ON CONFLICT(uuid) DO UPDATE SET name = excluded.name, name_lower = excluded.name_lower, last_seen = excluded.last_seen",
                id, name, name.toLowerCase(Locale.ROOT), now, now);
    }

    public static Optional<Entries.Known> byName(Connection c, String name) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT uuid, name, last_seen FROM player WHERE name_lower = ? ORDER BY last_seen DESC LIMIT 1")) {
            p.setString(1, name.toLowerCase(Locale.ROOT));
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? Optional.of(new Entries.Known(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getLong(3))) : Optional.empty();
            }
        }
    }

    public static String nameOf(Connection c, UUID id) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT name FROM player WHERE uuid = ?")) {
            p.setString(1, s(id));
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? rs.getString(1) : "";
            }
        }
    }

    public static boolean known(Connection c, UUID id) throws SQLException {
        return exists(c, "SELECT 1 FROM player WHERE uuid = ?", id);
    }

    /** Known accounts whose name starts with {@code prefix} (case-insensitive), most recently seen first. */
    public static List<Entries.Known> search(Connection c, String prefix, int limit) throws SQLException {
        String esc = prefix.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        List<Entries.Known> out = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement("SELECT uuid, name, last_seen FROM player WHERE name_lower LIKE ? ESCAPE '\\' ORDER BY last_seen DESC LIMIT ?")) {
            p.setString(1, esc);
            p.setInt(2, limit);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    out.add(new Entries.Known(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getLong(3)));
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------------ reads

    public static Privacy privacy(Connection c, UUID id, Privacy defaults) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT friend_requests, party_invites, online_status, notify_friend_join, notify_requests, notify_party_invites, public_stats FROM privacy WHERE uuid = ?")) {
            p.setString(1, s(id));
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next()) {
                    return defaults;
                }
                return new Privacy(Privacy.parseAudience(rs.getString(1), defaults.friendRequests()), Privacy.parseAudience(rs.getString(2), defaults.partyInvites()),
                        Privacy.parseAudience(rs.getString(3), defaults.onlineStatus()), rs.getInt(4) != 0, rs.getInt(5) != 0, rs.getInt(6) != 0,
                        Privacy.parseAudience(rs.getString(7), defaults.publicStats()));
            }
        }
    }

    public static boolean areFriends(Connection c, UUID a, UUID b) throws SQLException {
        return exists(c, "SELECT 1 FROM friendship WHERE a = ? AND b = ?", lo(a, b), hi(a, b));
    }

    public static boolean blocked(Connection c, UUID blocker, UUID blocked) throws SQLException {
        return exists(c, "SELECT 1 FROM block WHERE blocker = ? AND blocked = ?", blocker, blocked);
    }

    public static boolean blockedEitherWay(Connection c, UUID a, UUID b) throws SQLException {
        return blocked(c, a, b) || blocked(c, b, a);
    }

    public static long friendCount(Connection c, UUID id) throws SQLException {
        return count(c, "SELECT COUNT(*) FROM friendship WHERE a = ? OR b = ?", id, id);
    }

    /** Everything a menu or cache-backed answer needs about one account, in this transaction's consistent view. */
    public static AccountState load(Connection c, UUID id, long now, Privacy defaults) throws SQLException {
        Privacy privacy = privacy(c, id, defaults);
        Set<UUID> favorites = new HashSet<>();
        try (PreparedStatement p = c.prepareStatement("SELECT friend FROM favorite WHERE owner = ?")) {
            p.setString(1, s(id));
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    favorites.add(UUID.fromString(rs.getString(1)));
                }
            }
        }
        List<Entries.Friend> friends = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement("SELECT CASE WHEN f.a = ? THEN f.b ELSE f.a END AS other, f.created_at, COALESCE(pl.name, '')"
                + " FROM friendship f LEFT JOIN player pl ON pl.uuid = CASE WHEN f.a = ? THEN f.b ELSE f.a END WHERE f.a = ? OR f.b = ?")) {
            p.setString(1, s(id));
            p.setString(2, s(id));
            p.setString(3, s(id));
            p.setString(4, s(id));
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    UUID other = UUID.fromString(rs.getString(1));
                    friends.add(new Entries.Friend(other, rs.getString(3), rs.getLong(2), favorites.contains(other)));
                }
            }
        }
        List<Entries.Request> incoming = requests(c, "SELECT r.from_uuid, r.created_at, r.expires_at, COALESCE(pl.name, '') FROM friend_request r LEFT JOIN player pl ON pl.uuid = r.from_uuid WHERE r.to_uuid = ? AND r.expires_at > ? ORDER BY r.created_at DESC", id, now);
        List<Entries.Request> outgoing = requests(c, "SELECT r.to_uuid, r.created_at, r.expires_at, COALESCE(pl.name, '') FROM friend_request r LEFT JOIN player pl ON pl.uuid = r.to_uuid WHERE r.from_uuid = ? AND r.expires_at > ? ORDER BY r.created_at DESC", id, now);
        List<Entries.Blocked> blocked = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement("SELECT b.blocked, b.created_at, COALESCE(pl.name, '') FROM block b LEFT JOIN player pl ON pl.uuid = b.blocked WHERE b.blocker = ? ORDER BY b.created_at DESC")) {
            p.setString(1, s(id));
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    blocked.add(new Entries.Blocked(UUID.fromString(rs.getString(1)), rs.getString(3), rs.getLong(2)));
                }
            }
        }
        Set<UUID> blockedBy = new HashSet<>();
        try (PreparedStatement p = c.prepareStatement("SELECT blocker FROM block WHERE blocked = ? LIMIT 5000")) {
            p.setString(1, s(id));
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    blockedBy.add(UUID.fromString(rs.getString(1)));
                }
            }
        }
        return new AccountState(id, privacy, friends, incoming, outgoing, blocked, blockedBy, now);
    }

    private static List<Entries.Request> requests(Connection c, String sql, UUID id, long now) throws SQLException {
        List<Entries.Request> out = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement(sql)) {
            p.setString(1, s(id));
            p.setLong(2, now);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    out.add(new Entries.Request(UUID.fromString(rs.getString(1)), rs.getString(4), rs.getLong(2), rs.getLong(3)));
                }
            }
        }
        return out;
    }

    /** Authoritative invitation check for offline accounts; the same {@link PrivacyRules} the cache path uses. */
    public static Eligibility eligibility(Connection c, UUID inviter, UUID invitee, InviteKind kind, Privacy defaults) throws SQLException {
        boolean same = inviter.equals(invitee);
        if (same) {
            return Eligibility.SELF;
        }
        boolean known = known(c, invitee);
        boolean blocked = known && blockedEitherWay(c, inviter, invitee);
        boolean friends = known && areFriends(c, inviter, invitee);
        return PrivacyRules.canInvite(false, known, blocked, friends, known ? privacy(c, invitee, defaults) : defaults, kind);
    }

    // ------------------------------------------------------------------------------------------------ friend requests

    public static int purgeExpired(Connection c, long now) throws SQLException {
        return update(c, "DELETE FROM friend_request WHERE expires_at <= ?", now);
    }

    public static Op sendRequest(Connection c, UUID from, UUID to, long now, Limits lim, Privacy defaults) throws SQLException {
        if (from.equals(to)) {
            return Op.of(Status.SELF);
        }
        purgeExpired(c, now);
        if (!known(c, to)) {
            return Op.of(Status.UNKNOWN_PLAYER);
        }
        String name = nameOf(c, to);
        if (blocked(c, from, to)) {
            return Op.of(Status.YOU_BLOCKED, to, name);
        }
        if (blocked(c, to, from)) {
            return Op.of(Status.UNAVAILABLE, to, name); // never says who blocked whom
        }
        if (areFriends(c, from, to)) {
            return Op.of(Status.ALREADY_FRIENDS, to, name);
        }
        if (exists(c, "SELECT 1 FROM friend_request WHERE from_uuid = ? AND to_uuid = ?", from, to)) {
            return Op.of(Status.DUPLICATE_REQUEST, to, name);
        }
        if (exists(c, "SELECT 1 FROM friend_request WHERE from_uuid = ? AND to_uuid = ?", to, from)) {
            Op accepted = accept(c, from, to, now, lim);
            return accepted.status() == Status.ACCEPTED ? Op.of(Status.ACCEPTED_MUTUAL, to, name) : accepted;
        }
        if (privacy(c, to, defaults).friendRequests() == Audience.NOBODY) {
            return Op.of(Status.UNAVAILABLE, to, name);
        }
        if (friendCount(c, from) >= lim.maxFriends()) {
            return Op.of(Status.YOU_FULL, to, name);
        }
        if (friendCount(c, to) >= lim.maxFriends()) {
            return Op.of(Status.THEY_FULL, to, name);
        }
        if (count(c, "SELECT COUNT(*) FROM friend_request WHERE from_uuid = ?", from) >= lim.maxOutgoing()) {
            return Op.of(Status.TOO_MANY_PENDING, to, name);
        }
        if (count(c, "SELECT COUNT(*) FROM friend_request WHERE to_uuid = ?", to) >= lim.maxIncoming()) {
            return Op.of(Status.UNAVAILABLE, to, name);
        }
        long expires = now + lim.expiryMillis();
        update(c, "INSERT INTO friend_request(from_uuid, to_uuid, created_at, expires_at) VALUES(?, ?, ?, ?)", from, to, now, expires);
        return new Op(Status.SENT, to, name, expires);
    }

    /** {@code acceptor} accepts the request {@code sender} sent to them. Only the recipient can ever accept. */
    public static Op accept(Connection c, UUID acceptor, UUID sender, long now, Limits lim) throws SQLException {
        purgeExpired(c, now);
        String name = nameOf(c, sender);
        if (!exists(c, "SELECT 1 FROM friend_request WHERE from_uuid = ? AND to_uuid = ?", sender, acceptor)) {
            return Op.of(Status.NO_SUCH_REQUEST, sender, name);
        }
        if (blockedEitherWay(c, acceptor, sender)) {
            update(c, "DELETE FROM friend_request WHERE (from_uuid = ? AND to_uuid = ?) OR (from_uuid = ? AND to_uuid = ?)", sender, acceptor, acceptor, sender);
            return Op.of(Status.UNAVAILABLE, sender, name);
        }
        if (areFriends(c, acceptor, sender)) {
            update(c, "DELETE FROM friend_request WHERE (from_uuid = ? AND to_uuid = ?) OR (from_uuid = ? AND to_uuid = ?)", sender, acceptor, acceptor, sender);
            return Op.of(Status.ALREADY_FRIENDS, sender, name);
        }
        if (friendCount(c, acceptor) >= lim.maxFriends()) {
            return Op.of(Status.YOU_FULL, sender, name);
        }
        if (friendCount(c, sender) >= lim.maxFriends()) {
            return Op.of(Status.THEY_FULL, sender, name);
        }
        update(c, "DELETE FROM friend_request WHERE (from_uuid = ? AND to_uuid = ?) OR (from_uuid = ? AND to_uuid = ?)", sender, acceptor, acceptor, sender);
        update(c, "INSERT INTO friendship(a, b, created_at) VALUES(?, ?, ?)", lo(acceptor, sender), hi(acceptor, sender), now);
        return Op.of(Status.ACCEPTED, sender, name);
    }

    public static Op deny(Connection c, UUID recipient, UUID sender) throws SQLException {
        int n = update(c, "DELETE FROM friend_request WHERE from_uuid = ? AND to_uuid = ?", sender, recipient);
        return Op.of(n > 0 ? Status.DECLINED : Status.NO_SUCH_REQUEST, sender, nameOf(c, sender));
    }

    public static Op cancel(Connection c, UUID sender, UUID recipient) throws SQLException {
        int n = update(c, "DELETE FROM friend_request WHERE from_uuid = ? AND to_uuid = ?", sender, recipient);
        return Op.of(n > 0 ? Status.CANCELLED : Status.NO_SUCH_REQUEST, recipient, nameOf(c, recipient));
    }

    // ------------------------------------------------------------------------------------------------ friendships

    public static Op removeFriend(Connection c, UUID a, UUID b) throws SQLException {
        int n = update(c, "DELETE FROM friendship WHERE a = ? AND b = ?", lo(a, b), hi(a, b));
        update(c, "DELETE FROM favorite WHERE (owner = ? AND friend = ?) OR (owner = ? AND friend = ?)", a, b, b, a);
        return Op.of(n > 0 ? Status.REMOVED : Status.NOT_FRIENDS, b, nameOf(c, b));
    }

    public static Op setFavorite(Connection c, UUID owner, UUID friend, boolean favorite, Limits lim, long now) throws SQLException {
        String name = nameOf(c, friend);
        if (!areFriends(c, owner, friend)) {
            return Op.of(Status.NOT_FRIENDS, friend, name);
        }
        if (favorite) {
            if (!exists(c, "SELECT 1 FROM favorite WHERE owner = ? AND friend = ?", owner, friend)
                    && count(c, "SELECT COUNT(*) FROM favorite WHERE owner = ?", owner) >= lim.maxFavorites()) {
                return Op.of(Status.FAVORITES_FULL, friend, name);
            }
            update(c, "INSERT OR IGNORE INTO favorite(owner, friend, created_at) VALUES(?, ?, ?)", owner, friend, now);
            return Op.of(Status.FAVORITED, friend, name);
        }
        update(c, "DELETE FROM favorite WHERE owner = ? AND friend = ?", owner, friend);
        return Op.of(Status.UNFAVORITED, friend, name);
    }

    // ------------------------------------------------------------------------------------------------ blocking

    /** Blocks {@code target}: ends any friendship and cancels every pending request between the two accounts, in one transaction. extra = 1 when a friendship ended. */
    public static Op block(Connection c, UUID blocker, UUID target, long now, Limits lim) throws SQLException {
        if (blocker.equals(target)) {
            return Op.of(Status.SELF);
        }
        if (!known(c, target)) {
            return Op.of(Status.UNKNOWN_PLAYER);
        }
        String name = nameOf(c, target);
        if (blocked(c, blocker, target)) {
            return Op.of(Status.ALREADY_BLOCKED, target, name);
        }
        if (count(c, "SELECT COUNT(*) FROM block WHERE blocker = ?", blocker) >= lim.maxBlocked()) {
            return Op.of(Status.BLOCK_LIST_FULL, target, name);
        }
        update(c, "INSERT INTO block(blocker, blocked, created_at) VALUES(?, ?, ?)", blocker, target, now);
        int ended = update(c, "DELETE FROM friendship WHERE a = ? AND b = ?", lo(blocker, target), hi(blocker, target));
        update(c, "DELETE FROM favorite WHERE (owner = ? AND friend = ?) OR (owner = ? AND friend = ?)", blocker, target, target, blocker);
        update(c, "DELETE FROM friend_request WHERE (from_uuid = ? AND to_uuid = ?) OR (from_uuid = ? AND to_uuid = ?)", blocker, target, target, blocker);
        return new Op(Status.BLOCKED, target, name, ended);
    }

    public static Op unblock(Connection c, UUID blocker, UUID target) throws SQLException {
        int n = update(c, "DELETE FROM block WHERE blocker = ? AND blocked = ?", blocker, target);
        return Op.of(n > 0 ? Status.UNBLOCKED : Status.NOT_BLOCKED, target, nameOf(c, target));
    }

    // ------------------------------------------------------------------------------------------------ privacy

    public static void savePrivacy(Connection c, UUID id, Privacy p, long now) throws SQLException {
        update(c, "INSERT INTO privacy(uuid, friend_requests, party_invites, online_status, notify_friend_join, notify_requests, notify_party_invites, public_stats, updated_at)"
                + " VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT(uuid) DO UPDATE SET friend_requests = excluded.friend_requests, party_invites = excluded.party_invites,"
                + " online_status = excluded.online_status, notify_friend_join = excluded.notify_friend_join, notify_requests = excluded.notify_requests,"
                + " notify_party_invites = excluded.notify_party_invites, public_stats = excluded.public_stats, updated_at = excluded.updated_at",
                id, p.friendRequests().name(), p.partyInvites().name(), p.onlineStatus().name(), p.notifyFriendJoin() ? 1 : 0, p.notifyRequests() ? 1 : 0,
                p.notifyPartyInvites() ? 1 : 0, p.publicStats().name(), now);
    }

    // ------------------------------------------------------------------------------------------------ diagnostics

    /** Aggregate row counts only: no names, no UUIDs. */
    public static Map<String, Long> counts(Connection c) throws SQLException {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("accounts", count(c, "SELECT COUNT(*) FROM player"));
        m.put("friendships", count(c, "SELECT COUNT(*) FROM friendship"));
        m.put("pendingRequests", count(c, "SELECT COUNT(*) FROM friend_request"));
        m.put("favorites", count(c, "SELECT COUNT(*) FROM favorite"));
        m.put("blocks", count(c, "SELECT COUNT(*) FROM block"));
        m.put("privacyRows", count(c, "SELECT COUNT(*) FROM privacy"));
        return m;
    }

    public static Map<String, String> meta(Connection c) throws SQLException {
        Map<String, String> m = new LinkedHashMap<>();
        try (PreparedStatement p = c.prepareStatement("SELECT k, v FROM meta ORDER BY k"); ResultSet rs = p.executeQuery()) {
            while (rs.next()) {
                m.put(rs.getString(1), rs.getString(2));
            }
        }
        return m;
    }

    public static void putMeta(Connection c, String k, String v) throws SQLException {
        update(c, "INSERT INTO meta(k, v) VALUES(?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v", k, v);
    }
}
