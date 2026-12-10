# CCWilds 1.0.1

Patch for 1.0.0. Paper 1.16.5 (b794), Java 17.

- Nether structures now find valid floors much more often. The probe tries several stacked cavern floors, allows a few open spots (builders lay foundations), and still refuses lava.
- Structure blueprints are built on a worker thread. The worst main-thread tick from generation fell from about 100 ms to about 13 ms on a real Paper test server.
- New test-world-only command `wilds admin test probe <type>`.
- `wilds admin gen list` now shows each structure's world.

No data migration. Settings and the database carry over from 1.0.0.
