# CCWilds 1.0.6

Owner structure locator. Paper 1.16.5 (b794), Java 17.

- `/wilds admin locate <structure|nearest> [overworld|nether|end]` for the console and verified Owners.
- Reports coordinates, world and distance (distance when the Owner is standing in a CCWilds world).
- Covers every registered structure type in all three dimensions, including future ones.
- Only completed production structures: TEST, forced, failed, quarantined and rolled-back ones are excluded.
- Reads CCWilds' own records only: it never loads or generates chunks.
- Hidden from everyone who is not a listed Owner (no suggestions, no denial text; refusals are still audited).
- Lookups are audited (`structure.locate`).

No config or data changes. Includes 1.0.5 (`/wilds admin give`).
