# CCAuthBridge 1.0.0-rc.3 (Bedrock crossplay with a password for everybody)

Release candidate. Tested on an isolated copy of the server, **not yet with a real Xbox account or a real phone, Windows or console client**. Replaces rc.2; do not use rc.2 on the proxy any more.

- **Everybody registers and logs in** with `/register` and `/login`: Java, Bedrock and Eaglercraft. Nobody is signed in automatically any more.
- **Microsoft and Xbox accounts are checked on top of the password.** The first time a verified player registers or logs in, the name is tied to that account. Another Microsoft or Xbox account cannot use it, not even with the right password.
- **Reconnect within five minutes:** Java and Bedrock players whose account was verified both times do not type the password again if they left less than five minutes ago. Eaglercraft has nothing that proves who is coming back, so it always asks. A kick, a changed or removed password and a server restart end it.
- **A name with progress but without a password is locked** until the staff opens it.
- Existing accounts, passwords, UUIDs, items, islands, ranks and progress stay as they are. Nothing is migrated.
- Bedrock names start with a dot (`.Xbox_Kid`), so they can never collide with a Java or Eaglercraft name. The two are separate accounts with separate passwords.
- Java players with an existing account and a paid name can tie the two together: `/login`, click **[Link now]**, join again and enter the password once more.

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
- `proxy-config/` holds the tested settings (unchanged from rc.2). Put the Floodgate file in place **before** Floodgate starts for the first time, so that account linking is off from the start.
- The proxy writes `plugins/ccauthbridge/public.key` at its first start. Its content goes into `proxy-public-key` in `plugins/CCAuthBridge/config.yml` on the Paper server, and `server-name` is this server's name in `velocity.toml`. Until both are set, Java and Eaglercraft log in with the password and Bedrock players are refused.
- **Secret, never share:** `plugins/ccauthbridge/signing.key` and `plugins/floodgate/key.pem` on the proxy.
- **New setting:** `reconnect-minutes: 5` in `plugins/CCAuthBridge/config.yml`. `0` always asks for the password.
- **Other settings that Bedrock names need:** CCTitles and CCSocial `identity.require-offline-uuid-match: false`, LuckPerms `allow-invalid-usernames: true`. Use CCOneBlock 1.1.1 and CCResourcePack 1.2.4 together with this release.
- **Locked names,** from the console: `ccauth audit` lists them. For the owner: `register <name> <new password>`, and the player changes it with `/changepassword`. If nothing under the name matters: `ccauth open <name>`.
- **A Bedrock player took over an old gamertag** that somebody else registered here: `ccauth unlink <.name>` and remove the old password. Progress belongs to the Xbox account, so nobody gets the other one's things.
- **Other commands:** `/premium`, `/ccauth status`, `/ccauth who <player>`, `/ccauth resync`.
- Bedrock and Java accounts are **not** linked with each other; that stays off.
- **Rollback:** remove CCAuthBridge from both servers and Geyser and Floodgate from the proxy, then restart. Everybody has a password, so Java and Eaglercraft log in as before, with the same UUIDs. Set passwords for the names in `ccauth audit` first, because their lock goes with the plugin.
- **Tested:** 16 automated tests, one of them over every combination of account, name, UUID and login state; on staging with the server's plugins on Paper 1.21.11 build 133: existing accounts (UUID, inventory, ender chest, levels, money, permission, island), new registrations, name collisions between all three editions, renamed and reused gamertags, reconnects, forged and replayed proofs, connections past the proxy, leaving during the password check, chat certificates, restart, the state before the key is set. Reproducible build (two clean builds, identical SHA-256).
- **Not tested:** a real Xbox sign-in, real Bedrock devices, consoles, Bedrock skins, port 8141 from the internet.
