# Architecture

## Modules

* `ccsocial-api` (`cc.social.api`) - interfaces, immutable records, enums and events other plugins compile against. No implementation, no state.
* `ccsocial-plugin` - the plugin. The API classes are copied into the plugin jar at build time (same pattern as CCTitles/CCChristmas), so there is exactly one copy at run time.

## Layers

```
commands / menus  ->  SocialService  ->  Store (SQL)  ->  SQLite
                         |  \-> Parties (memory)
                         |  \-> Notifier, Presence
platform adapters (login, EssentialsX, CCTitles, CCSMPControl, CCUpdates)  - reflective, optional
```

## Identity

An account is a **UUID**. A `Player` is *verified* only when (1) the login plugin reports them authenticated and (2) their UUID equals `UUID.nameUUIDFromBytes("OfflinePlayer:" + name)` (`identity.require-offline-uuid-match`, default true). Everything - commands, menus, notifications, API - goes through `Identity.verified(Player)`, which is evaluated live each time, so logging out locks the account immediately. The login method is discovered by shape (an own-package getter returning an object with `isAuthenticated/isLogged/isLoggedIn/isAuthorized/isLogin` taking a name or a Player); an exception, a missing plugin or an undiscoverable API all mean "not authenticated". IP addresses are never read.

`SocialPlugin` polls verification once a second (long-unverified players every five seconds), then `SocialService.onVerified` loads that account's state.

## Data model (SQLite, `plugins/CCSocial/ccsocial.db`, schema v1)

| Table | Purpose |
| --- | --- |
| `meta` | key/value: schema version, migration history |
| `player` | uuid, last-seen username, first/last seen. Only accounts that ever verified. The only source of name -> UUID lookups |
| `friendship` | one row per pair, `a < b` enforced by `CHECK` so a pair cannot be stored twice or in both directions |
| `friend_request` | `(from_uuid, to_uuid)` primary key, `created_at`, `expires_at`; no self requests |
| `favorite` | per-owner, private |
| `block` | `(blocker, blocked)` |
| `privacy` | one row per account with changed settings |

Parties, invitations, rate limiters, notification de-duplication and presence are memory only.

Guarantees: `UNIQUE`/`PRIMARY KEY`/`CHECK` constraints are the last line against duplicates; every public operation of `Store` runs validation and writes in one `BEGIN IMMEDIATE` transaction on **one writer thread** (`CCSocial-DB`), so accept/remove/block cannot interleave. WAL mode, `synchronous=FULL`. Migrations are versioned with `PRAGMA user_version`, each in its own transaction, idempotent, preceded by a backup, and a database from a **newer** plugin version is refused (social features pause) instead of downgraded. On start a database failing `quick_check` is moved aside (kept for inspection) and restored from the newest healthy backup, or recreated empty if none exists. If storage cannot open at all the plugin still enables in `DEGRADED` mode: parties work, friends/blocks/privacy answer "not ready". Daily backups (`VACUUM INTO`) are rotated (`storage.backups-keep`). `/social admin` shows only aggregate counts.

## Threading

* All Bukkit access, menus, parties and notifications run on the main thread.
* SQL runs on the single writer; results are marshalled back to the main thread before callbacks run (`SocialService.tx`).
* In-memory `AccountState` snapshots are immutable; they are replaced as a whole after every change that touches the account, so readers never see a half-updated list.
* API methods returning `CompletableFuture` complete on the main thread via the same bridge; immediate methods read memory only.

## Privacy and blocking

`PrivacyRules` is the only place that decides who may invite/see whom; both the database path (offline accounts) and the cache path (online accounts) call it. Results are intentionally coarse (`ALLOWED`, `UNAVAILABLE`, `SELF`, `NOT_READY`): an invitee who blocked you, has the setting off, is unknown or hidden all produce the same answer and the same wording. Blocking, in one transaction, removes the friendship, favorites and pending requests, and refreshes the blocked player's menus without telling them why.

Online status shown to a viewer requires: verified, not vanished (metadata `vanished`, EssentialsX, Bukkit `canSee`), no block, and the subject's online-status setting allows the viewer.

## Parties

In memory only, main thread only. Invitations expire in 60 s. A disconnecting member keeps their place for `party.disconnect-grace-seconds`; the leader keeps leadership during the grace period and the longest-standing eligible member inherits it afterwards (or the party disbands if nobody is eligible). Re-verifying within the grace period restores the member without a new invitation. A once-per-second sweep runs only while invitations or disconnected members exist. Restart dissolves all parties.

## Party chat moderation gate (`ChatGuard`)

Fail closed. Required sources come from `party.chat.required-moderation-sources`. EssentialsX is consulted through its user API; any other installed required source (CCSMPControl) must have registered a `ChatRestrictionProvider` owned by that same plugin. If a required source is installed but cannot answer, chat is **off** and the player is told so. A provider that throws or returns null makes that player's chat unavailable. Blocked pairs inside a party never receive each other's messages. Messages are never stored; `party.chat.log-to-console` is off by default.

## Menus

`Menu` is an `InventoryHolder` bound to one account. `MenuListener` cancels **every** click and drag while a menu is the top inventory (any click type, any inventory, creative, shift, number keys, double-click, drop, offhand swap, outside), only runs actions for plain left/right clicks by the owning account (150 ms debounce), scrubs any marked item from the player's inventory/cursor when a menu closes, and closes menus on quit, death and world change. Items are virtual and only vanilla 1.16.5 materials; no custom model data, no resource pack, titles <= 32 characters, lore wrapped at 30 characters. Menus re-render in place when `SocialService` reports a change for the account.

## Notifications

`Notifier` is the only way to message a player: recipient must be verified, per-recipient preference, per-minute cap (`notifications.max-per-minute`), de-duplication by event key (`notifications.dedupe-seconds`). Clickable notices include a bracketed typed command at the end of the same line.

## Optional integrations

All reflective, looked up live, never compile-time. CCTitles (read-only API v1: equipped title; public rank only if CCTitles ever adds `publicRankTag(UUID)`), EssentialsX (mute, vanish), CCSMPControl (`/report` is run as the reporting player; it also registers the chat provider), CCUpdates (registers `ccsocial-1.0.0` as "in development"), the login plugin. Their absence is a status line in `/social admin integrations`, never an error.
