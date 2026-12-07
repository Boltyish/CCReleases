# CCSocial API - integration guide (API version 1)

Add `CCSocial-API-<version>.jar` as a **compile-only** dependency, declare `softdepend: [CCSocial]` (or `depend` if you cannot work without it) and never shade the API.

```java
Optional<SocialApi> api = Social.api();          // empty when CCSocial is absent or disabled
api.filter(SocialApi::isReady).ifPresent(...);   // READY = storage healthy
```

Treat the API as optional: if it is missing, or `state()` is not `READY`, fall back to your own behaviour (usually "no friends, no party").

## Rules

* Accounts are **UUIDs**, never names.
* Results are immutable. Unknown/offline accounts yield "no data" (`Answer.UNKNOWN`, empty list), never a guess.
* Immediate methods read memory only and are safe on the main thread. `CompletableFuture` methods complete on the **main thread**.
* Nothing exposes IPs, locations, vanish state, who blocked whom, another player's friend list or private settings.
* Bukkit cannot sandbox plugins; the API is read-only for social data on purpose. There is no call that creates friendships, blocks or changes privacy.
* **Friendship and party membership are not permissions.** A friend must never get island, container, region, duel or staff access just by being a friend. Your plugin keeps its own authority, e.g. `island.isMember(uuid)`.

## Calls

| Call | Use |
| --- | --- |
| `areFriends(a, b)` (async) / `areFriendsCached(a, b)` | Authoritative / instant check. |
| `friendsOf(requester, subject)` | Only `requester == subject`; others get `NOT_AUTHORIZED`. |
| `onlineFriends(requester)` | Friends the requester may *see* online (privacy, vanish, block applied). |
| `isBlockedEitherWay(a, b)` | Do not tell players which direction. |
| `partyOf(uuid)`, `isInParty`, `isPartyLeader`, `inSameParty` | Party membership snapshots (`PartyView`). |
| `canInvite(inviter, invitee, kind)` / `canInviteAsync` | `ALLOWED` / `UNAVAILABLE` / `SELF` / `NOT_READY` - deliberately coarse. |
| `registerProfileProvider(plugin, provider)` | Add a gamemode section to profiles. |
| `registerChatRestrictionProvider(plugin, provider)` | Moderation plugins: tell CCSocial who is muted. |
| `knownName(uuid)` | Last username CCSocial saw, memory only. |

## Events

All extend `SocialEvent` (synchronous, **not cancellable**, fired on the main thread after the change is persisted):
`FriendRequestCreatedEvent`, `FriendshipCreatedEvent`, `FriendshipRemovedEvent` (reason REMOVED/BLOCKED), `PartyCreatedEvent`, `PartyMemberJoinEvent`, `PartyMemberLeaveEvent` (LEFT/KICKED/DISCONNECT_TIMEOUT), `PartyLeaderChangedEvent` (PROMOTED/LEADER_LEFT/GRACE_EXPIRED), `PartyDisbandEvent` (DISBANDED_BY_LEADER/EMPTY/NO_ELIGIBLE_LEADER/SHUTDOWN), `SocialPrivacyChangedEvent`.
A failing listener cannot break CCSocial: exceptions are caught and logged.

## Example: CCOneBlock (invite friends, never grant access)

```java
// In your island invite command
SocialApi api = Social.api().filter(SocialApi::isReady).orElse(null);
if (api != null) {
    api.canInviteAsync(owner, target, InviteKind.PARTY_INVITE).thenAccept(e -> {
        if (e.allowed()) sendIslandInvite(owner, target);      // your own invite, your own consent screen
        else tell(owner, "You can't invite that player right now.");   // never explain why
    });
}
// Quick-pick list for your own GUI: only friends the owner may see online
List<UUID> picks = api.onlineFriends(owner);
// Party-aware: offer "visit party member's island" but check YOUR membership rules
boolean sameParty = api.inSameParty(visitor, owner);   // convenience only, NOT permission
if (island.isMember(visitor) || island.allowsVisitor(visitor)) { ... }  // authority stays with you
```

## Example: CCDuels (queue with your party)

```java
api.partyOf(player).ifPresent(party -> {
    if (!party.isLeader(player)) { tell(player, "Only the party leader can queue."); return; }
    queue.add(party.members());
});
@EventHandler void onDisband(PartyDisbandEvent e) { queue.removeParty(e.getPartyId()); }
@EventHandler void onLeave(PartyMemberLeaveEvent e) { queue.remove(e.getMember()); }
```

## Example: profile section

```java
api.registerProfileProvider(this, new ProfileProvider() {
    public String id() { return "oneblock"; }                 // [a-z0-9_-]{2,24}, unique
    public String displayName() { return "OneBlock"; }
    public Material icon() { return Material.GRASS_BLOCK; }  // 1.16.5 materials only
    public Optional<ProfileSection> section(UUID viewer, UUID subject) {
        Stats s = stats.get(subject);                         // must be fast and main-thread safe: read memory only
        if (s == null) return Optional.empty();               // nothing real to show -> omit the section
        return Optional.of(ProfileSection.of("Island", List.of("Level " + s.level(), s.blocks() + " blocks")));
    }
});
```
Providers are called on the main thread when a profile opens. Return `Optional.empty()` when there is no data (no placeholders). Text is sanitised (colour/control characters stripped, max 8 lines of 40 characters). CCSocial only calls the provider if the subject's statistics setting allows the viewer; you do not need to re-check privacy. A provider that throws three times is disabled until its plugin reloads. The registration ends automatically when your plugin disables.

## Example: CCSMPControl mute integration (required for party chat)

```java
// onEnable, after CCSocial is enabled (listen for ServiceRegisterEvent if load order is uncertain)
Social.api().ifPresent(api -> api.registerChatRestrictionProvider(this, new ChatRestrictionProvider() {
    public String id() { return "ccsmpcontrol"; }
    public ChatStatus chatStatus(UUID account) {
        return punishments.isMuted(account) ? ChatStatus.MUTED : ChatStatus.ALLOWED;   // UNKNOWN if you cannot tell
    }
}));
```
Answer `UNKNOWN` whenever you cannot be sure: CCSocial then refuses to relay that player's party chat.

## Compatibility promise

`API_VERSION` 1: only additive changes. Breaking changes bump `API_VERSION`; check `api.apiVersion()` at start-up if you depend on newer calls.
