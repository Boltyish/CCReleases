package cc.social.core;

import cc.social.api.Answer;
import cc.social.api.ChatRestrictionProvider;
import cc.social.api.Eligibility;
import cc.social.api.FriendList;
import cc.social.api.InviteKind;
import cc.social.api.PartyView;
import cc.social.api.ProfileProvider;
import cc.social.api.Registration;
import cc.social.api.SocialApi;
import cc.social.model.AccountState;
import cc.social.model.Entries;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * The {@link SocialApi} implementation. Only privacy-safe answers leave this class: friend lists only for their owner, blocks only
 * as "either way", invitations only as coarse eligibility, presence only through {@link Presence}.
 */
public final class ApiImpl implements SocialApi {
    private final SocialService svc;
    private final ProfileRegistry profiles;

    public ApiImpl(SocialService svc, ProfileRegistry profiles) {
        this.svc = svc;
        this.profiles = profiles;
    }

    @Override
    public int apiVersion() {
        return API_VERSION;
    }

    @Override
    public State state() {
        return switch (svc.state()) {
            case STARTING -> State.STARTING;
            case READY -> State.READY;
            case DEGRADED -> State.DEGRADED;
            case STOPPED -> State.STOPPED;
        };
    }

    @Override
    public CompletableFuture<Boolean> areFriends(UUID a, UUID b) {
        if (a == null || b == null || a.equals(b) || !svc.storage().available() || svc.state() == SocialService.State.STOPPED) {
            return CompletableFuture.completedFuture(false);
        }
        return svc.areFriendsAsync(a, b);
    }

    @Override
    public Answer areFriendsCached(UUID a, UUID b) {
        if (a == null || b == null || svc.state() == SocialService.State.STOPPED) {
            return Answer.UNKNOWN;
        }
        if (a.equals(b)) {
            return Answer.NO;
        }
        Optional<AccountState> sa = svc.stateOf(a);
        if (sa.isPresent()) {
            return Answer.of(sa.get().isFriend(b));
        }
        return svc.stateOf(b).map(s -> Answer.of(s.isFriend(a))).orElse(Answer.UNKNOWN);
    }

    @Override
    public FriendList friendsOf(UUID requester, UUID subject) {
        if (requester == null || subject == null || !requester.equals(subject)) {
            return FriendList.of(FriendList.Status.NOT_AUTHORIZED);
        }
        return svc.stateOf(subject).map(s -> new FriendList(FriendList.Status.OK, s.friends().stream().map(Entries.Friend::id).toList()))
                .orElse(FriendList.of(FriendList.Status.NOT_READY));
    }

    @Override
    public List<UUID> onlineFriends(UUID requester) {
        Optional<AccountState> st = svc.stateOf(requester);
        if (st.isEmpty()) {
            return List.of();
        }
        Player viewer = org.bukkit.Bukkit.getPlayer(requester);
        List<UUID> out = new ArrayList<>();
        for (Entries.Friend f : st.get().friends()) {
            if (svc.presence().visibleOnline(viewer, f.id())) {
                out.add(f.id());
            }
        }
        return out;
    }

    @Override
    public Answer isBlockedEitherWay(UUID a, UUID b) {
        if (a == null || b == null || svc.state() == SocialService.State.STOPPED) {
            return Answer.UNKNOWN;
        }
        return svc.blockedEitherWay(a, b);
    }

    @Override
    public Optional<PartyView> partyOf(UUID member) {
        return member == null ? Optional.empty() : svc.parties().viewOf(member);
    }

    @Override
    public boolean isInParty(UUID account) {
        return account != null && svc.parties().inParty(account);
    }

    @Override
    public boolean isPartyLeader(UUID account) {
        return account != null && svc.parties().isLeader(account);
    }

    @Override
    public boolean inSameParty(UUID a, UUID b) {
        return a != null && b != null && svc.parties().sameParty(a, b);
    }

    @Override
    public Eligibility canInvite(UUID inviter, UUID invitee, InviteKind kind) {
        if (inviter == null || invitee == null || kind == null || svc.state() == SocialService.State.STOPPED) {
            return Eligibility.NOT_READY;
        }
        return svc.eligibilityCached(inviter, invitee, kind);
    }

    @Override
    public CompletableFuture<Eligibility> canInviteAsync(UUID inviter, UUID invitee, InviteKind kind) {
        if (inviter == null || invitee == null || kind == null || !svc.storage().available() || svc.state() == SocialService.State.STOPPED) {
            return CompletableFuture.completedFuture(Eligibility.NOT_READY);
        }
        return svc.eligibilityAsync(inviter, invitee, kind);
    }

    @Override
    public Registration registerProfileProvider(Plugin owner, ProfileProvider provider) {
        return profiles.register(owner, provider);
    }

    @Override
    public Registration registerChatRestrictionProvider(Plugin owner, ChatRestrictionProvider provider) {
        return svc.chatGuard().register(owner, provider);
    }

    @Override
    public Optional<String> knownName(UUID account) {
        return account == null ? Optional.empty() : svc.knownName(account);
    }
}
