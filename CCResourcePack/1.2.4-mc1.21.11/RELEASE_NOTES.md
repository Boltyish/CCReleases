# CCResourcePack 1.2.4-mc1.21.11

**New in 1.2.4: Bedrock players are never asked for the pack.** Geyser cannot load a Java pack and answers for the player, so a Bedrock player was disconnected ("needs its resource pack") as soon as an event asked for its own files, for example on entering an endgame test. Now they play with their own look and do not wait after joining. Events see that they have no pack and use the normal Minecraft sounds and particles for every warning.

Nothing changes for Java and Eaglercraft: the pack is still required, and the pack files are the same, so nobody downloads anything again.

**Update**: replace the jar and restart. Nothing to configure.
**Rollback**: put 1.2.3 back and restart. Then Bedrock players cannot take part in endgame fights.
**Tested**: 12 automated tests; on staging a Bedrock player joined an endgame test, fought the dragon, destroyed a crystal, died twice under protection, returned, and got the same items back. A Java client that loads the pack stays, one that presses "No" is disconnected as before. Reproducible build (two clean builds, identical SHA-256). **Not tested**: real Bedrock devices, Clever Next again (its rules are unchanged).

**Credits**: "Fancy End" by Napino (CC BY-NC-ND 4.0, unchanged, not for sale), "Glowing Ender Dragon" by Eianex (MIT), "True Ending: Ender Dragon Music" by limesplatus (loaded from its official page, not contained here).
