# CCEndgame 1.2.2-mc1.21.11

A community event for Survival. Paper 1.21.11, Java 21. Needs CCSMPControl 2.2.0 or newer. Use it together with CCResourcePack 1.2.2.

**New in 1.2.2: the dragon may finish dying**
- Title, victory tune, announcement, rewards and the way back from a rehearsal come only after the whole death animation. Before, they came about eight seconds too early.
- The victory itself is still recorded at the moment of the last hit.
- Fixed: if the server stopped during the death animation, a new dragon could appear later in the open End, the way home stayed closed and the first Dragon Egg could be buried under the portal. The next start now finishes the death properly.
- Starting a new test while the dragon of the last one is still falling is refused with a message.

**Unchanged**: combat, abilities, health, the dark purple void, challenges, the January 1, 2027 start, the sealed End, manual approval, protected deaths, inventories and the Reawakening.

**Update**: replace both jars and restart. Nothing to configure. No fight starts by itself.
**Rollback**: put 1.2.1 (and CCResourcePack 1.2.1) back and restart. The data fits both.
**Tested**: unit tests; on an isolated real Paper 1.21.11 server the complete official victory, a power cut and a restart in the middle of the animation, and the earlier bot scenarios.
**Not tested**: Bedrock, many real players at once.
