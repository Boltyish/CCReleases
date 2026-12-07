# CCSocial

Friends, parties, profiles and privacy for **Clark County SMP | New Horizons**.

* Paper **1.16.5** (build 794 target), Java 21 runtime (bytecode targets Java 17), behind Velocity.
* Java and Eaglercraft clients: chest menus only, vanilla items only, **no resource pack**, nothing newer than 1.16.5.
* Version in this tree: **1.0.0-rc.1** (release candidate, see [docs/TESTING.md](docs/TESTING.md) for exactly what was and was not verified).

## What it does

| Area | Summary |
| --- | --- |
| Friends | Persistent, mutual. Requests (accept / decline / cancel), 7-day expiry, favorites, remove, blocking. Limits: 100 friends, 20 outgoing / 50 incoming requests, 28 favorites, 200 blocked. |
| Parties | Session-only (they end on restart), up to 8 members, 60 s invitations, leader hand-over, 120 s reconnect grace, party chat `/pc`. |
| Profiles | Interactive profile menu. Gamemode plugins add their own section through the API; sections are hidden when the owner's "public statistics" setting says so. |
| Privacy | Per-player settings: who can send friend requests / party invitations, who can see you online, who can see statistics, notification choices. Blocking overrides every setting and never tells the blocked player. |
| Notifications | Clickable buttons with a typed-command fallback in the same line, per-player rate limit, de-duplication, per-player opt-outs. |
| API | Versioned, immutable results, Bukkit events, extension points for profile sections and chat moderation. Friendship is never a permission. |
| Admin | `/social admin ...` read-only diagnostics + config reload; console, or pinned owner UUIDs only. |

## Install

1. Plan a restart window. **Installing needs a server restart, which must be approved by the server owner first.** Nothing in this repository deploys or restarts anything.
2. Copy `CCSocial-<version>.jar` into `plugins/`.
3. Start the server once. `plugins/CCSocial/config.yml` and `ccsocial.db` are created.
4. Make sure the login plugin is named as in `identity.auth.plugin-name` (default `plsjstlogin`). Without a working login check **nobody is verified and every persistent social feature is locked** (by design).
5. Optional: add your UUID to `admin.owner-uuids` and grant `ccsocial.admin` to use `/social admin` in game (the console always works).
6. Check `/social admin status` and `/social admin integrations`.

Rollback: stop the server, remove the jar, start the server. `plugins/CCSocial/` can stay (the database is only read by CCSocial). A pre-upgrade backup is written to `plugins/CCSocial/backups/` before any schema migration.

## Commands

| Command | Meaning |
| --- | --- |
| `/social` (`/soc`) | Dashboard menu. Sub-commands: `friends`, `requests`, `party`, `invites`, `settings`, `blocked`, `profile [name]`, `find [name]`, `block <name>`, `unblock <name>`, `report <name>`, `help` |
| `/friend add <name>` / `accept [name]` / `deny [name]` / `cancel <name>` / `remove <name>` / `favorite <name>` / `unfavorite <name>` / `list` / `requests` | Friends. `/friends` opens the list. |
| `/party create` / `invite <name>` / `accept [name]` / `decline [name]` / `leave` / `kick <name>` / `promote <name>` / `disband` / `list` / `invites` | Parties. With no argument the party menu opens. |
| `/pc <message>` | Party chat. |
| `/profile [name]` | Open a profile. |
| `/social admin status\|diagnostics\|reload\|integrations\|storage\|migrations` | Diagnostics (see [docs/PERMISSIONS.md](docs/PERMISSIONS.md)). |

Every command works from the menus too; menus never need typing except searching.

## Configuration

`plugins/CCSocial/config.yml` is fully commented. Invalid values are replaced by safe defaults and listed under `/social admin status`. `/social admin reload` applies changes (identity/storage/integration switches need a restart).

## Important behaviours to know

* **Verified accounts only.** A player is "verified" when the login plugin says they are logged in **and** their UUID equals the offline UUID for their name. Usernames, IP addresses and chat are never used to identify anyone.
* **Party chat respects mutes or stays off.** CCSocial refuses to relay party chat unless it can verify who is muted: through EssentialsX's API and, for CCSMPControl, through a `ChatRestrictionProvider` that CCSMPControl must register (see [docs/INTEGRATION_REQUESTS.md](docs/INTEGRATION_REQUESTS.md)). It ships **disabled** (`party.chat.enabled: false`); `/pc` explains that it is unavailable. Enable it only after CCSMPControl registers its provider. Nothing is ever stored.
* **Parties disappear on restart** by design (session-only).
* **Blocked, hidden and private all look the same** ("unavailable"). Vanished players are treated exactly like offline players.
* **Optional plugins** (CCTitles, EssentialsX, CCSMPControl, CCUpdates, LuckPerms) are discovered at run time; absent ones are skipped.

## Build

```bash
cd CCSocial
mvn -B -ntp verify        # compiles both modules, runs 160 automated tests
```

Outputs: `ccsocial-plugin/target/CCSocial-<version>.jar` (the plugin, API classes bundled) and `ccsocial-api/target/CCSocial-API-<version>.jar` (compile-time API for other plugins). Builds are reproducible (`project.build.outputTimestamp`).

## More

* [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) - design, data model, threading
* [docs/API.md](docs/API.md) - integration guide for CCOneBlock, CCSMPControl, CCDuels and others
* [docs/PERMISSIONS.md](docs/PERMISSIONS.md)
* [docs/TESTING.md](docs/TESTING.md) - test results and what is not verified
* [docs/INTEGRATION_REQUESTS.md](docs/INTEGRATION_REQUESTS.md) - changes other plugins need (for approval)
* [docs/RELEASE.md](docs/RELEASE.md) - how to publish
* [docs/HANDOFF.md](docs/HANDOFF.md) - developer handoff
* [CHANGELOG.md](CHANGELOG.md)
