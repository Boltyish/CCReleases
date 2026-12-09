# CCOneBlock 1.0.0 installation and setup

Use Paper 1.16.5 build 794 with Java 17 and the startup options already verified for that legacy Paper build. Use the verified plsjstlogin, EssentialsX and MyWorlds versions for the inventory and teleport checks. LuckPerms and CCSMPControl provide the verified Owner context when Control is installed. CCSocial, CCLobbyGuard, TAB, CCUpdates, DoubleEnderChest and ZNPCsPlus use their existing server settings or the scoped steps below.

## 1. Install in SETUP

1. Confirm the server is healthy, has room for the backup and JAR, and is outside another maintenance window. Notify players at least 15 seconds before stopping, then use the host's graceful stop.
2. Obtain a new successful stopped-server backup and record its reference. It must include worlds, player data, plugin settings and databases. Keep earlier backups. If backup creation is blocked, restore normal server operation and defer installation.
3. Compare the downloaded JAR with the released SHA-256. Install only `plugins/CCOneBlock-1.0.0.jar`. Start the server and check startup, plugin count and the mode. A fresh install creates `plugins/CCOneBlock/config.yml` and `cconeblock.db`.
4. Use the already-pinned name and exact UUID from the server's verified Owner system. Check the current authenticated session before pinning. This needs no new staff permissions. The example placeholders are replaced with the values from the verified record.

```text
ccsmp owner list
```

```text
ob admin owner add <verified-uuid> <exact-name> Pin the existing verified server Owner
```

```text
ob admin status
```

```text
ob admin integrations
```

```text
ob admin data check
```

Expect SETUP and a closed public gate. Readiness items that need a client test stay unverified.

## 2. Provision the worlds and inventory groups

Use these commands from the console with CCOneBlock active in SETUP. Enable `testing.enabled` in `plugins/CCOneBlock/config.yml` before the planned startup if the private TEST realm is required. It is a startup topology setting.

```text
ob admin worlds create Provision the four OneBlock release worlds
```

```text
ob admin worlds verify
```

```text
ob admin worlds create --test Provision isolated worlds for private testing
```

```text
ob admin worlds verify --test
```

Back up `plugins/My_Worlds/inventories.yml` before grouping. Verify that the named worlds are dedicated to the new realm and have never been merged with a foreign group. MyWorlds merges existing groups transitively. Check the group topology first.

```text
world inventory merge oneblock oneblock_nether oneblock_the_end oneblock_hub
```

```text
world inventory merge oneblock_test oneblock_test_nether oneblock_test_the_end
```

```text
ob admin realms check
```

```text
ob admin setup
```

The production hub uses the production OneBlock inventory group. The hub can show the market and other menus. Physical listing custody and reward delivery require the authenticated player to be in the matching island Overworld, so a queued delivery can be picked up on the island. TEST uses its own group. Preserve the existing Survival/Frostfall arrangement and the lobby group. If DoubleEnderChest is installed, its extra slots need equivalent separate storage groups in `plugins/DoubleEnderChest/config.yml`. Back up that file, add only the two OneBlock groups and verify the group keys are unique.

## 3. Integrations

- Check `/ob admin integrations` for the login, MyWorlds, EssentialsX, CCLobbyGuard, CCSocial, TAB and CCUpdates adapters. Inspect the CCSMPControl Owner context before granting access. Party chat can stay disabled.
- The optional `/ic` shortcut is registered only if the command is free at startup. `/ob chat` always remains available to an authenticated island member. Check `/ob`, `/oneblock` and `/ic` with `/help` and use `/cconeblock:ob` for NPC bindings.
- `integrations.ccupdates.mode: auto` requests registration of `cconeblock-1-0-0` as IN_DEVELOPMENT. Confirm the stored state with `/updates list`. Publishing is a separate Owner decision after successful gameplay testing.
- If you enable TAB's scoreboard, back up `plugins/TAB/config.yml`. Put the OneBlock entry before any fallback entries in `scoreboard.scoreboards`. On a server where scoreboards were disabled, scope every active board so enabling the feature does not expose old defaults on other worlds. Keep existing active lobby and Survival definitions and conditions on servers that already use them.

```yaml
oneblock:
  display-condition: "%world%=oneblock|%world%=oneblock_hub"
  title: "&bOneBlock"
  lines:
    - "&7Island &f%oneblock_island%"
    - "&7Role &f%oneblock_role%"
    - "&7Members &f%oneblock_members%"
    - "&7Level &f%oneblock_level%"
    - "&6SkyCoins &f%oneblock_coins%"
    - "&7Treasury &f%oneblock_treasury%"
```

```text
tab reload
```

## 4. Paste and protect the hub

WorldEdit 7.2.16 passed the Paper 794 paste rehearsal for the supplied `islandspawnbuild.schem`. Its Sponge v2 clipboard is 96 × 91 × 84. Use the server's WorldEdit `plugins/WorldEdit/schematics/` folder for the owner's file. Save a hub backup before pasting. Keep this paste within the provisioned `oneblock_hub`. Apply the following placement only to a fresh, unmodified hub.

