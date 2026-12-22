# CCResourcePack 1.1.0-mc1.21.11

The server's resource pack: a new look for the Ender Dragon, End Crystals, End items and creatures, plus the event's models, sounds and boss music.

**New**
- **The pack is required** for every client that can load it. It is offered after the login; pressing "No" disconnects with a short explanation of how to switch packs on. Players who had packs switched off get one question to load it right there.
- The right file for each version: 1.21.11 and newer, 1.12.2, 1.8.8. Other versions keep the vanilla look.
- **Nobody is locked out by a technical problem.** A failed download is repeated three times, then the player keeps playing and can use `/pack retry`. Browser clients that cannot load packs or never answer always stay.
- Loaded once, kept by the game: joining again downloads nothing.
- Minecraft 1.8 closes itself on any server pack when its folder `server-resource-packs` is missing, so 1.8 players are only asked after `/pack on`.
- Console: `pack` (who has it, how each client identifies itself), `pack allow <player>`, `pack require <player>`. Setting `mandatory: false` makes it optional again.

**Update**: replace the jar and restart. Nothing to configure.
**Rollback**: put 1.0.0 back together with CCEndgame 1.1.0 and restart.
**Tested** with real clients on an isolated server: 1.21.11, 26.2, 1.12.2, 1.8.8. **Not tested**: Eaglercraft / Clever clients, Bedrock.

**Credits**: "Fancy End" by Napino (CC BY-NC-ND 4.0, unchanged, not for sale), "Glowing Ender Dragon" by Eianex (MIT), "True Ending: Ender Dragon Music" by limesplatus (loaded from its official page, not contained here). Details: `CREDITS.md` inside each pack. End Stone and terrain are untouched.
