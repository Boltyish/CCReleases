package cc.social.core;

import cc.social.Settings;
import cc.social.api.Answer;
import cc.social.api.ChatStatus;
import cc.social.api.Eligibility;
import cc.social.api.InviteKind;
import cc.social.api.PrivacySetting;
import cc.social.api.event.FriendRequestCreatedEvent;
import cc.social.api.event.FriendshipCreatedEvent;
import cc.social.api.event.FriendshipRemovedEvent;
import cc.social.api.event.PartyCreatedEvent;
import cc.social.api.event.PartyDisbandEvent;
import cc.social.api.event.PartyLeaderChangedEvent;
import cc.social.api.event.PartyMemberJoinEvent;
import cc.social.api.event.PartyMemberLeaveEvent;
import cc.social.api.event.SocialPrivacyChangedEvent;
import cc.social.api.PartyView;
import cc.social.model.AccountState;
import cc.social.model.Entries;
import cc.social.model.Op;
import cc.social.model.Privacy;
import cc.social.model.PrivacyRules;
import cc.social.model.Status;
import cc.social.platform.ChatGuard;
import cc.social.platform.Identity;
import cc.social.platform.Vanish;
import cc.social.storage.Db;
import cc.social.storage.Storage;
import cc.social.storage.Store;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/**
 * The heart of CCSocial. Persistent state (friends, requests, favourites, blocks, privacy) lives in SQLite and is only ever
 * changed by one atomic database transaction at a time on the storage thread; the online accounts' resulting state is cached in
 * memory so menus and API queries never touch the database on the main thread. Parties are session-only (see {@link Parties}).
 * Every public method must be called on the main thread and every returned future completes on the main thread.
 */
public final class SocialService implements Parties.Env, Parties.Listener {
    public enum State { STARTING, READY, DEGRADED, STOPPED }

    public enum ChatResult { SENT, NOT_VERIFIED, NOT_IN_PARTY, DISABLED, MUTED, RATE_LIMITED, EMPTY }

    public record ChatOutcome(ChatResult result, String detail) {
    }

