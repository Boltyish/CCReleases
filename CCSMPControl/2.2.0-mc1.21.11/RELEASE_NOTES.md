# CCSMPControl 2.2.0-mc1.21.11

2.1.0 plus the link for CCEndgame. Nothing else changes: without CCEndgame it behaves exactly like 2.1.0.

- CCEndgame may admit participants to an official encounter while Survival's End is locked. If CCEndgame is missing or fails, the End stays sealed.
- Touching a sealed portal opens the event screen.
- The End can be opened for good by one recorded official victory.

**Upgrade**: replace the 2.1.0 jar. No configuration or database change.
**Rollback**: put the 2.1.0 jar back and remove CCEndgame.
**Tested**: 186 automated tests (1 opt-in test skipped) and bot scenarios on an isolated real Paper 1.21.11 server.
