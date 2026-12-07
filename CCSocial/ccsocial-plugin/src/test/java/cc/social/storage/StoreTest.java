package cc.social.storage;

import static org.junit.jupiter.api.Assertions.*;

import cc.social.api.Audience;
import cc.social.api.Eligibility;
import cc.social.api.InviteKind;
import cc.social.model.AccountState;
import cc.social.model.Op;
import cc.social.model.Privacy;
import cc.social.model.Status;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Automated: real SQL against an in-memory SQLite database (no Bukkit). */
class StoreTest {
    static final Store.Limits LIM = new Store.Limits(3, 2, 3, 1, 2, 7 * 86_400_000L);
    static final Privacy D = Privacy.DEFAULTS;
    static final long T0 = 1_000_000L;

    Db db;
    Connection c;
    UUID a = UUID.randomUUID(), b = UUID.randomUUID(), x = UUID.randomUUID(), y = UUID.randomUUID();

    @BeforeEach
    void open() throws SQLException {
        db = Db.openDirect(null, Logger.getLogger("test"));
        c = db.call(conn -> conn);
        Schema.migrate(c, null, Logger.getLogger("test"));
        Store.upsertPlayer(c, a, "Alice", T0);
        Store.upsertPlayer(c, b, "Bob", T0);
        Store.upsertPlayer(c, x, "Xena", T0);
        Store.upsertPlayer(c, y, "Yuri", T0);
    }

    @AfterEach
    void close() {
        db.close();
    }

    Op send(UUID f, UUID t) throws SQLException {
        return Store.sendRequest(c, f, t, T0, LIM, D);
    }

    void befriend(UUID p, UUID q) throws SQLException {
        assertEquals(Status.SENT, send(p, q).status());
        assertEquals(Status.ACCEPTED, Store.accept(c, q, p, T0, LIM).status());
    }

    @Test
    void requestThenAcceptCreatesOneMutualFriendship() throws SQLException {
        assertEquals(Status.SENT, send(a, b).status());
        assertEquals(Status.ACCEPTED, Store.accept(c, b, a, T0, LIM).status());
        assertTrue(Store.areFriends(c, a, b));
        assertTrue(Store.areFriends(c, b, a));
        assertEquals(1, Store.load(c, a, T0, D).friends().size());
        assertEquals(1, Store.load(c, b, T0, D).friends().size());
        assertTrue(Store.load(c, a, T0, D).outgoing().isEmpty());
    }

    @Test
    void onlyTheRecipientCanAccept() throws SQLException {
        send(a, b);
        assertEquals(Status.NO_SUCH_REQUEST, Store.accept(c, a, b, T0, LIM).status(), "the sender cannot accept their own request");
        assertEquals(Status.NO_SUCH_REQUEST, Store.accept(c, x, a, T0, LIM).status(), "a third party cannot accept");
        assertFalse(Store.areFriends(c, a, b));
    }

    @Test
    void duplicateAndSelfRequestsAreRejected() throws SQLException {
        assertEquals(Status.SELF, send(a, a).status());
        send(a, b);
        assertEquals(Status.DUPLICATE_REQUEST, send(a, b).status());
        assertEquals(1, Store.load(c, b, T0, D).incoming().size());
    }

    @Test
    void crossingRequestsBecomeFriends() throws SQLException {
        send(a, b);
        assertEquals(Status.ACCEPTED_MUTUAL, send(b, a).status());
        assertTrue(Store.areFriends(c, a, b));
        assertEquals(0, Store.counts(c).get("pendingRequests"));
    }

    @Test
    void alreadyFriendsAndUnknownPlayer() throws SQLException {
        befriend(a, b);
        assertEquals(Status.ALREADY_FRIENDS, send(a, b).status());
        assertEquals(Status.UNKNOWN_PLAYER, send(a, UUID.randomUUID()).status());
    }

    @Test
    void requestsExpire() throws SQLException {
        send(a, b);
        long later = T0 + LIM.expiryMillis() + 1;
        assertEquals(Status.NO_SUCH_REQUEST, Store.accept(c, b, a, later, LIM).status());
        assertFalse(Store.areFriends(c, a, b));
        assertTrue(Store.load(c, b, later, D).incoming().isEmpty());
    }

    @Test
    void purgeRemovesOnlyExpiredRequests() throws SQLException {
        send(a, b);
        assertEquals(0, Store.purgeExpired(c, T0 + 1000));
        assertEquals(1, Store.purgeExpired(c, T0 + LIM.expiryMillis()));
    }

