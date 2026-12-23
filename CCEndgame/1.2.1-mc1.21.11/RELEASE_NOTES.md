# CCEndgame 1.2.1-mc1.21.11

A community event for Survival. Paper 1.21.11, Java 21. Needs CCSMPControl 2.2.0 or newer. Use it together with CCResourcePack 1.2.1.

**New in 1.2.1: a dark, purple void**
- The dark void sky stays during the fight. The boss bar used to replace it with one flat colour.
- The fog of the End is deep violet instead of bright dusty pink (that colour came from the terrain datapack).
- Violet mist all around the horizon fades into black. It is one picture without any effect on the fight.
- Only a look: textures, terrain, music, damage and all rules are the same. Colour: `end-fog` in `config.yml`, or `off`.
- The fog colour belongs to the End's biomes, so OneBlock's End shows it too. Nothing else changes there.

**From 1.2.0**: effects in pink, lavender, dark violet and crystal blue; boss music for the whole fight; warning areas exactly as large as the area that is hit.

**Unchanged**: challenges, the January 1, 2027 start, the sealed End, manual approval, health, protected deaths, inventories, the egg and the Reawakening.

**Update**: replace both jars and restart. Nothing to configure. No fight starts by itself.
**Rollback**: put 1.2.0 (and CCResourcePack 1.2.0) back and restart. The data fits both; the old fog is back at once.
**Tested**: unit tests, bot scenarios on an isolated real Paper 1.21.11 server, real 1.21.11 and 26.2 clients.
**Not tested**: the new void in Clever Next, Bedrock, many real players at once. 1.12.2 and 1.8.8 keep their own dark End.
