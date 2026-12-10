# CCWilds 1.0.2

Patch for 1.0.0/1.0.1 (includes all of 1.0.1). Paper 1.16.5 (b794), Java 17.

- No manual region approval: structures can appear anywhere in the bound survival worlds, but only in chunks
  CCWilds saw being generated for the first time and that no player has edited. Previously generated chunks are
  never changed. DISABLED regions act as Owner exclusion zones; `generation.require-approved-regions: true`
  restores the old behaviour.
- Pre-generator support (Chunky): fresh chunks of a structure footprint that are already loaded are kept loaded
  briefly (at most `max-held-chunks`, at most `max-hold-seconds`) so the whole footprint exists before placement.
  CCWilds still never loads or generates chunks itself.
- `wilds admin owner check <player>` explains each Owner gate condition; denied admin attempts are audited.

No data migration. Settings and the database carry over.
