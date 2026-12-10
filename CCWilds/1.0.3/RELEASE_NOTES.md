# CCWilds 1.0.3

Patch for 1.0.2. Paper 1.16.5 (b794), Java 17.

- Natural structures now stay inside each world's border: the whole footprint plus a 16-block margin must fit,
  checked when a spot is chosen and again during placement. Footprints are never cut by a later border change.
- `wilds admin gen status` shows the border rule and how many spots it refused.

No data migration. Settings and the database carry over.
