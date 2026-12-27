# CCEndgame 1.3.0-mc1.21.11

A community event for Survival. Paper 1.21.11, Java 21. Needs CCSMPControl 2.2.0 or newer. Works with CCResourcePack 1.2.2 or newer (1.2.4 stays as it is).

**New in 1.3.0: a fight that ordinary players can win**
- Nobody is thrown off the island or killed by one touch any more. The dragon's body, breath and fireballs have an upper limit, throws are much shorter, and no player loses more than 60 % of their health to the dragon within three seconds.
- Attacks do 20 to 35 % less damage, major attacks give 3 to 5 seconds to react, and only one major attack happens at a time, with a pause afterwards.
- Less health (200 for one player, 30 more for each other, 650 at most) and fewer minions for small groups. The dragon lands regularly.
- Marked players see it on their screen; every dangerous area is drawn, so no attack needs sound.
- The fight eases a little after several deaths and returns to normal afterwards. It is never harder than the chosen difficulty, and the dragon's health is never changed secretly.
- Remaining protected deaths are shown after each death and on return.

**New for Owners**
- Test difficulty (Easier, Recommended, Intense), separate from the official one.
- Practise one phase, Restart the fight, EVACUATE NOW.
- A report after every fight: duration, deaths, damage and hits per attack, hardest phase. Console: `endgame report`.

**Unchanged**: phases, music, dark purple void, dragon look, cinematics, challenges and their January 1, 2027 start, the sealed End, approval and manual start, two protected deaths, rewards, the one egg, inventories, Reawakening.

**Update**: replace the jar and restart. Old balance values in `config.yml` are replaced once; values you changed yourself stay, and a copy of the file is kept in `plugins/CCEndgame/.cc-backups/`.
**Rollback**: put 1.2.2 and the saved `config.yml` back and restart.
**Tested**: unit tests; bots on an isolated Paper 1.21.11 server: complete simulated fight with three players, vanilla dragon contact before and after, official victory, power cut, all earlier scenarios, new Owner tools.
**Not tested**: real players in a full fight, Bedrock.
