# CCResourcePack 1.2.3-mc1.21.11

The server's resource pack: a new look for the Ender Dragon, End Crystals, End items and creatures. An event adds its models, sounds and music on top.

**New in 1.2.3**: the server remembers over a restart which clients loaded the pack before. Until now that note was only written when something else changed too, so after a restart the rules for browser clients were looser than intended.

**New in 1.2.2**: slow devices get 300 seconds to load instead of 180. The pack files are the same as in 1.2.1, so nobody downloads anything again. They stay in the folder of 1.2.1.

**From 1.2.1**: the event files contain the violet mist for the horizon of the End (used by CCEndgame 1.2.1). The base pack is the same file, so nobody downloads it again.

**From 1.2.0**
- **Required in every world, for everybody whose game can load it**, Owners and staff included, independent of any event. It is sent after every login.
- After the login the player waits until it is loaded: no moving, no commands, nothing can hurt. Usually a few seconds; from the second time on it comes from the game's own cache.
- "No" disconnects with an explanation. `/pack off` is refused.
- **Clever Next (26.2) counts as able**: a player loaded the pack with it on the live server.
- Fixed: after one lost connection the pack was not offered again and nobody was told. Now it is sent at every login. Only if a game closes three times in a row while loading, one visit works without it, with a message, and the next login tries again.
- Failed downloads are repeated three times (5, 20, 60 seconds). Then a certain Java client is asked to join again; an unknown client may play. If the download address itself is down, nobody has to wait.
- The log shows every step: asked, said yes, loaded, or why not.

**Fallbacks**: Minecraft 1.8 closes itself on any server pack when its folder `server-resource-packs` is missing, so 1.8 players only get it after `/pack on`. If the game closes then, it is off again at the next login. Older browser clients are offered it but may play without. A client that never answers is let in after 45 seconds.
**Console**: `pack` (who has it, how each client identifies itself), `pack allow <player>` (may play without), `pack require <player>` (takes that back and starts over).

**Update**: replace the jar and restart. Nothing to configure.
**Rollback**: put 1.2.1 back and restart.
**Tested** on an isolated server: real clients 1.21.11 and Clever Next 26.2 (in Chromium) with an empty cache, a kept pack, a download of 210 seconds and one that breaks off; earlier 26.2, 1.12.2 and 1.8.8; bots for refusal, silence, lost connections, failed downloads and changing worlds. **Not tested**: older Eaglercraft clients, Bedrock.

**Credits**: "Fancy End" by Napino (CC BY-NC-ND 4.0, unchanged, not for sale), "Glowing Ender Dragon" by Eianex (MIT), "True Ending: Ender Dragon Music" by limesplatus (loaded from its official page, not contained here). Details: `CREDITS.txt` inside each pack. End Stone and terrain are untouched.