    private final Supplier<Settings> settings;
    private final Storage storage;
    private final Identity identity;
    private final Vanish vanish;
    private final ChatGuard chatGuard;
    private final Sched sched;
    private final LongSupplier clock;
    private final Consumer<Event> events;
    private final Function<UUID, Player> players;
    private final Logger log;
    private final Map<UUID, AccountState> states = new ConcurrentHashMap<>();
    private final Set<UUID> tracked = ConcurrentHashMap.newKeySet();
    private final Map<UUID, String> names = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, String> e) {
            return size() > settings.get().nameCacheSize;
        }
    };
    private final Map<String, Long> cooldowns = new LinkedHashMap<>(64, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> e) {
            return size() > 4096;
        }
    };
    private final RateLimiter limiter;
    private final Presence presence;
    private final Notifier notifier;
    private final Parties parties;
    private volatile Consumer<UUID> changed = u -> { };
    private volatile State state = State.STARTING;

    public SocialService(Supplier<Settings> settings, Storage storage, Identity identity, Vanish vanish, ChatGuard chatGuard, Sched sched,
                         LongSupplier clock, Consumer<Event> events, Function<UUID, Player> players, Logger log) {
        this.settings = settings;
        this.storage = storage;
        this.identity = identity;
        this.vanish = vanish;
        this.chatGuard = chatGuard;
        this.sched = sched;
        this.clock = clock;
        this.events = events;
        this.players = players;
        this.log = log;
        this.limiter = new RateLimiter(clock, 4096);
        this.presence = new Presence(identity, vanish, states::get, () -> settings.get().defaults, players);
        this.notifier = new Notifier(settings, identity, states::get, clock, players);
        this.parties = new Parties(settings, clock, this, sched, this);
        this.state = storage.available() ? State.READY : State.DEGRADED;
    }

    // ------------------------------------------------------------------------------------------------ accessors

    public State state() {
        return state;
    }

    public void stop() {
        state = State.STOPPED;
    }

    public Parties parties() {
        return parties;
    }

    public Presence presence() {
        return presence;
    }

    public Notifier notifier() {
        return notifier;
    }

    public Identity identity() {
        return identity;
    }

    public Storage storage() {
        return storage;
    }

    public ChatGuard chatGuard() {
        return chatGuard;
    }

    public Settings settings() {
        return settings.get();
    }

    public long now() {
        return clock.getAsLong();
    }

    public int cachedStates() {
        return states.size();
    }

    public void onChanged(Consumer<UUID> listener) {
        this.changed = listener;
    }

    public Optional<AccountState> stateOf(UUID account) {
        return Optional.ofNullable(states.get(account));
    }

    public Optional<String> knownName(UUID account) {
        Player p = players.apply(account);
        if (p != null) {
            return Optional.of(p.getName());
        }
        synchronized (names) {
            return Optional.ofNullable(names.get(account));
        }
    }

    private String nameOf(UUID account) {
        return knownName(account).orElse("Someone");
    }

    private void remember(UUID id, String name) {
        if (name != null && !name.isEmpty()) {
            synchronized (names) {
                names.put(id, name);
            }
        }
    }

    private Store.Limits limits() {
        Settings s = settings.get();
        return new Store.Limits(s.maxFriends, s.maxOutgoing, s.maxIncoming, s.maxFavorites, s.maxBlocked, s.requestExpiryMillis);
    }

    private void fire(Event e) {
        try {
            events.accept(e);
        } catch (RuntimeException | LinkageError ex) {
            log.warning("[events] a listener failed for " + e.getEventName() + ": " + ex);
        }
    }

    // ------------------------------------------------------------------------------------------------ database bridge

    private <R> CompletableFuture<R> tx(Db.Work<R> work, UUID... touched) {
        if (!storage.available()) {
            return CompletableFuture.failedFuture(new java.sql.SQLException("storage unavailable"));
        }
        CompletableFuture<R> out = new CompletableFuture<>();
        storage.db().submit(c -> {
            R r = work.run(c);
            long now = clock.getAsLong();
            for (UUID u : touched) {
                if (tracked.contains(u)) {
                    states.put(u, Store.load(c, u, now, settings.get().defaults));
                }
            }
            return r;
        }).whenComplete((r, t) -> sched.main(() -> {
            if (t != null) {
                out.completeExceptionally(t);
            } else {
                out.complete(r);
            }
        }));
        return out;
    }

    private CompletableFuture<Op> op(Db.Work<Op> work, UUID... touched) {
        return tx(work, touched).exceptionally(t -> {
            log.warning("[storage] operation failed: " + t);
            return Op.of(Status.STORAGE_UNAVAILABLE);
        });
    }

    // ------------------------------------------------------------------------------------------------ connection lifecycle

    /** Called once the account is VERIFIED (authenticated + canonical UUID). Loads state, restores party membership, tells friends. */
    public CompletableFuture<Void> onVerified(Player p) {
        UUID id = p.getUniqueId();
        String name = p.getName();
        remember(id, name);
        tracked.add(id);
        states.put(id, AccountState.empty(id, settings.get().defaults, clock.getAsLong()));
        CompletableFuture<Void> done = new CompletableFuture<>();
        Runnable after = () -> {
            parties.onReconnect(id);
            announceJoin(id);
            changed.accept(id);
            done.complete(null);
        };
        if (!storage.available()) {
            sched.main(after);
            return done;
        }
        tx(c -> {
            Store.upsertPlayer(c, id, name, clock.getAsLong());
            return null;
        }, id).whenComplete((r, t) -> {
            if (t != null) {
                log.warning("[storage] could not load " + "an account: " + t);
            }
            after.run();
        });
        return done;
    }

    public void onQuit(UUID id) {
        tracked.remove(id);
        states.remove(id);
        parties.onQuit(id);
        changed.accept(id);
    }

    private void announceJoin(UUID joiner) {
        AccountState mine = states.get(joiner);
        if (mine == null) {
            return;
        }
        Player jp = players.apply(joiner);
        if (jp == null) {
            return;
        }
        if (!mine.incoming().isEmpty() && mine.privacy().notifyRequests()) {
            int n = mine.incoming().size();
            notifier.send(joiner, Notifier.Kind.FRIEND_REQUEST, "pending-summary", new Notice("&7You have &f" + n + " &7pending friend request" + (n == 1 ? "" : "s") + ".")
                    .button("View", "/friend requests", "Open your requests"));
        }
        if (vanish.isVanished(jp) || mine.privacy().onlineStatus() == cc.social.api.Audience.NOBODY) {
            return; // nobody is told about a hidden player
        }
        for (Entries.Friend f : mine.friends()) {
            Player fp = players.apply(f.id());
            if (fp != null && presence.visibleOnline(fp, joiner)) {
                notifier.send(f.id(), Notifier.Kind.FRIEND_JOIN, "join:" + joiner, new Notice("&f" + jp.getName() + " &7is now online."));
                changed.accept(f.id());
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ name lookup

    public CompletableFuture<Optional<Entries.Known>> resolve(String name) {
        if (!storage.available()) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return tx(c -> Store.byName(c, name)).exceptionally(t -> Optional.<Entries.Known>empty()).thenApply(o -> {
            o.ifPresent(k -> remember(k.id(), k.name()));
            return o;
        });
    }

    public CompletableFuture<List<Entries.Known>> search(String prefix) {
        if (!storage.available()) {
            return CompletableFuture.completedFuture(List.of());
        }
        return tx(c -> Store.search(c, prefix, 28)).exceptionally(t -> List.<Entries.Known>of());
    }

    // ------------------------------------------------------------------------------------------------ friends

    private static String key(UUID a, UUID b) {
        return a + ">" + b;
    }

    public CompletableFuture<Op> requestFriend(UUID actor, UUID target) {
        Settings s = settings.get();
        if (!limiter.tryAcquire("fr:" + actor, s.requestsPerMinute, 60_000L)) {
            return CompletableFuture.completedFuture(Op.of(Status.RATE_LIMITED));
        }
        Long cool = cooldowns.get(key(actor, target));
        if (cool != null && clock.getAsLong() - cool < s.reRequestCooldownMillis) {
            return CompletableFuture.completedFuture(Op.of(Status.RATE_LIMITED, target, nameOf(target)));
        }
        return op(c -> Store.sendRequest(c, actor, target, clock.getAsLong(), limits(), s.defaults), actor, target).thenApply(o -> {
            String me = nameOf(actor);
            switch (o.status()) {
                case SENT -> {
                    fire(new FriendRequestCreatedEvent(actor, target, o.extra()));
                    notifier.send(target, Notifier.Kind.FRIEND_REQUEST, "request:" + actor,
                            new Notice("&f" + me + " &7sent you a friend request.").button("Accept", "/friend accept " + me, "Become friends with " + me)
                                    .button("Decline", "/friend deny " + me, "Decline the request"));
                }
                case ACCEPTED_MUTUAL -> {
                    fire(new FriendshipCreatedEvent(actor, target));
                    cooldowns.remove(key(actor, target));
                    cooldowns.remove(key(target, actor));
                    notifier.send(target, Notifier.Kind.FRIEND_ACCEPTED, "accepted:" + actor, new Notice("&f" + me + " &7accepted your friend request. You are now friends!"));
                }
                default -> { }
            }
            changed.accept(actor);
            changed.accept(target);
            return o;
        });
    }

    public CompletableFuture<Op> acceptFriend(UUID actor, UUID sender) {
        return op(c -> Store.accept(c, actor, sender, clock.getAsLong(), limits()), actor, sender).thenApply(o -> {
            if (o.status() == Status.ACCEPTED) {
                fire(new FriendshipCreatedEvent(actor, sender));
                cooldowns.remove(key(actor, sender));
                cooldowns.remove(key(sender, actor));
                notifier.send(sender, Notifier.Kind.FRIEND_ACCEPTED, "accepted:" + actor, new Notice("&f" + nameOf(actor) + " &7accepted your friend request. You are now friends!"));
            }
            changed.accept(actor);
            changed.accept(sender);
            return o;
        });
    }

    public CompletableFuture<Op> denyFriend(UUID actor, UUID sender) {
        return op(c -> Store.deny(c, actor, sender), actor, sender).thenApply(o -> {
            if (o.status() == Status.DECLINED) {
                cooldowns.put(key(sender, actor), clock.getAsLong());
            }
            changed.accept(actor);
            changed.accept(sender);
            return o;
        });
    }

    public CompletableFuture<Op> cancelFriend(UUID actor, UUID target) {
        return op(c -> Store.cancel(c, actor, target), actor, target).thenApply(o -> {
            if (o.status() == Status.CANCELLED) {
                cooldowns.put(key(actor, target), clock.getAsLong());
            }
            changed.accept(actor);
            changed.accept(target);
            return o;
        });
    }

    public CompletableFuture<Op> removeFriend(UUID actor, UUID friend) {
        return op(c -> Store.removeFriend(c, actor, friend), actor, friend).thenApply(o -> {
            if (o.status() == Status.REMOVED) {
                fire(new FriendshipRemovedEvent(actor, friend, FriendshipRemovedEvent.Reason.REMOVED));
            }
            changed.accept(actor);
            changed.accept(friend);
            return o;
        });
    }

    public CompletableFuture<Op> setFavorite(UUID actor, UUID friend, boolean favorite) {
        return op(c -> Store.setFavorite(c, actor, friend, favorite, limits(), clock.getAsLong()), actor).thenApply(o -> {
            changed.accept(actor);
            return o;
        });
    }

    // ------------------------------------------------------------------------------------------------ blocking & privacy

    public CompletableFuture<Op> block(UUID actor, UUID target) {
        return op(c -> Store.block(c, actor, target, clock.getAsLong(), limits()), actor, target).thenApply(o -> {
            if (o.status() == Status.BLOCKED && o.extra() == 1) {
                fire(new FriendshipRemovedEvent(actor, target, FriendshipRemovedEvent.Reason.BLOCKED));
            }
            changed.accept(actor);
            changed.accept(target); // the blocked player's menus refresh, but they are never told why
            return o;
        });
    }

    public CompletableFuture<Op> unblock(UUID actor, UUID target) {
        return op(c -> Store.unblock(c, actor, target), actor, target).thenApply(o -> {
            changed.accept(actor);
            changed.accept(target);
            return o;
        });
    }

    public CompletableFuture<Op> setPrivacy(UUID actor, PrivacySetting setting, String value) {
        return op(c -> {
            Privacy cur = Store.privacy(c, actor, settings.get().defaults);
            Privacy next = cur.with(setting, value);
            if (next == null) {
                return Op.of(Status.INVALID);
            }
            if (!next.equals(cur)) {
                Store.savePrivacy(c, actor, next, clock.getAsLong());
            }
            return Op.of(Status.SETTING_CHANGED);
        }, actor).thenApply(o -> {
            if (o.status() == Status.SETTING_CHANGED) {
                fire(new SocialPrivacyChangedEvent(actor, setting, value));
            }
            changed.accept(actor);
            return o;
        });
    }

    /** Authoritative: works for offline accounts. */
    public CompletableFuture<Boolean> areFriendsAsync(UUID a, UUID b) {
        return tx(c -> Store.areFriends(c, a, b)).exceptionally(t -> false);
    }

    public CompletableFuture<Eligibility> eligibilityAsync(UUID inviter, UUID invitee, InviteKind kind) {
        return tx(c -> Store.eligibility(c, inviter, invitee, kind, settings.get().defaults)).exceptionally(t -> Eligibility.NOT_READY);
    }

    /** Immediate answer from the invitee's cached state; NOT_READY when it is not loaded. */
    public Eligibility eligibilityCached(UUID inviter, UUID invitee, InviteKind kind) {
        if (inviter.equals(invitee)) {
            return Eligibility.SELF;
        }
        AccountState ts = states.get(invitee);
        if (ts == null) {
            return Eligibility.NOT_READY;
        }
        return PrivacyRules.canInvite(false, true, ts.blockedEitherWay(inviter), ts.isFriend(inviter), ts.privacy(), kind);
    }

    /** May {@code viewer} see {@code subject}'s public statistics? Works for offline subjects (reads the database). */
    public CompletableFuture<Boolean> statsVisibleAsync(UUID viewer, UUID subject) {
        if (viewer.equals(subject)) {
            return CompletableFuture.completedFuture(true);
        }
        AccountState s = states.get(subject);
        if (s != null) {
            return CompletableFuture.completedFuture(presence.statsVisible(viewer, subject, s));
        }
        if (!storage.available()) {
            return CompletableFuture.completedFuture(false);
        }
        return tx(c -> {
            if (!Store.known(c, subject)) {
                return false;
            }
            return PrivacyRules.statsVisibleTo(false, Store.blockedEitherWay(c, viewer, subject), Store.areFriends(c, viewer, subject),
                    Store.privacy(c, subject, settings.get().defaults));
        }).exceptionally(t -> false);
    }

    // ------------------------------------------------------------------------------------------------ maintenance

    public CompletableFuture<Integer> purgeExpired() {
        return tx(c -> Store.purgeExpired(c, clock.getAsLong())).exceptionally(t -> 0);
    }

    public CompletableFuture<Map<String, Long>> counts() {
        return tx(Store::counts).exceptionally(t -> Map.<String, Long>of());
    }

    /** Re-reads every online account's state (after a restore or an admin repair). */
    public void reloadAll() {
        for (UUID id : new ArrayList<>(tracked)) {
            tx(c -> null, id);
        }
    }

    // ------------------------------------------------------------------------------------------------ Parties.Env

    @Override
    public boolean online(UUID account) {
        Player p = players.apply(account);
        return p != null && identity.isVerified(p);
    }

    @Override
    public boolean visibleTo(UUID viewer, UUID target) {
        return presence.visibleOnline(players.apply(viewer), target);
    }

    @Override
    public Eligibility eligibility(UUID inviter, UUID invitee) {
        return eligibilityCached(inviter, invitee, InviteKind.PARTY_INVITE);
    }

    @Override
    public Answer blockedEitherWay(UUID a, UUID b) {
        AccountState sa = states.get(a);
        if (sa != null) {
            return Answer.of(sa.blockedEitherWay(b));
        }
        AccountState sb = states.get(b);
        return sb != null ? Answer.of(sb.blockedEitherWay(a)) : Answer.UNKNOWN;
    }

    @Override
    public boolean hasBlocked(UUID blocker, UUID target) {
        AccountState s = states.get(blocker);
        return s != null && s.hasBlocked(target);
    }

    // ------------------------------------------------------------------------------------------------ Parties.Listener

    private void tell(UUID to, String key, String text) {
        notifier.send(to, Notifier.Kind.PARTY_EVENT, key, new Notice(text));
        changed.accept(to);
    }

    private void tellOthers(PartyView v, UUID except, String key, String text) {
        for (UUID m : v.members()) {
            if (!m.equals(except)) {
                tell(m, key, text);
            }
        }
    }

    @Override
    public void created(PartyView v) {
        fire(new PartyCreatedEvent(v.id(), v.leader()));
        changed.accept(v.leader());
    }

    @Override
    public void inviteSent(UUID inviter, UUID invitee, PartyView v, long expiresAt) {
        String me = nameOf(inviter);
        long secs = Math.max(1, (expiresAt - clock.getAsLong()) / 1000);
        notifier.send(invitee, Notifier.Kind.PARTY_INVITE, "invite:" + v.id(),
                new Notice("&f" + me + " &7invited you to a party. It expires in " + secs + "s.").button("Accept", "/party accept " + me, "Join " + me + "'s party")
                        .button("Decline", "/party deny " + me, "Decline the invitation"));
        changed.accept(invitee);
        changed.accept(inviter);
    }

    @Override
    public void inviteDeclined(UUID inviter, UUID invitee) {
        tell(inviter, "declined:" + invitee, "&f" + nameOf(invitee) + " &7declined your party invitation.");
        changed.accept(invitee);
    }

    @Override
    public void inviteExpired(UUID inviter, UUID invitee) {
        tell(inviter, "expired:" + invitee, "&7Your party invitation to &f" + nameOf(invitee) + " &7expired.");
        changed.accept(invitee);
    }

    @Override
    public void joined(PartyView v, UUID member) {
        fire(new PartyMemberJoinEvent(v.id(), member));
        tellOthers(v, member, "join:" + member, "&f" + nameOf(member) + " &7joined the party.");
        tell(member, "joined:" + v.id(), "&7You joined &f" + nameOf(v.leader()) + "&7's party.");
        for (UUID m : v.members()) {
            changed.accept(m);
        }
    }

    @Override
    public void left(PartyView v, UUID member, PartyMemberLeaveEvent.Reason reason) {
        fire(new PartyMemberLeaveEvent(v.id(), member, reason));
        String n = nameOf(member);
        // The same wording for a voluntary leave and for leaving a party with someone you blocked: nobody can tell the difference.
        String others = switch (reason) {
            case LEFT -> "&f" + n + " &7left the party.";
            case KICKED -> "&f" + n + " &7was removed from the party.";
            case DISCONNECT_TIMEOUT -> "&f" + n + " &7did not come back in time and left the party.";
        };
        tellOthers(v, member, "left:" + member, others);
        tell(member, "youleft:" + v.id(), reason == PartyMemberLeaveEvent.Reason.KICKED ? "&7You were removed from the party." : reason == PartyMemberLeaveEvent.Reason.LEFT ? "&7You left the party." : "&7You are no longer in the party.");
    }

    @Override
    public void leaderChanged(PartyView v, UUID oldLeader, UUID newLeader, PartyLeaderChangedEvent.Reason reason) {
        fire(new PartyLeaderChangedEvent(v.id(), oldLeader, newLeader, reason));
        for (UUID m : v.members()) {
            tell(m, "leader:" + newLeader, "&f" + nameOf(newLeader) + " &7is now the party leader.");
        }
    }

    @Override
    public void disbanded(UUID partyId, List<UUID> formerMembers, PartyDisbandEvent.Reason reason) {
        fire(new PartyDisbandEvent(partyId, formerMembers, reason));
        String text = switch (reason) {
            case SHUTDOWN -> "&7The party closed because the server is restarting. Parties are not kept across restarts.";
            case NO_ELIGIBLE_LEADER -> "&7The party was disbanded because nobody could lead it.";
            default -> "&7The party was disbanded.";
        };
        for (UUID m : formerMembers) {
            tell(m, "disband:" + partyId, text);
        }
    }

    @Override
    public void disconnected(PartyView v, UUID member, long graceMillis) {
        tellOthers(v, member, "dc:" + member, "&f" + nameOf(member) + " &7disconnected. They have " + (graceMillis / 1000) + "s to come back.");
    }

    @Override
    public void reconnected(PartyView v, UUID member) {
        tellOthers(v, member, "rc:" + member, "&f" + nameOf(member) + " &7is back.");
        for (UUID m : v.members()) {
            changed.accept(m);
        }
    }

    // ------------------------------------------------------------------------------------------------ party chat

    public ChatOutcome partyChat(Player sender, String raw) {
        Settings s = settings.get();
        UUID id = identity.verified(sender).orElse(null);
        if (id == null) {
            return new ChatOutcome(ChatResult.NOT_VERIFIED, "");
        }
        Optional<PartyView> view = parties.viewOf(id);
        if (view.isEmpty()) {
            return new ChatOutcome(ChatResult.NOT_IN_PARTY, "");
        }
        ChatGuard.Readiness ready = chatGuard.readiness();
        if (!ready.ready()) {
            return new ChatOutcome(ChatResult.DISABLED, ready.reason());
        }
        ChatStatus st = chatGuard.status(sender);
        if (st == ChatStatus.MUTED) {
            return new ChatOutcome(ChatResult.MUTED, "");
        }
        if (st != ChatStatus.ALLOWED) {
            return new ChatOutcome(ChatResult.DISABLED, "chat moderation could not be verified for you");
        }
        String msg = raw.replaceAll("[\\p{Cntrl}§]", "").trim();
        if (msg.isEmpty()) {
            return new ChatOutcome(ChatResult.EMPTY, "");
        }
        if (msg.length() > s.chatMaxLength) {
            msg = msg.substring(0, s.chatMaxLength);
        }
        if (!limiter.tryAcquire("pc:" + id, 1, Math.max(1, s.chatMinIntervalMillis))) {
            return new ChatOutcome(ChatResult.RATE_LIMITED, "");
        }
        String line = ChatColor.translateAlternateColorCodes('&', "&d[Party] &f") + sender.getName() + ChatColor.translateAlternateColorCodes('&', "&7: &f") + msg;
        AccountState mine = states.get(id);
        for (UUID m : view.get().members()) {
            Player rp = players.apply(m);
            if (rp == null || !identity.isVerified(rp) || parties.isDisconnected(m)) {
                continue;
            }
            if (!m.equals(id) && (blockedEitherWay(id, m) != Answer.NO || (mine != null && mine.blockedEitherWay(m)))) {
                continue; // blocked pairs never receive each other's messages
            }
            rp.sendMessage(line);
        }
        if (s.chatLogToConsole) {
            log.info("[party-chat] " + sender.getName() + ": " + msg);
        }
        return new ChatOutcome(ChatResult.SENT, "");
    }

    /** Names of players the viewer may see online (for tab completion). */
    public List<String> visibleOnlineNames(Player viewer) {
        List<String> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.equals(viewer) && presence.visibleOnline(viewer, p.getUniqueId())) {
                out.add(p.getName());
            }
        }
        return out;
    }
}