    @Test
    void denyAndCancel() throws SQLException {
        send(a, b);
        assertEquals(Status.DECLINED, Store.deny(c, b, a).status());
        assertEquals(Status.NO_SUCH_REQUEST, Store.deny(c, b, a).status());
        send(a, b);
        assertEquals(Status.CANCELLED, Store.cancel(c, a, b).status());
        assertEquals(Status.NO_SUCH_REQUEST, Store.cancel(c, a, b).status());
        assertFalse(Store.areFriends(c, a, b));
    }

    @Test
    void limitsAreEnforcedOnBothSides() throws SQLException {
        // outgoing limit is 2
        send(a, b);
        send(a, x);
        assertEquals(Status.TOO_MANY_PENDING, send(a, y).status());
        // friend limit is 3 for the sender and the recipient
        Db d2 = Db.openDirect(null, Logger.getLogger("t2"));
        try {
            Connection c2 = d2.call(conn -> conn);
            Schema.migrate(c2, null, Logger.getLogger("t2"));
            UUID hub = UUID.randomUUID();
            Store.upsertPlayer(c2, hub, "Hub", T0);
            Store.Limits lim = new Store.Limits(2, 10, 10, 1, 2, LIM.expiryMillis());
            UUID[] f = {UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()};
            for (int i = 0; i < 3; i++) {
                Store.upsertPlayer(c2, f[i], "F" + i, T0);
            }
            for (int i = 0; i < 2; i++) {
                Store.sendRequest(c2, hub, f[i], T0, lim, D);
                assertEquals(Status.ACCEPTED, Store.accept(c2, f[i], hub, T0, lim).status());
            }
            assertEquals(Status.YOU_FULL, Store.sendRequest(c2, hub, f[2], T0, lim, D).status());
            assertEquals(Status.THEY_FULL, Store.sendRequest(c2, f[2], hub, T0, lim, D).status());
        } finally {
            d2.close();
        }
    }

    @Test
    void removeFriendIsMutualAndClearsFavorites() throws SQLException {
        befriend(a, b);
        assertEquals(Status.FAVORITED, Store.setFavorite(c, a, b, true, LIM, T0).status());
        assertEquals(Status.REMOVED, Store.removeFriend(c, b, a).status());
        assertFalse(Store.areFriends(c, a, b));
        assertEquals(0, Store.counts(c).get("favorites"));
        assertEquals(Status.NOT_FRIENDS, Store.removeFriend(c, a, b).status());
    }

    @Test
    void favoritesNeedFriendshipAndRespectTheLimit() throws SQLException {
        assertEquals(Status.NOT_FRIENDS, Store.setFavorite(c, a, b, true, LIM, T0).status());
        befriend(a, b);
        befriend(a, x);
        assertEquals(Status.FAVORITED, Store.setFavorite(c, a, b, true, LIM, T0).status());
        assertEquals(Status.FAVORITED, Store.setFavorite(c, a, b, true, LIM, T0).status(), "re-favoriting is idempotent");
        assertEquals(Status.FAVORITES_FULL, Store.setFavorite(c, a, x, true, LIM, T0).status());
        assertTrue(Store.load(c, a, T0, D).friend(b).favorite());
        assertFalse(Store.load(c, b, T0, D).friend(a).favorite(), "favorites are per owner");
        assertEquals(Status.UNFAVORITED, Store.setFavorite(c, a, b, false, LIM, T0).status());
    }

    @Test
    void blockingEndsFriendshipFavoritesAndRequests() throws SQLException {
        befriend(a, b);
        Store.setFavorite(c, b, a, true, LIM, T0);
        send(a, x);
        send(x, a); // crossing => friends, so use fresh pair for pending requests
        Op blocked = Store.block(c, a, b, T0, LIM);
        assertEquals(Status.BLOCKED, blocked.status());
        assertEquals(1, blocked.extra(), "a friendship ended");
        assertFalse(Store.areFriends(c, a, b));
        assertEquals(0, Store.counts(c).get("favorites"));
        // pending requests between the pair vanish
        send(y, a);
        assertEquals(Status.BLOCKED, Store.block(c, a, y, T0, LIM).status());
        assertEquals(0, Store.load(c, a, T0, D).incoming().stream().filter(r -> r.other().equals(y)).count());
    }

    @Test
    void blockedRelationsAreGenericForTheBlockedSide() throws SQLException {
        Store.block(c, a, b, T0, LIM);
        assertEquals(Status.YOU_BLOCKED, send(a, b).status(), "the blocker is told they blocked");
        Op fromBlocked = send(b, a);
        assertEquals(Status.UNAVAILABLE, fromBlocked.status(), "the blocked player only sees 'unavailable'");
        assertNotEquals(Status.YOU_BLOCKED, fromBlocked.status());
        assertFalse(Store.areFriends(c, a, b));
    }

