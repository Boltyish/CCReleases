# CCSMPControl 2.4.0-mc1.21.11

For Paper 1.21.11, Java 21.

**New: `/guide`**, a guide to the whole server for every player: how to begin, Survival, OneBlock, the Backrooms, the final event, crates, commands, rules and help. Also `/serverguide`. It opens as a menu, works with taps, and from the console only prints a list of its topics. `/guide <topic>` goes straight to one topic, and a figure in the lobby can open it.

The texts are in `plugins/CCSMPControl/guide.yml` (made at the first start) and can be changed there.

Nothing else is changed: no new permission, no change in accounts, moderation or other plugins.

**Update**: stop the server, take the old jar out of `plugins/`, put this one in, start. **Back**: swap the jars again; `guide.yml` may stay.

**Tested**: 215 unit tests, bots and a real Java 1.21.11 client on an isolated server. Not tried with Eaglercraft or Bedrock.
