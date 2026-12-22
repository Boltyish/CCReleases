# CCOneBlock 1.1.0 (The Three Realms)

The full 1.1.0 release. On top of beta.4 it adds the Relic Archive, visiting and community events, companions and cosmetics, and Island Assistants. Nothing is reset. Database migrations M026 to M029 (additive).

- **Relic Archive and Creature Codex:** `/ob archive` and `/ob codex` remember every relic and creature you find and pay small one-time rewards.
- **Visit islands:** `/ob access` lets you open your island to invited players, friends or everyone; it stays private until you choose. Visitors can look around but never build or take anything. Warps, likes, a guest book and an island browser come with it: `/ob community`.
- **Events:** a weekly Community Expedition everybody works on together, Island of the Week, and building and fishing contests with fixed SkyCoin prizes.
- **Companions and cosmetics:** `/ob cosmetics`. Companions, trails, auras and titles, earned or bought with SkyCoins. They only look nice, and you can hide those of others.
- **Island Assistants:** `/ob assistants`. Helpers who gather while your team plays; collect their work into your pouches.
- **Chapters at a glance:** `/ob chapters` shows all three realms with your progress, travel buttons, Mastery and what opens the next one.
- **Clearer menus:** every feature can be reached from `/ob menu` (collections, commissions, the shop and pens were command-only before), in cyan and purple, with each realm in its own colour. Locked fights say what is missing.
- **Fixed:** the "End the structure early" button now works, and `/ob structure` works in the Nether and the End. An exploding bed in the Nether or End can no longer break the pad around your magic block. `/ob border` shows the edge in every realm. The player guide describes all three realms.
- **Balance:** rewards and prices were checked again with all three realms. Nobody loses coins or progress.
- **For the Owners:** the Control Center gained inspection, safe repairs, missing-reward recovery, temporary island restrictions, delivery decisions, numbers and backup comparison.

## For the server

- Paper 1.21.11, Java 21. Replaces every 1.1.0 beta. Reproducible build (two clean builds, identical SHA-256, see the .sha256 file).
- **Upgrade:** put the jar in `plugins/`, remove the old CCOneBlock jar, restart. The database is backed up, then migrated (M026 to M029, additive). No config change is needed; the public setting is kept.
- **Rollback:** stop the server, put the old jar back, restore `plugins/CCOneBlock/backups/cconeblock.db.*.pre-M026_archive.*` as `cconeblock.db` (delete `-wal` and `-shm`), start. An older version refuses the newer database and changes nothing.
- **Tested:** 1,732 automated tests; upgrade from beta.4, rollback and the new features on an isolated Paper 1.21.11 server with scripted clients.
- **Not tested:** real Java, Eaglercraft and Clever clients; many players at once; the end of a contest with its payout in game.
