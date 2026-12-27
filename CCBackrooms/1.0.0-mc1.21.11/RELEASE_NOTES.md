# CCBackrooms 1.0.0-mc1.21.11

A cooperative exploration mode of its own for Paper 1.21.11, Java 21. Needs CCSMPControl 2.2.0 or newer and MyWorlds with separate inventories. Used when present: CCUpdates, PlaceholderAPI.

**What it is**
- Three levels: The Endless Offices, The Unlit Complex, The Maintenance Tunnels. Every expedition is arranged anew from designed rooms, and the plugin walks through it to check that it can be finished before anybody enters.
- Nine objectives in the levels: puzzles, deliveries, repairs, somebody to bring back. All can be done alone; groups of up to four.
- Five kinds of inhabitants. They cannot be fought and never have to be: each follows a rule that can be learned and warns before it does anything.
- Ranks, tapes, feats, mastery, best times, weekly challenges. Rewards are cosmetic only.
- No resource pack, no mods. Uses only blocks, sounds and menus that Java, browser and Bedrock clients can show (so far only tested with the Java client). Settings for flicker, effects, volume, written sounds and brightness.

**Safe by design**
- Own world, own inventory. Own items are saved before entering and compared afterwards. Nobody dies, no hearts are lost, no combat-log penalty.
- No other plugin is changed. The world `ccbackrooms` is made by the plugin; existing worlds are never touched.

**Install**: put the jar into `plugins/` and restart. It starts *closed*: only verified Owners can enter. `/backrooms owner` opens a public test or the release.
**Rollback**: `backrooms stop`, stop the server, remove the jar.
