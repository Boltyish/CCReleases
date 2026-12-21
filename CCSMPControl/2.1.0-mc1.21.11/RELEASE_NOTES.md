# CCSMPControl 2.1.0-mc1.21.11 - The Control Overhaul

Paper 1.21.11, Java 21. Replaces every 2.1.0-rc build. Reproducible build (two clean builds, identical SHA-256, see the .sha256 file).

**Rules (Survival, its Nether and its End only)**
- PvP combat 20 s, Trial Engagement 10 s, teleport grace 5 s (grace stops new tags only, it is not invincibility).
- Logging out in PvP combat = one normal PvP death after a verified inventory snapshot. Hearts are decided by CCLifesteal alone.
- Trial Chambers: no PvP tags, no log-out penalty, no usable homes; /tpahere to a team mate inside works.
- Combat exemptions are tied to verified accounts and scoped (PvP, Trial). Owner tools never end the user's own fight.

**Owner Control Center** (`/controlcenter`): 11 categories, player and restriction inspector, setting history with rollback, incidents and item recovery, access check, restart countdown, diagnostics. Verified, console-bound holders only. Staffwatch and vanish stay disabled for everyone.

**Repaired**: command blocks are no longer treated as the console; a ban that could not be recorded is undone; combat-log notice after every incident; lighter move and health checks.

**Upgrade**: `config.yml` is never rewritten; see `config-reference.yml`. The database is backed up, then migrated (M006-M008; accepts rc.1 and rc.3 databases).
Set CCLifesteal `combat.penalize-quit-reasons: []` and EssentialsX `teleport-invulnerability: 0`.

**Rollback**: stop the server, put the old jar back, restore `plugins/CCSMPControl/backups/ccsmpcontrol.db.*.pre-M008_control_overhaul.bak` as `ccsmpcontrol.db` (delete `-wal` and `-shm`), start.

**Tested**: 181 automated tests (mock server; 1 opt-in test skipped) and bot scenarios on an isolated real Paper 1.21.11 server.
**Not tested**: how it looks in a real Java or Eaglercraft client; PvP inside a OneBlock world; the exact production build of MyWorlds.
