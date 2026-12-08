# CCOneBlock 1.0.0-rc.1 (release candidate, NOT activated)

Paper 1.16.5 (build 794), Java 17 bytecode. OneBlock gamemode, Overworld only (Nether 1.1.0, End 1.2.0; island visiting, warps and prestige 1.1.0).

**Release candidate.** Verified by the automated suite (JUnit with mocks, fakes and hand-written partner-API stand-ins; 1438 tests, 0 failures). NOT run on a real Paper server, a Java client or an Eaglercraft client. Installing it does not start the gamemode: a fresh install starts in SETUP and only `/ob admin activate` (readiness gate and one-time code) can activate it.

## Highlights
- Island creation, invitations, roles, transfer; one permanent island per player; members-only protection.
- Block engine, phases, structures, loot, mobs, events, bosses, virtual spawners.
- SkyCoin ledger, levels, skills, upgrades, quests, market and secure trade.
- Interactive windows for all of it (every button types one ordinary `/ob` line).
- TPA-GUARD: teleports into or out of OneBlock worlds are cancelled, except OneBlock's own and exits to the configured lobby world. No staff exemption.
- Island chat mode, TAB sidebar placeholders, CCSocial and CCLobbyGuard links (all optional).
- Owner tools: audit chain, `/ob admin data check|backup`, worlds, readiness, owner pinning.

## Install
Copy `CCOneBlock-1.0.0-rc.1.jar` to `plugins/`, restart, follow `docs/HUB_SETUP.md` in the source repository (install order, hub, NPC bindings, TAB lines, backup and restore). Rollback: stop the server, remove the jar; `plugins/CCOneBlock/` (database and backups) is kept.

## Known limits (see docs/HANDOFF.md "For Codex")
`/tpahere` from the lobby can pull an island player out; EssentialsX pending requests are not cancelled; no CCUpdates entry, public API, PlaceholderAPI, ZNPCsPlus adapter yet; sidebar refreshes every 5 s.

## Files
- `CCOneBlock-1.0.0-rc.1.jar` - the plugin
- `CCOneBlock-1.0.0-rc.1.jar.sha256` - SHA-256
