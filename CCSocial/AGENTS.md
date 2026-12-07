# CCSocial - developer notes

Read README.md first, then docs/ARCHITECTURE.md.

## Ground rules

1. Stay self-contained inside `CCSocial/` (this tree is meant to move to its own repository later).
2. Never touch other plugins' repositories, live server config or the live server without the owner's explicit approval.
3. Never commit compiled binaries, databases, credentials or player data. Release jars are published only through the owner-approved release workflow (docs/RELEASE.md).
4. Friendship and party membership are never permissions. Never expose IPs, vanish state, locations, who blocked whom, or another player's private settings.
5. Do not claim a test that was not run. Label automated, mock-server and real-client verification separately (docs/TESTING.md).

## Build and test

```bash
mvn -B -ntp verify
mvn -B -ntp -q -pl ccsocial-plugin -am test -Dtest=ServiceIT     # one class
```

Never use `mvn install` (it breaks reactor resolution of the parent pom in this environment). Tests named `*Test` and `*IT` both run.

## Code map

* `ccsocial-api` - public contract (`cc.social.api`), keep it small and additive. API_VERSION changes only for breaking changes.
* `ccsocial-plugin`
  * `storage/` all SQL (`Store`), schema migrations (`Schema`), backups, corruption recovery, async writer (`Db`)
  * `model/` immutable data + `PrivacyRules` (the single privacy decision point)
  * `core/` `SocialService` (state, caches, events), `Parties` (main-thread only), `Notifier`, `Presence`, `ProfileRegistry`, `ApiImpl`
  * `platform/` reflective adapters for optional plugins; **never add a compile-time dependency on them**
  * `gui/` menus; every click is cancelled by `MenuListener`
  * `command/` executors and tab completion
* Schema changes: append a `Schema.Migration`, bump `Schema.VERSION`, add a migration test, never edit an old migration.

## Test harness notes

MockBukkit 1.5.2 cannot fire `PlayerJoinEvent` against this Paper API build and does not model book meta, attribute modifiers or unknown metadata keys. `it/Harness` registers players directly and works around these. Disable the plugin before `MockBukkit.unmock()` or the scheduler waits forever.
