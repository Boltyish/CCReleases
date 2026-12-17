# CCSMPControl 2.1.0-rc.2-mc1.21.11 - Survival Protection

Paper 1.21.11, Java 21. Replaces 2.1.0-rc.1 (Survival End lockdown, kept unchanged).
Source: Boltyish/CCSMPControl, branch claude/nice-brown-la1qji. Reproducible build (two clean builds, identical SHA-256).

- 30 s PvP combat tags in world / world_nether / world_the_end only; combat logging = verified inventory snapshot, then one normal PvP death. CCLifesteal applies its own heart rule once.
- Trial Chambers (Survival Overworld): PvP never tags; hostile mob damage = 20 s outgoing teleport restriction; no disconnect penalty; no homes inside; incoming /tpahere works.
- Teleport rules on the teleport event itself (commands, aliases, NPC, GUI, plugins, portals); Ender Pearls and walking untouched. No command is blocked.
- Owner Inventory Recovery Center (Bolty, Boltyfrr only): previews, full/individual restore, XP, heart reversal, delivery queue, audit. Idempotent, never overwrites.
- Tests: 167 automated (MockBukkit 4, not a real server), 0 failures. Not yet exercised on the live server: a real combat-log death, death-drop tracking, real Trial Chamber lookup, EssentialsX home event, heart reads/reversal.
