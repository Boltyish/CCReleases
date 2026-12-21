# CCSMPControl 2.1.0-rc.3-mc1.21.11 - Survival Protection, final Owner authorization

Paper 1.21.11, Java 21. Replaces 2.1.0-rc.2 (do not install rc.2).

- Three Control Center holders: Bolty, Boltyfrr, Jaden_MAN (pinned, authenticated, console-bound; never a name, OP or wildcard).
- Jaden_MAN keeps the Trial Encounter exemption and has no PvP combat or combat-log exemption (fixed in code). A holder in combat cannot use an End visit, a switch or a maintenance window to escape it.
- Fixed: rc.2 never punished a combat log on a real server, because the login plugin ends the session first.
- OneBlock worlds can never be covered by Survival combat rules, even when listed in the configuration by mistake; no tag is carried out of Survival.
- Database: M006 (tables) and M007 (exemption scope), additive.
- Tested: 171 automated tests; isolated Paper 1.21.11 with CCOneBlock, MyWorlds 2.0.1 (build 370) and EssentialsX. Not tested: a real Trial Chamber, CCLifesteal heart changes, real Java or Eaglercraft clients.
