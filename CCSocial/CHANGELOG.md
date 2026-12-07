# Changelog

## 1.0.0-rc.1 (release candidate)

First complete build of CCSocial. Release candidate because it has **not been run on a real Paper 1.16.5 server or with a real client** (see docs/TESTING.md).

* Friends: requests, accept/decline/cancel, expiry, favorites, remove, filters, pagination, limits.
* Parties: invitations, capacity, leader transfer, reconnect grace, party chat (moderation-gated; **disabled by default** until CCSMPControl provides its mute integration).
* Profiles with provider sections; privacy settings menu; blocking.
* Rate-limited, de-duplicated, clickable notifications with typed-command fallback.
* Public API v1 (ServicesManager), nine Bukkit events, profile + chat-moderation extension points.
* SQLite storage: single async writer, versioned idempotent migrations, backups, corruption recovery.
* CCTitles (read-only), EssentialsX, CCSMPControl and CCUpdates integrations, all optional.
* Admin diagnostics command; 160 automated tests.
