# CCSMPControl 2.0.0-rc.1 (release candidate)

Paper 1.16.5 (build 794), Java 17 bytecode. Replaces `CCSMPControl-0.3.1-permissions-fix.jar`.
SHA-256: `d55bbf1bb1c32a900eaac83c9a8cda187450248bfb445587d3dbd0634edc0269` (reproducible: two clean builds, identical hash).
Source: `Boltyish/CCSMPControl`, branch `claude/nice-brown-la1qji` (docs in `docs/`).

**Live status (2026-12-07 18:46 UTC): installed on the live server by Owner authorization. Startup, storage, LuckPerms 5.5.71, login-plugin binding, migration of the v0.3.1 `records.yml` (57 audit rows, 1 Owner, 1 pending ban request) and the audit chain were verified in the log and console. In-game Owner/staff checks, the dashboard and CCSocial are still unverified (Owner offline, CCSocial not installed). Not announced as fully released.**

**Status: release candidate. Tested only against a mock server (MockBukkit, 129 automated tests, 0 failures, 1 skipped). NOT yet verified on a real Paper 794 server. Do not call it a verified production release until that has been done.**

## What is new
- Mandatory staff accountability: every privileged staff action (staff mode, vanish, staffwatch, inventory/Ender Chest inspection, warn/kick/mute/unmute/freeze/unfreeze, ban requests/approvals/denials, unban, reversals, ticket actions, `/ccrank`) needs the staff member's own reason, in commands and in the GUI. Blank and placeholder reasons ("staff duties", "investigation", "test") are refused. If an action cannot be recorded it is refused. Leaving staff mode/vanish/watch never needs a reason.
- Append-only, hash-chained investigation journal (migration `M004_staff_activity`); Owner-only "Staff Activity" dashboard and `/stafflogs activity`, `/stafflogs clarify`.
- CCSocial integration (optional): chat restriction provider `ccsmpcontrol` (MUTED / ALLOWED / UNKNOWN). Works without CCSocial.
- Staff mode and vanish are no longer restored on join; a new session needs a new reason.
- The v0.3.1 permission fix is unchanged: no command blocker, no allow/deny lists, LuckPerms and each command's own check decide. The Owner is still the pinned, authenticated UUID.

## Install (summary; full steps are in the delivery message)
1. Back up `plugins/CCSMPControl/` (config.yml, records.yml, staffguide.yml, old jar).
2. Announce, stop, replace the old jar in `plugins/` (no second CCSMPControl jar), start.
3. Check the log for `CCSMPControl 2.0.0-rc.1 enabled`; run `ccsmp status`, `ccsmp diag`, `ccsmp audit verify` in the console.
4. LuckPerms is NOT changed by this release. New node proposals are in `docs/PERMISSIONS.md` and are applied by the Owner by hand.

## Rollback
Stop, put the 0.3.1 jar back, start. `ccsmpcontrol.db` is ignored by 0.3.1; `config.yml`, `records.yml` and LuckPerms are not changed by the upgrade.

## Not tested
Real Paper 794, live LuckPerms and login plugin, Java/Eaglercraft clients, a real CCSocial, the successful staffwatch start (MockBukkit cannot run it).

## CCUpdates
The in-game changelog entry (see the CCReleases README) is an Owner step after live verification; CCSMPControl does not edit CCUpdates.