    @Test
    void blockLimitAndUnblock() throws SQLException {
        assertEquals(Status.BLOCKED, Store.block(c, a, b, T0, LIM).status());
        assertEquals(Status.ALREADY_BLOCKED, Store.block(c, a, b, T0, LIM).status());
        assertEquals(Status.BLOCKED, Store.block(c, a, x, T0, LIM).status());
        assertEquals(Status.BLOCK_LIST_FULL, Store.block(c, a, y, T0, LIM).status());
        assertEquals(Status.UNBLOCKED, Store.unblock(c, a, b).status());
        assertEquals(Status.NOT_BLOCKED, Store.unblock(c, a, b).status());
        assertEquals(Status.SELF, Store.block(c, a, a, T0, LIM).status());
    }

    @Test
    void acceptIsBlockedWhenEitherSideBlockedInTheMeantime() throws SQLException {
        send(a, b);
        Store.block(c, b, a, T0, LIM); // also deletes the request
        assertEquals(Status.NO_SUCH_REQUEST, Store.accept(c, b, a, T0, LIM).status());
        assertFalse(Store.areFriends(c, a, b));
    }

    @Test
    void privacyDefaultsPersistAndGateRequests() throws SQLException {
        assertEquals(D, Store.privacy(c, b, D));
        Store.savePrivacy(c, b, D.with(cc.social.api.PrivacySetting.FRIEND_REQUESTS, "NOBODY"), T0);
        assertEquals(Audience.NOBODY, Store.privacy(c, b, D).friendRequests());
        assertEquals(Status.UNAVAILABLE, send(a, b).status());
        // but an existing request from them is still answerable (crossing requests)
        Store.savePrivacy(c, a, D, T0);
        assertEquals(Status.SENT, send(b, a).status());
        assertEquals(Status.ACCEPTED_MUTUAL, send(a, b).status(), "answering a request they already sent is not blocked by 'nobody'");
    }

    @Test
    void eligibilityIsCoarseAndPrivacyAware() throws SQLException {
        assertEquals(Eligibility.UNAVAILABLE, Store.eligibility(c, a, b, InviteKind.PARTY_INVITE, D), "default party invites: friends only");
        befriend(a, b);
        assertEquals(Eligibility.ALLOWED, Store.eligibility(c, a, b, InviteKind.PARTY_INVITE, D));
        Store.block(c, b, a, T0, LIM);
        assertEquals(Eligibility.UNAVAILABLE, Store.eligibility(c, a, b, InviteKind.PARTY_INVITE, D));
        assertEquals(Eligibility.SELF, Store.eligibility(c, a, a, InviteKind.PARTY_INVITE, D));
        assertEquals(Eligibility.UNAVAILABLE, Store.eligibility(c, a, UUID.randomUUID(), InviteKind.PARTY_INVITE, D), "unknown accounts look the same as blocked ones");
    }

    @Test
    void nameLookupIsCaseInsensitiveAndFollowsRenames() throws SQLException {
        assertEquals(a, Store.byName(c, "alice").orElseThrow().id());
        Store.upsertPlayer(c, a, "AliceNew", T0 + 5);
        assertTrue(Store.byName(c, "Alice").isEmpty() || Store.byName(c, "Alice").get().id().equals(a));
        assertEquals("AliceNew", Store.nameOf(c, a));
        assertEquals(1, Store.search(c, "alicen", 10).size());
    }

    @Test
    void searchEscapesLikeWildcards() throws SQLException {
        assertTrue(Store.search(c, "%", 10).isEmpty());
        assertTrue(Store.search(c, "_", 10).isEmpty());
    }

    @Test
    void sqlInjectionAttemptsAreInert() throws SQLException {
        Store.upsertPlayer(c, UUID.randomUUID(), "x'; DROP TABLE friendship;--", T0);
        assertTrue(Store.byName(c, "x'; DROP TABLE friendship;--").isPresent());
        assertEquals(0, Store.counts(c).get("friendships"));
    }

    @Test
    void countsExposeOnlyAggregates() throws SQLException {
        befriend(a, b);
        var counts = Store.counts(c);
        assertEquals(1L, counts.get("friendships"));
        counts.keySet().forEach(k -> assertFalse(k.toLowerCase().contains("name") || k.toLowerCase().contains("uuid")));
    }

    @Test
    void loadSnapshotIsConsistent() throws SQLException {
        befriend(a, b);
        send(x, a);
        Store.block(c, a, y, T0, LIM);
        AccountState s = Store.load(c, a, T0, D);
        assertTrue(s.isFriend(b));
        assertTrue(s.hasIncomingFrom(x));
        assertTrue(s.hasBlocked(y));
        assertTrue(Store.load(c, y, T0, D).isBlockedBy(a));
    }
}
