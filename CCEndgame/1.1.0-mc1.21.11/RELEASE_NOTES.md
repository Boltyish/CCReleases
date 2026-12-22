# CCEndgame 1.1.0-mc1.21.11

A community event for Survival. Paper 1.21.11, Java 21. Needs CCSMPControl 2.2.0 or newer. CCResourcePack 1.0.0 is optional and unchanged.

**New**
- The community challenges begin by themselves on January 1, 2027, 12:00 AM Pacific Time, also when nobody is online. Before that nothing counts; progress already made is kept.
- A live countdown in the menus, a short message after every login and one title per login in Survival.
- Owners can move the date, start early, and pause or continue the counting.
- Milestones for all challenges together and a small thank-you for everybody who helped.
- Pause Test, Resume Test and View Results directly in the test menu; a switch for minions; recovery records.
- Right click on a sealed End portal opens the event screen.

**Fixed**: the boss bar shows the event name, long titles fit on the screen, the optional pack is no longer reloaded between two test rounds.

**Update**: replace the jar and restart. Nothing to configure. No fight starts by itself.
**Rollback**: put 1.0.0 back and restart. 1.0.0 has no start date, so challenges would count immediately.
**Tested**: unit tests with a simulated clock, bot scenarios on an isolated real Paper 1.21.11 server, a real 1.21.11 client.
**Not tested**: Eaglercraft clients, many real players at once.
