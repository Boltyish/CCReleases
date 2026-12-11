# CCWilds 1.0.5

Owner item command. Paper 1.16.5 (b794), Java 17.

- `/wilds admin give <player> <item> [amount] [enchant level]...` for the console and verified Owners.
  Example: `/wilds admin give Bolty mace 1 density 4 wind_burst 1`.
- Works with every registered CCWilds item, including future ones: mace, wind_charge, heavy_core,
  breeze_rod, trial_key, ominous_trial_key, enchanted_tome (needs an enchantment).
- Real production items in Survival (no TEST mode). Trial keys get a fresh unique ID each.
- All or nothing: if the items don't fit, nothing is given and nothing is dropped.
- The target must be online in a CCWilds world.
- Every grant and refusal is written to the audit log.
- Tab completion for players, items, amounts, enchantments and levels.

No config or data changes.
