# Integration requests (for owner approval - nothing here has been applied)

CCSocial does **not** modify any other plugin, repository, live configuration or permission. These are the changes other plugins need for full functionality, written so they can be approved and applied separately.

## 1. CCSMPControl - register a mute source (needed for party chat)

**Why.** CCSMPControl installed but without a `ChatRestrictionProvider` keeps `/pc` disabled (fail closed). CCSMPControl 1.x exposes no query API CCSocial could call.

**Change** (additive, soft dependency on `CCSocial-API`; see docs/API.md for the snippet): on enable, if `Social.api()` is present, register a provider with id `ccsmpcontrol` that answers `MUTED`/`ALLOWED` (or `UNKNOWN` when unsure) from its punishment store. Re-register if CCSocial enables later (`ServiceRegisterEvent`).

**Optional.** A report API so CCSocial need not run `/report` as the player. Until then CCSocial runs `/<reports.command> <name> [CCSocial] <reason>` as the reporting player; CCSMPControl's own checks, cooldowns and permissions apply. If CCSMPControl's `/report` has a different syntax, adjust `reports.command` or disable `reports.enabled`.

## 2. CCTitles - public rank tag (optional)

**Why.** Profiles show the equipped title (read from `CCTitlesApi` v1) but cannot show a public rank: CCTitles 1.0.x has no API for it and CCSocial will not guess from permissions or groups.

**Change.** Additive method on `CCTitlesApi` (v1 stays compatible): `Optional<String> publicRankTag(UUID account)` returning the same rank text CCTitles already shows publicly (nothing staff-only). CCSocial already calls it reflectively and shows it when present.

## 3. CCUpdates - changelog entry

CCSocial registers `ccsocial-1.0.0` ("Social System") as **in development** automatically when CCUpdates is present (`integrations.ccupdates.enabled`). Moving it to *released*, and its wording, is a CCUpdates/owner decision at release time; CCSocial writes no CCUpdates configuration.

## 4. Login plugin (plsjstlogin) - confirm the API shape

CCSocial discovers the "is logged in" method by shape (see docs/ARCHITECTURE.md) and reports what it found in `/social admin integrations`. It was verified against a **test double**, not the real plugin. After installing, check that line shows a bound method; if it says "unresolved", send that line to the maintainer so a precise adapter can be added (the plugin stays locked meanwhile, by design).

## 5. Gamemode plugins (CCOneBlock, CCDuels, ...)

Optional. Use `registerProfileProvider` and the party/friend queries described in docs/API.md. No change is required for CCSocial to run.

## 6. Server owner actions

* Put the owner UUID(s) in `admin.owner-uuids` and grant `ccsocial.admin` to the owner group if in-game diagnostics are wanted.
* Approve a restart window to install (CCSocial never restarts anything).
* Decide how/where the release jar is published (docs/RELEASE.md).
