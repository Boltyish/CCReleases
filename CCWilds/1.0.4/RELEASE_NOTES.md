# CCWilds 1.0.4

Grave rules. Paper 1.16.5 (b794), Java 17.

- PvP deaths drop items normally and make no grave. This includes indirect kills: a player's arrow, TNT, pet,
  potion or end crystal, or dying within 10 s of being hit by a player.
- Natural deaths make a grave. It is owner-only for 5 minutes, then anyone can take the items.
- A grave despawns after its chunk has been loaded for 10 minutes in total. The timer pauses while the chunk
  is unloaded and survives restarts. Despawned items go to Owner-recoverable storage
  (`/wilds admin graves restore`), never deleted.
- New settings: `graves.owner-only-seconds`, `graves.despawn-loaded-seconds`, `graves.pvp-window-seconds`
  (code defaults 300 / 600 / 10). `graves.expire-hours` is no longer used.

No data migration: existing graves start their loaded-time count at 0.
