# CCOneBlock 1.1.1 (Bedrock names)

- **Bedrock players can use everything in OneBlock.** Their names start with a dot (`.Xbox_Kid`), and creating an island without a name failed for them. The default name is now "Xbox_Kid Island", without the dot.
- Menu buttons for a member with such a name (role, remove, trust, invite, trade) work.
- Owner tools find Bedrock players and never mistake them for another account.
- Nothing changes for Java and Eaglercraft.

## For the server

- Paper 1.21.11, Java 21. Only needed with Bedrock crossplay (CCAuthBridge), harmless without it. Reproducible build (two clean builds, identical SHA-256, see the .sha256 file).
- **Upgrade:** put the jar in `plugins/`, remove CCOneBlock 1.1.0, restart. No database migration, no config change.
- **Rollback:** put the 1.1.0 jar back and restart. Data is the same. Bedrock islands stay; only the two problems above come back.
- **Tested:** 1,735 automated tests; on staging a Bedrock player created an island, opened every page of the main menu, was invited, promoted and removed, and used the trade commands.
- **Not tested:** real Bedrock devices.
