package cc.social.core;

import cc.social.Settings;
import cc.social.api.Answer;
import cc.social.api.Eligibility;
import cc.social.api.PartyView;
import cc.social.api.event.PartyDisbandEvent;
import cc.social.api.event.PartyLeaderChangedEvent;
import cc.social.api.event.PartyMemberLeaveEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Session-based parties: held in memory only, on the main thread only. A party grants nothing outside this class (no access to
 * items, islands, locations or permissions) and never moves anyone. A restart dissolves every party (see {@link #shutdown()}).
 * One account is in at most one party. Invitations expire; a disconnected member keeps their place for the grace period and a
 * disconnected leader's leadership passes to the longest-standing eligible online member when the grace period ends.
 */
public final class Parties {
    public enum PStatus {
        OK, ALREADY_IN_PARTY, NOT_IN_PARTY, NOT_LEADER, TARGET_NOT_FOUND, TARGET_IN_PARTY, ALREADY_MEMBER, ALREADY_INVITED, PARTY_FULL,
        UNAVAILABLE, NO_INVITE, SELF, NOT_MEMBER, RATE_LIMITED, NOT_READY
    }

    public record Result(PStatus status, PartyView view) {
        public boolean ok() {
            return status == PStatus.OK;
        }
    }

    public record InviteView(UUID partyId, UUID inviter, UUID invitee, long expiresAt) {
    }

    /** What the party logic needs to know about the outside world. */
    public interface Env {
        /** Online with a verified identity. */
        boolean online(UUID account);

        /** May {@code viewer} see {@code target} as online (vanish, privacy and blocks applied)? */
        boolean visibleTo(UUID viewer, UUID target);

        Eligibility eligibility(UUID inviter, UUID invitee);

        Answer blockedEitherWay(UUID a, UUID b);

        boolean hasBlocked(UUID blocker, UUID target);
    }

    /** Side effects of party changes: Bukkit events, notices, menu refreshes. Always called on the main thread, after the change. */
    public interface Listener {
        default void created(PartyView v) { }

        default void inviteSent(UUID inviter, UUID invitee, PartyView v, long expiresAt) { }

        default void inviteDeclined(UUID inviter, UUID invitee) { }

        default void inviteExpired(UUID inviter, UUID invitee) { }

        default void joined(PartyView v, UUID member) { }

        default void left(PartyView v, UUID member, PartyMemberLeaveEvent.Reason reason) { }

        default void leaderChanged(PartyView v, UUID oldLeader, UUID newLeader, PartyLeaderChangedEvent.Reason reason) { }

        default void disbanded(UUID partyId, List<UUID> formerMembers, PartyDisbandEvent.Reason reason) { }

        default void disconnected(PartyView v, UUID member, long graceMillis) { }

        default void reconnected(PartyView v, UUID member) { }
    }

    private static final class Party {
        final UUID id = UUID.randomUUID();
        UUID leader;
        final List<UUID> members = new ArrayList<>();
        final long created;
        final Map<UUID, InviteView> invites = new LinkedHashMap<>();

        Party(UUID leader, long created) {
            this.leader = leader;
            this.created = created;
            members.add(leader);
        }
    }

    private final Supplier<Settings> settings;
    private final LongSupplier clock;
    private final Env env;
    private final Sched sched;
    private final RateLimiter limiter;
    private final Listener listener;
    private final Map<UUID, Party> byMember = new LinkedHashMap<>();
    private final Map<UUID, Party> byId = new LinkedHashMap<>();
    private final Map<UUID, Long> disconnected = new LinkedHashMap<>();
    private Sched.Task task;

    public Parties(Supplier<Settings> settings, LongSupplier clock, Env env, Sched sched, Listener listener) {
        this.settings = settings;
        this.clock = clock;
        this.env = env;
        this.sched = sched;
        this.listener = listener;
        this.limiter = new RateLimiter(clock, 2048);
    }

    // ------------------------------------------------------------------------------------------------ queries

    private PartyView view(Party p) {
        return new PartyView(p.id, p.leader, List.copyOf(p.members), settings.get().partyMax, p.created);
    }

    public Optional<PartyView> viewOf(UUID member) {
        Party p = byMember.get(member);
        return p == null ? Optional.empty() : Optional.of(view(p));
    }

    public boolean inParty(UUID a) {
        return byMember.containsKey(a);
    }

    public boolean isLeader(UUID a) {
        Party p = byMember.get(a);
        return p != null && p.leader.equals(a);
    }

    public boolean sameParty(UUID a, UUID b) {
        Party p = byMember.get(a);
        return p != null && p == byMember.get(b);
    }

    public boolean isDisconnected(UUID member) {
        return disconnected.containsKey(member);
    }

    /** Milliseconds of reconnection grace left for a disconnected member, or 0. */
    public long graceLeft(UUID member) {
        Long since = disconnected.get(member);
        return since == null ? 0 : Math.max(0, settings.get().graceMillis - (clock.getAsLong() - since));
    }

    public List<InviteView> invitesFor(UUID invitee) {
        purgeExpired();
        List<InviteView> out = new ArrayList<>();
        for (Party p : byId.values()) {
            InviteView v = p.invites.get(invitee);
            if (v != null) {
                out.add(v);
            }
        }
        out.sort(Comparator.comparingLong(InviteView::expiresAt));
        return out;
    }

    public List<InviteView> invitesOf(UUID member) {
        Party p = byMember.get(member);
        return p == null ? List.of() : new ArrayList<>(p.invites.values());
    }

    /** Members of {@code viewer}'s party that {@code viewer} has blocked (shown to the blocker only, so they can leave quietly). */
    public List<UUID> conflictsOf(UUID viewer) {
        Party p = byMember.get(viewer);
        if (p == null) {
            return List.of();
        }
        List<UUID> out = new ArrayList<>();
        for (UUID m : p.members) {
            if (!m.equals(viewer) && env.hasBlocked(viewer, m)) {
                out.add(m);
            }
        }
        return out;
    }

    public int partyCount() {
        return byId.size();
    }

    public int memberCount() {
        return byMember.size();
    }

    // ------------------------------------------------------------------------------------------------ commands

    public Result create(UUID leader) {
        if (byMember.containsKey(leader)) {
            return new Result(PStatus.ALREADY_IN_PARTY, viewOf(leader).orElse(null));
        }
        return new Result(PStatus.OK, view(createParty(leader)));
    }

    private Party createParty(UUID leader) {
        Party p = new Party(leader, clock.getAsLong());
        byMember.put(leader, p);
        byId.put(p.id, p);
        listener.created(view(p));
        return p;
    }

    public Result invite(UUID inviter, UUID invitee) {
        if (inviter.equals(invitee)) {
            return new Result(PStatus.SELF, null);
        }
        purgeExpired();
        Party p = byMember.get(inviter);
        Settings s = settings.get();
        if (p != null && !p.leader.equals(inviter) && !s.membersCanInvite) {
            return new Result(PStatus.NOT_LEADER, view(p));
        }
        if (!limiter.tryAcquire("inv:" + inviter, s.invitesPerMinute, 60_000L)) {
            return new Result(PStatus.RATE_LIMITED, p == null ? null : view(p));
        }
        if (!env.online(invitee) || !env.visibleTo(inviter, invitee)) {
            return new Result(PStatus.TARGET_NOT_FOUND, p == null ? null : view(p));
        }
        Eligibility e = env.eligibility(inviter, invitee);
        if (e.result() == Eligibility.Result.NOT_READY) {
            return new Result(PStatus.NOT_READY, p == null ? null : view(p));
        }
        if (!e.allowed()) {
            return new Result(PStatus.UNAVAILABLE, p == null ? null : view(p));
        }
        if (p != null && p.members.contains(invitee)) {
            return new Result(PStatus.ALREADY_MEMBER, view(p));
        }
        if (byMember.containsKey(invitee)) {
            return new Result(PStatus.TARGET_IN_PARTY, p == null ? null : view(p));
        }
        if (p != null) {
            if (p.invites.containsKey(invitee)) {
                return new Result(PStatus.ALREADY_INVITED, view(p));
            }
            if (p.members.size() + p.invites.size() >= s.partyMax) {
                return new Result(PStatus.PARTY_FULL, view(p));
            }
            if (conflict(p, invitee)) {
                return new Result(PStatus.UNAVAILABLE, view(p));
            }
        }
        if (p == null) {
            p = createParty(inviter);
        }
        InviteView inv = new InviteView(p.id, inviter, invitee, clock.getAsLong() + s.inviteExpiryMillis);
        p.invites.put(invitee, inv);
        ensureTask();
        listener.inviteSent(inviter, invitee, view(p), inv.expiresAt());
        return new Result(PStatus.OK, view(p));
    }

    /** {@code inviter} may be null when the invitee has exactly one invitation (or wants the soonest-to-expire one). */
    public Result accept(UUID invitee, UUID inviter) {
        if (byMember.containsKey(invitee)) {
            return new Result(PStatus.ALREADY_IN_PARTY, viewOf(invitee).orElse(null));
        }
        InviteView inv = pick(invitee, inviter);
        if (inv == null) {
            return new Result(PStatus.NO_INVITE, null);
        }
        Party p = byId.get(inv.partyId());
        if (p == null) {
            return new Result(PStatus.NO_INVITE, null);
        }
        p.invites.remove(invitee);
        if (!env.online(invitee)) {
            return new Result(PStatus.NOT_READY, view(p));
        }
        if (p.members.size() >= settings.get().partyMax) {
            return new Result(PStatus.PARTY_FULL, view(p));
        }
        if (conflict(p, invitee)) {
            return new Result(PStatus.UNAVAILABLE, view(p)); // generic: never says who blocked whom
        }
        clearInvitesFor(invitee);
        p.members.add(invitee);
        byMember.put(invitee, p);
        disconnected.remove(invitee);
        listener.joined(view(p), invitee);
        return new Result(PStatus.OK, view(p));
    }

    public Result decline(UUID invitee, UUID inviter) {
        InviteView inv = pick(invitee, inviter);
        if (inv == null) {
            return new Result(PStatus.NO_INVITE, null);
        }
        Party p = byId.get(inv.partyId());
        if (p != null) {
            p.invites.remove(invitee);
        }
        listener.inviteDeclined(inv.inviter(), invitee);
        return new Result(PStatus.OK, p == null ? null : view(p));
    }

    public Result leave(UUID member) {
        Party p = byMember.get(member);
        if (p == null) {
            return new Result(PStatus.NOT_IN_PARTY, null);
        }
        removeMember(p, member, PartyMemberLeaveEvent.Reason.LEFT, PartyLeaderChangedEvent.Reason.LEADER_LEFT);
        return new Result(PStatus.OK, null);
    }

    public Result kick(UUID leader, UUID target) {
        Party p = byMember.get(leader);
        if (p == null) {
            return new Result(PStatus.NOT_IN_PARTY, null);
        }
        if (!p.leader.equals(leader)) {
            return new Result(PStatus.NOT_LEADER, view(p));
        }
        if (leader.equals(target)) {
            return new Result(PStatus.SELF, view(p));
        }
        if (byMember.get(target) != p) {
            return new Result(PStatus.NOT_MEMBER, view(p));
        }
        removeMember(p, target, PartyMemberLeaveEvent.Reason.KICKED, PartyLeaderChangedEvent.Reason.LEADER_LEFT);
        return new Result(PStatus.OK, view(p));
    }

    public Result promote(UUID leader, UUID target) {
        Party p = byMember.get(leader);
        if (p == null) {
            return new Result(PStatus.NOT_IN_PARTY, null);
        }
        if (!p.leader.equals(leader)) {
            return new Result(PStatus.NOT_LEADER, view(p));
        }
        if (leader.equals(target)) {
            return new Result(PStatus.SELF, view(p));
        }
        if (byMember.get(target) != p) {
            return new Result(PStatus.NOT_MEMBER, view(p));
        }
        if (!eligibleLeader(target)) {
            return new Result(PStatus.TARGET_NOT_FOUND, view(p));
        }
        p.leader = target;
        listener.leaderChanged(view(p), leader, target, PartyLeaderChangedEvent.Reason.PROMOTED);
        return new Result(PStatus.OK, view(p));
    }

    public Result disband(UUID leader) {
        Party p = byMember.get(leader);
        if (p == null) {
            return new Result(PStatus.NOT_IN_PARTY, null);
        }
        if (!p.leader.equals(leader)) {
            return new Result(PStatus.NOT_LEADER, view(p));
        }
        disbandParty(p, PartyDisbandEvent.Reason.DISBANDED_BY_LEADER);
        return new Result(PStatus.OK, null);
    }

    // ------------------------------------------------------------------------------------------------ connection handling

    public void onQuit(UUID account) {
        clearInvitesFor(account);
        Party p = byMember.get(account);
        if (p == null) {
            return;
        }
        disconnected.put(account, clock.getAsLong());
        ensureTask();
        listener.disconnected(view(p), account, settings.get().graceMillis);
    }

    /** Call only after the account is verified again: a returning member keeps their place without any invitation. */
    public void onReconnect(UUID account) {
        if (disconnected.remove(account) != null) {
            Party p = byMember.get(account);
            if (p != null) {
                listener.reconnected(view(p), account);
            }
        }
    }

    /** One pass: expire invitations, then time out members whose grace ended. Called once a second while anything is pending. */
    public void sweep() {
        purgeExpired();
        long now = clock.getAsLong();
        long grace = settings.get().graceMillis;
        for (Map.Entry<UUID, Long> e : new ArrayList<>(disconnected.entrySet())) {
            if (now - e.getValue() < grace) {
                continue;
            }
            UUID m = e.getKey();
            Party p = byMember.get(m);
            disconnected.remove(m);
            if (p == null) {
                continue;
            }
            removeMember(p, m, PartyMemberLeaveEvent.Reason.DISCONNECT_TIMEOUT, PartyLeaderChangedEvent.Reason.GRACE_EXPIRED);
        }
        if (disconnected.isEmpty() && byId.values().stream().allMatch(p -> p.invites.isEmpty())) {
            cancelTask();
        }
    }

    /** Dissolves every party (plugin disable / restart). Nothing is persisted. */
    public void shutdown() {
        for (Party p : new ArrayList<>(byId.values())) {
            disbandParty(p, PartyDisbandEvent.Reason.SHUTDOWN);
        }
        cancelTask();
    }

    // ------------------------------------------------------------------------------------------------ internals

    private InviteView pick(UUID invitee, UUID inviter) {
        purgeExpired();
        InviteView best = null;
        for (InviteView v : invitesFor(invitee)) {
            if (inviter != null && !v.inviter().equals(inviter)) {
                continue;
            }
            if (best == null || v.expiresAt() > best.expiresAt()) {
                best = v; // the most recent matching invitation
            }
        }
        return best;
    }

    private boolean conflict(Party p, UUID invitee) {
        for (UUID m : p.members) {
            if (env.blockedEitherWay(invitee, m) != Answer.NO) {
                return true; // unknown counts as a conflict: fail closed
            }
        }
        return false;
    }

    private boolean eligibleLeader(UUID m) {
        return env.online(m) && !disconnected.containsKey(m);
    }

    private void removeMember(Party p, UUID m, PartyMemberLeaveEvent.Reason reason, PartyLeaderChangedEvent.Reason leaderReason) {
        if (p.leader.equals(m)) {
            UUID next = null;
            for (UUID c : p.members) {
                if (!c.equals(m) && eligibleLeader(c)) {
                    next = c;
                    break;
                }
            }
            if (next == null) {
                boolean alone = p.members.size() == 1;
                detach(p, m);
                listener.left(view(p), m, reason);
                disbandParty(p, alone ? PartyDisbandEvent.Reason.EMPTY : PartyDisbandEvent.Reason.NO_ELIGIBLE_LEADER);
                return;
            }
            UUID old = p.leader;
            p.leader = next;
            listener.leaderChanged(view(p), old, next, leaderReason);
        }
        detach(p, m);
        listener.left(view(p), m, reason);
        if (p.members.isEmpty()) {
            disbandParty(p, PartyDisbandEvent.Reason.EMPTY);
        }
    }

    private void detach(Party p, UUID m) {
        p.members.remove(m);
        byMember.remove(m);
        disconnected.remove(m);
        p.invites.values().removeIf(i -> i.inviter().equals(m));
    }

    private void disbandParty(Party p, PartyDisbandEvent.Reason reason) {
        List<UUID> former = new ArrayList<>(p.members);
        for (UUID m : former) {
            byMember.remove(m);
            disconnected.remove(m);
        }
        p.members.clear();
        p.invites.clear();
        byId.remove(p.id);
        listener.disbanded(p.id, former, reason);
    }

    private void clearInvitesFor(UUID invitee) {
        for (Party p : byId.values()) {
            p.invites.remove(invitee);
        }
    }

    private void purgeExpired() {
        long now = clock.getAsLong();
        List<InviteView> expired = new ArrayList<>();
        for (Party p : byId.values()) {
            p.invites.values().removeIf(i -> {
                if (i.expiresAt() <= now) {
                    expired.add(i);
                    return true;
                }
                return false;
            });
        }
        for (InviteView i : expired) {
            listener.inviteExpired(i.inviter(), i.invitee());
        }
    }

    private void ensureTask() {
        if (task == null) {
            task = sched.repeat(this::sweep, 20L);
        }
    }

    private void cancelTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
