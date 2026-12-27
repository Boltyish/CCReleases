# CCBackrooms 2.0.0-mc1.21.11 "The Lost Expedition"

For Paper 1.21.11, Java 21. Needs CCSMPControl 2.2.0 or newer (2.4.0 for `/guide`) and MyWorlds with separate inventories, like 1.1.0. No resource pack, no new dependency, no change in other plugins.

**New**
- A campaign of eight levels with a last run and an ending. Four of the places are new, the others were rebuilt.
- A creature of its own for every level, with senses, ways to find you and ways to lose it, and a director that decides when it is quiet and when it is not.
- Darkness, scarce supplies, ten hearts for everybody, helping each other up, hiding places, heavy doors.
- An archive of a hundred entries, a person at the reception who talks, four difficulties.
- An objective page with pictures, hints in steps, and a way to things you look for.
- For Owners: balance sliders with undo, reports, a page to try every single part.

**Update from 1.1.0**
1. Nobody should be inside: `backrooms stop`.
2. Stop the server, take the 1.1.0 jar out of `plugins/`, put this one in, start.
New columns are added to the database once. Progress, unlocked levels and unfinished expeditions stay; expeditions of 1.x keep their old rooms. The state (closed, test, open) stays as it was.

**Back to 1.1.0**: `backrooms stop`, stop the server, swap the jars again. 1.1.0 can read the database; expeditions that were started with 2.0.0 wait there unseen until 2.0.0 is back.

**Tested**: see the test report in the source repository. Bots and a real Java 1.21.11 client on isolated servers. Not yet played by other people; Eaglercraft and Bedrock have not been tried with it.