```text
/ob admin hub visit Prepare the OneBlock hub in private
```

```text
//schem load islandspawnbuild
```

```text
//pos1 -16,67,25
```

```text
//toggleplace
```

Check the WorldEdit response says the placement point is position 1. The tested bounds are `(-48,45,-42)` through `(47,135,41)`. Use your usual authorized building flight to stay clear of the paste volume. The normal paste includes air, which cleared the generated platform in the rehearsal.

```text
//paste
```

```text
//toggleplace
```

The rehearsal found a clear landing at `(-0.5,101,1.5)` on cyan terracotta. Inspect the actual landing from the hub. Set the Bukkit spawn in that world and then record the plugin spawn while standing in the chosen spot.

```text
/minecraft:setworldspawn -1 101 1
```

```text
/ob admin hub setspawn Set the verified flat arrival spot for the OneBlock hub
```

Check a second arrival, the build and block protection, a void rescue, and lobby exit. The schematic contains no functional portal blocks. Leave any decorative portal unlinked. CCOneBlock also denies portal travel from the hub and all OneBlock dimensions. If a fresh paste needs reverting before other work, use its WorldEdit session undo after checking the world's identity and your edit history. Otherwise use the hub backup.

## 5. Place and bind NPCs

Choose each position in `oneblock_hub` in-game. ZNPCsPlus 2.0.0 supports this command set. Use your existing NPC setup authorization. The actions run as the clicking player.

```text
/npc create ob_guide player
```

```text
/npc holo add ob_guide <aqua>OneBlock Guide
```

```text
/npc action add playercommand ob_guide RIGHT_CLICK 1 0 cconeblock:ob menu guide
```

Repeat the create and hologram steps at your chosen positions for `ob_island`, `ob_market`, `ob_quests`, `ob_upgrades`, `ob_rankings` and `ob_lobby`. Bind these commands once per NPC.

```text
/npc action add playercommand ob_island RIGHT_CLICK 1 0 cconeblock:ob menu island
```

```text
/npc action add playercommand ob_market RIGHT_CLICK 1 0 cconeblock:ob menu market
```

```text
/npc action add playercommand ob_quests RIGHT_CLICK 1 0 cconeblock:ob menu quests
```

```text
/npc action add playercommand ob_upgrades RIGHT_CLICK 1 0 cconeblock:ob menu upgrades
```

```text
/npc action add playercommand ob_rankings RIGHT_CLICK 1 0 cconeblock:ob menu top
```

```text
/npc action add playercommand ob_lobby RIGHT_CLICK 1 0 lobby
```

Use the existing lobby command after checking it lands in the configured lobby. Use the verified Essentials spawn command if the server has a different lobby alias. Check each action's listing and test a click during the private rehearsal.

```text
/npc action list ob_guide
```

```text
/npc storage save
```

## 6. Rehearse and review activation

Keep SETUP during the first private round. The Owner creates the TEST island and invites only the accounts taking part. The first command returns the test ID.

```text
/ob admin test create label=Release_Rehearsal Verify private OneBlock gameplay
```

```text
/ob admin test invite <test-id> <tester> Invite this account to the release rehearsal
```

```text
/ob test join <test-id>
```

```text
/ob menu
```

```text
/ob test leave
```

Use the acceptance checklist in the source repository for Java and Eaglercraft client checks. Include one to four members, invite consent and revocation, chat and confirmations, TPA and pending requests, lobby travel, full inventory and both halves of the Ender Chest, disconnects, trade and market transactions, and backup/restore. Confirm uninvited accounts stay outside the sandbox. Check the integration states, guards and database again.

Public activation requires the Owner to verify and record the three real-server checks on the running JAR, then advance the mode. Only do this in a separately authorized activation window. [Acceptance tests](https://github.com/Boltyish/CCOneblock/blob/release/1.0.0/docs/TESTING.md)

```text
/ob admin attest realms.inventory-group <evidence and reason>
```

```text
/ob admin attest protection.real-paper <evidence and reason>
```

```text
/ob admin attest clients.java-eaglercraft <evidence and reason>
```

```text
/ob admin setup
```

After the Owner authorizes use of the public gate, advance through TESTING and READY, then request activation and confirm the one-time code in-game. Verify first entry and a return to the lobby before separately authorizing a changelog announcement.

```text
/ob admin mode testing Begin the approved acceptance phase
```

```text
/ob admin mode ready Record completion of the acceptance checks
```

```text
/ob admin activate Open OneBlock after the approved checks
```

```text
/ob admin activate confirm <one-time-code>
```

## 7. Rollback

If startup fails, stop gracefully and move the new JAR out of `plugins/` to quarantine it. Restore only the configuration files changed for OneBlock from their verified backups. Keep the OneBlock data and new worlds unless a recovery decision has explicitly selected a verified restore point. Verify the prior plugin set starts, the existing worlds and inventory groups are intact, and players can reconnect. Use the full stopped-server backup if targeted recovery cannot return the server to a known consistent state. Restoring the whole server replaces newer work and requires a separate recovery decision.
