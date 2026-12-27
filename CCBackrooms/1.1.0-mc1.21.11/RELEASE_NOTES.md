# CCBackrooms 1.1.0-mc1.21.11

For Paper 1.21.11, Java 21. Needs CCSMPControl 2.2.0 or newer and MyWorlds with separate inventories, like 1.0.0. No resource pack, no new dependency, no change in other plugins.

**New**
- The Poolrooms: a new level right after the offices, always at night, lit from under the water, with its own rooms, three objectives and things to discover.
- A reception: everybody arrives there first, with their own things already put away safely. From there down with the lift, with friends, on with an earlier expedition, or home through the green doors.
- New places and rare events in every level, and a journal.
- The guide in the lobby (our own figure, or one you already have) leads to the reception.

**Fixed, both were in 1.0.0**
- "Alone" refused the person who pressed it.
- The first rooms of the next group could be missing when somebody next door stood at the far edge of their level. Places are now far enough apart, and nobody is moved any more before there is a floor.

**Update from 1.0.0**
1. Nobody should be inside: `backrooms stop`.
2. Stop the server, take the 1.0.0 jar out of `plugins/`, put this one in, start.
The database gets one new column (migration `1.1.edition`, once). Progress, unlocked levels and unfinished expeditions stay; expeditions from 1.0.0 keep their old rooms. The state (closed, test, open) stays as it was.

**Back to 1.0.0**: `backrooms stop`, stop the server, swap the jars again. 1.0.0 can read the database; expeditions that were started with 1.1.0 wait there unseen until 1.1.0 is back.

**Tested**: see the test report in the source repository. Bots and a real Java 1.21.11 client on isolated servers. Not yet played by other people; Eaglercraft and Bedrock have not been tried with it. Very old Java clients (1.12) can play, but see birch bark in place of tiles.
