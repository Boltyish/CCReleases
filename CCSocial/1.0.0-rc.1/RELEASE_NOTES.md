# CCSocial 1.0.0-rc.1 (release candidate)

Friends, parties, profiles and privacy for Clark County SMP. Paper 1.16.5, Java 21 runtime, Java + Eaglercraft clients. Source: branch `dev/ccsocial` (`CCSocial/`).

**Release candidate.** Verified by 160 automated and mock-server tests (all passing). NOT yet run on a real Paper server or real clients, and not checked against the real login plugin. See `docs/TESTING.md` on `dev/ccsocial` for the real-server checklist.

## Highlights
- Persistent mutual friends: requests (7-day expiry), favorites, remove, blocking, pagination.
- Session-only parties (up to 8), invitations, leader handover, reconnect grace.
- Interactive profiles with gamemode sections via the public API; per-player privacy settings.
- Rate-limited clickable notifications with typed-command fallback.
- Versioned public API + 9 events; optional integrations: CCTitles, EssentialsX, CCSMPControl, CCUpdates.
- Verified accounts only (logged in + canonical UUID); fails closed.

## Party chat is DISABLED by default
`party.chat.enabled: false`. Enable it only after CCSMPControl registers its mute provider (see `docs/INTEGRATION_REQUESTS.md` #1).

## Install
Copy `CCSocial-1.0.0-rc.1.jar` to `plugins/`, restart (needs owner approval), check `/social admin integrations`. Rollback: remove the jar and restart; data in `plugins/CCSocial/` is kept.

## Files
- `CCSocial-1.0.0-rc.1.jar` - the plugin (API classes bundled)
- `CCSocial-API-1.0.0-rc.1.jar` - compile-only API for other plugins
- `*.sha256` - SHA-256 checksums
