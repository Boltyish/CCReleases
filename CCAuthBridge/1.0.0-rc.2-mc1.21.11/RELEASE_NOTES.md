# CCAuthBridge 1.0.0-rc.2 (Bedrock crossplay and automatic sign-in)

**Replaced by 1.0.0-rc.3, where everybody logs in with a password. Do not install this one.**

Release candidate. Tested on an isolated copy of the server, **not yet with a real Xbox account or a real phone, Windows or console client**.

- **Bedrock players** join with their Xbox account and are signed in automatically. No `/register`, no `/login`.
- **New Java players with a paid account** are signed in automatically from the first visit.
- **Java players who already have a password here** link their account once: `/login` as usual, click **[Link now]**, join again. From then on it is automatic. The offer only appears if the name belongs to a paid account. Without this step the password keeps working as before.
- **Eaglercraft** stays exactly as it is, with `/register` and `/login`.
- Nobody loses anything: UUIDs, items, homes, hearts, ranks and islands stay where they are. Nothing is migrated.
- Bedrock names start with a dot (`.Xbox_Kid`), so they can never collide with a Java or Eaglercraft name.

Replaces rc.1, which was never installed. New in rc.2: the [Link now] offer.

## For the server

One jar for both sides: `plugins/` on the Velocity proxy and `plugins/` on the Paper server.

- **Needs on the proxy:** Velocity 4.x on Java 25 (tested: 4.4.1). The current Geyser does not run on Velocity 3.5.1 with Java 21. The Paper server stays on 1.21.11 and Java 21. EaglerXServer, Geyser-Velocity 2.12.2-b1352, floodgate-velocity 2.2.5-b143.
- **Needs on the Paper server:** plsjstlogin and BungeeGuard, as before. No Floodgate and no Geyser there.
- **Third-party downloads** (not included here; compare the SHA-256):
  - Geyser-Velocity: https://download.geysermc.org/v2/projects/geyser/versions/2.12.2/builds/1352/downloads/velocity
    `6d1a5c600244cda29f890b92e6cb6fe69be9a85246cab1afd371bc5dbeb00e76`
  - floodgate-velocity: https://download.geysermc.org/v2/projects/floodgate/versions/2.2.5/builds/143/downloads/velocity
    `6f07bb5e0c7ba31c91cc24e7bbf83b1b6b48105fd23ac54f7b5190edd7720113`
- **Port 8141 needs TCP and UDP.** Bedrock 26.60 and newer opens the connection over TCP and plays over UDP.
- `proxy-config/` holds the tested settings. Put the Floodgate file in place **before** Floodgate starts for the first time, so that account linking is off from the start.
- The proxy writes `plugins/ccauthbridge/public.key` at its first start. Its content goes into `proxy-public-key` in `plugins/CCAuthBridge/config.yml` on the Paper server, and `server-name` is this server's name in `velocity.toml`. Until both are set, Java and Eaglercraft sign in with a password as before and Bedrock players are refused.
- **Secret, never share:** `plugins/ccauthbridge/signing.key` and `plugins/floodgate/key.pem` on the proxy.
- **Other settings that Bedrock names need:** CCTitles and CCSocial `identity.require-offline-uuid-match: false`, LuckPerms `allow-invalid-usernames: true`. Use CCOneBlock 1.1.1 and CCResourcePack 1.2.4 together with this release.
- **Commands:** `/premium` (link a paid account to the existing password account), `/ccauth status`, `/ccauth who <player>`, `/ccauth unlink <player>`, `/ccauth resync`.
- Bedrock and Java accounts are **not** linked with each other; that stays off.
- **Changed:** an unverified player can no longer register a new name that belongs to a paid Java account. Existing accounts are not affected.
- **Rollback:** remove CCAuthBridge from both servers and Geyser and Floodgate from the proxy, then restart. Java and Eaglercraft sign in with their passwords again, with the same UUIDs. Accounts first created by an automatic sign-in have no password yet, so whoever registers such a name first gets it: keep `plugins/CCAuthBridge/links.tsv` and set passwords for the names marked `new` before opening the server.
- **Tested:** 13 automated tests; on staging with the server's plugins and Paper 1.21.11 builds 132 and 133: Java, Bedrock and Eaglercraft sign-in, reconnects, name collisions, linking step by step, forged and replayed identities, connections past the proxy, the state before the key is set, an outage of the Microsoft services, restart, rollback, 13 players of all three editions at once at 20 TPS. Reproducible build (two clean builds, identical SHA-256).
- **Not tested:** a real Xbox sign-in, real Bedrock devices, consoles, Bedrock skins, port 8141 from the internet.
