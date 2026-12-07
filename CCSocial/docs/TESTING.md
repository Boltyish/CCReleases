# Testing and verification

This file separates **three levels of evidence**. Only the first two were done. Nothing below claims a real-server or real-client result.

| Level | What it is | Status |
| --- | --- | --- |
| **A. Automated** | JUnit 5 against real SQLite files and the real CCSocial classes, no server | **Done** - 160 tests, 0 failures, 0 skipped |
| **B. Mock server** | MockBukkit 1.16 (a simulated Bukkit, not Paper): real plugin class + plugin.yml + config.yml, fake login plugin | **Done** - included in the 160 |
| **C. Real Paper 1.16.5 + real clients (Java, Eaglercraft)** | Actual server and clients | **NOT DONE** - the build environment could not download Paper (download hosts blocked). This is why the build is labelled `1.0.0-rc.1`. |

Run them: `mvn -B -ntp verify` (about a minute).

## Results (last full run)

| Class | Tests | Level | Covers |
| --- | ---: | --- | --- |
| `storage.StoreTest` | 22 | A | request/accept/deny/cancel, only-recipient-accepts, duplicates, self, crossing requests, expiry & purge, limits (friends/outgoing), favorites, remove, blocking (friendship/favorites/requests removed), generic "unavailable" for the blocked side, privacy gating, coarse eligibility, case-insensitive names, LIKE-wildcard escaping, SQL-injection inertness, aggregate-only counts |
| `storage.SchemaStorageTest` | 10 | A | migrations idempotent, injected v2 migration runs once + keeps data + backs up first, failing migration rolls back fully, newer-version database refused, restart persistence, corrupt database restored from newest healthy backup, corrupt with no backup starts empty, backup rotation/interval, unopenable storage never throws, async writer serialisation and failure counting |
| `core.PartiesTest` | 25 | A | create/invite/accept/decline, capacity incl. pending invites, one party per player, expiry, leader-only actions, member invites when configured, kick/promote, leader transfer, last-member disband, disconnect grace (member and leader), reconnect without invite, handover when no one eligible, offline promotion refused, privacy/vanish/block all generic, block after invite, invite rate limit, shutdown, immutable views |
| `core.CoreTest` | 17 | A + B | shipped defaults (party chat off), notification rate limit, de-duplication, per-recipient opt-out, unverified recipients, typed-command fallback, config validation/fallbacks/warnings, specification defaults, immutable settings, privacy truth table, rate limiter bounds, profile sanitising/omission/failure isolation/unregistration, text helpers |
| `platform.PlatformTest` | 19 | B | login discovery by shape (fake plugin), missing/failing/null login backends fail closed with retry back-off, canonical-UUID rule and spoof refusal, no IP use, EssentialsX mute/vanish through a fake user API, unreadable Essentials never trusted, chat gate (no moderator / installed without provider / provider by wrong plugin / mute via Essentials or provider / unique ids / config off), CCTitles optional + version check, reports ownership checks |
| `it.ServiceIT` | 34 | B | friend flows via commands and the real executor, unauthenticated players refused, spoofed UUID, logout locks immediately, blocking never revealed, privacy nobody/friends-only, vanish & tab-completion leak checks, party flow, party chat reach, blocked pairs, muted via provider, fail-closed provider, disconnect/reconnect/grace, parties not persisted, persistence across restart, API privacy (own list only, immutable), friendship is not a permission, admin gating (permission + pinned UUID + verified), admin output has no names/UUIDs, storage outage degrades |
| `it.GuiIT` | 19 | B | **every ClickType x many slots (menu and player inventory) cancelled and no item ever enters the inventory**, drags cancelled, leaked menu items scrubbed on close, other players cannot operate a menu, shift/number/drop do not run actions, navigation dashboard -> every screen -> back/close, empty states, favorites first + online/offline indicators, confirm/cancel before removal, accept (left) / decline (right), settings cycling, unblock, 40-friend pagination, live refresh, generic profile for blocked, provider sections + privacy + broken provider, titles <= 32, name/lore lengths, no custom model data |
| `it.PluginLoadTest` | 6 | B | plugin enables/disables cleanly, service registered then removed, six commands registered, default config has no warnings, permission defaults (use=true, admin=false, no wildcards, no op defaults) |
| `rules.DesignRulesTest` | 8 | A | no resource pack/model data, no network/process/exec, parameterised SQL, no secrets in default config, safe `plugin.yml`, storage never touches Bukkit, no post-1.16.5 materials, every GUI material exists and is an item |

## Known test-environment limits (be aware when reading the results)

* MockBukkit 1.5.2 cannot fire `PlayerJoinEvent` with this Paper API, so players are registered directly; the real **join event, login timing and the one-second verification poll are not exercised**.
* The chat-click components (`player.spigot().sendMessage`) are not rendered by the mock; the plain-text fallback line (which carries the typed command) is what the tests read.
* The login plugin is a **test double** with the shape CCSocial expects. The real `plsjstlogin` API is unverified.
* EssentialsX and CCTitles are also test doubles.
* No load/performance test beyond 50 queued writes and 40 friends. No multi-server (Velocity) test: CCSocial is per backend server and holds no cross-server state.
* Concurrency is covered by the single-writer design and a queue test, not by a stress test.

## Real-server checklist (needed before 1.0.0)

Perform on a copy/test server with the real plugin set, then record the results here.

1. Start with the real login plugin; `/social admin integrations` shows a *bound* login method (not "unresolved").
2. Log in with two accounts: `/friend add`, accept via the clickable button **and** via the typed command; menus show online indicators.
3. Restart: friends/blocks/privacy persist; parties are gone.
4. Party: invite, accept, `/pc`; with CCSMPControl installed `/pc` is refused until it registers a provider, then works, and a muted player is refused.
5. Vanish an account (EssentialsX): it disappears from tab completion, search, friends' online indicators and party invitations.
6. Block: blocked player gets only generic wording; friendship removed.
7. Eaglercraft client: menus open, items render, buttons/typed fallback work, titles are not cut off.
8. Java client with a resource-pack-free profile: same.
9. `/social admin status|diagnostics|storage|migrations` shows no names or UUIDs.
10. Kill the server during a write (or copy a corrupted `ccsocial.db`): it recovers from `plugins/CCSocial/backups/`.
11. Watch the console for warnings over a 30-minute session with 10+ players.
