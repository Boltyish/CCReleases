# CCSMPControl 2.3.0 (Paper 1.21.11, Java 21)

New: text moderation.

- Slurs are stopped in chat, private messages, signs, anvils, books and on name tags, also when they are disguised. Ordinary swearing is not touched.
- Existing item names, signs, named blocks and mobs are corrected when they come into use. Only the name or the line goes; the item, its enchantments and everything else stay.
- Repeated violations: first blocked, then a warning, then mutes that get longer. Old content never counts against anybody.
- Owner Control Center > Text Moderation: switches, own words, exceptions, incidents, players, false alarms with undo.

Install: replace the 2.2.0 jar and restart. The database is upgraded by itself after a backup (migration M009). No config change is needed.
Roll back: put the 2.2.0 jar back and restart. The two new tables are ignored by 2.2.0.

Tested on a local copy of the live server (real Paper 1.21.11) and with 205 automatic tests. Not tested: a real Bedrock client, bundles, item frames.
