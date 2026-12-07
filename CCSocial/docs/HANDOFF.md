# Developer handoff

State: feature complete for 1.0.0, packaged as **1.0.0-rc.1**; blocked only on real-server verification and owner decisions (below).

## Where things are

See AGENTS.md (code map and rules) and docs/ARCHITECTURE.md. Entry points: `cc.social.SocialPlugin` (wiring), `cc.social.core.SocialService` (all state), `cc.social.storage.Store` (all SQL), `cc.social.gui.Gui` (menus), `cc.social.command.SocialCommands`.

## Decisions worth knowing

* **Verified-or-nothing.** Every path funnels through `Identity.verified(Player)`; there is no admin or console bypass of the "social state belongs to a verified UUID" rule except `/social admin`, which reads aggregates only.
* **Blocking is silent.** `Status.UNAVAILABLE` and `Eligibility.UNAVAILABLE` deliberately merge "blocked", "privacy", "unknown" and "hidden". Do not add more specific wording.
* **Friend-request privacy has no "friends only"** (it would be unanswerable); the setting accepts EVERYONE/NOBODY only, and stored FRIENDS values are treated as NOBODY.
* **Party chat ships disabled** (`party.chat.enabled: false`) and, once enabled, stays off unless moderation is verifiable. This is intentional; the cost is that it stays off until CCSMPControl registers a provider (docs/INTEGRATION_REQUESTS.md #1).
* **Typed-command fallback** is appended to clickable notices so Eaglercraft/older clients are never stuck.
* **No public rank** because CCTitles has no API for it (request #2); CCSocial will not infer ranks from permissions/groups.
* **Reports** reuse CCSMPControl's `/report` as the player; no report data is stored by CCSocial.
* Menus avoid `WRITABLE_BOOK`, `MAP` and other meta-bearing materials so the mock test server can render them; use plain-meta icons for new buttons (heads are fine).

## Known limitations

* Parties do not survive a restart (by design) and are per backend server (no cross-server parties).
* Friends are per backend database; a network with several backends would need a shared database (not built).
* Login-plugin API shape unverified against the real plugin; reflection adapter reports what it found.
* No import from other friend plugins; no GUI chat input (searching uses `/social find <name>`).
* Notification clickability relies on client support for click events; the typed command is always shown.

## Next steps

1. Owner approves a test-server run; complete the checklist in docs/TESTING.md; fix findings.
2. Owner approves requests in docs/INTEGRATION_REQUESTS.md (CCSMPControl provider is the important one).
3. Owner decides the publishing location (docs/RELEASE.md), then promote rc.1 -> 1.0.0.
4. Optional: shared database for multi-backend networks; party persistence; activity feed.
