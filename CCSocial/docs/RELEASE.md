# Releasing CCSocial

**Nothing in this tree publishes, tags, merges or deploys.** The repository that holds releases (`Boltyish/CCReleases`) stores each release on `main` as `<Plugin>/<version>/<Plugin>-<version>.jar` plus a `.sha256` file (and an API jar). Putting files on `main` needs the owner's approval; this development branch (`dev/ccsocial`) never contains jars.

## Build the artifacts

```bash
cd CCSocial
mvn -B -ntp verify
sha256sum ccsocial-plugin/target/CCSocial-1.0.0-rc.1.jar > CCSocial-1.0.0-rc.1.jar.sha256
sha256sum ccsocial-api/target/CCSocial-API-1.0.0-rc.1.jar > CCSocial-API-1.0.0-rc.1.jar.sha256
```

Builds are reproducible: two consecutive builds from a clean tree produce identical hashes (`project.build.outputTimestamp` is pinned; bump it per release).

## Publish (after approval)

Following the existing layout (`CCTitles/1.0.2/CCTitles-1.0.2.jar`, `.jar.sha256`):

```
CCSocial/1.0.0-rc.1/CCSocial-1.0.0-rc.1.jar
CCSocial/1.0.0-rc.1/CCSocial-1.0.0-rc.1.jar.sha256
CCSocial/1.0.0-rc.1/CCSocial-API-1.0.0-rc.1.jar
CCSocial/1.0.0-rc.1/CCSocial-API-1.0.0-rc.1.jar.sha256
```

Note: in `CCReleases/main` the `CCSocial/` directory name is also used by this development tree (`CCSocial/pom.xml`, sources). When the owner approves publishing, either move development to its own repository first (the tree is self-contained for that purpose) or publish the artifacts under a differently named release directory to avoid mixing sources and releases.

Release candidates are named `-rc.N`. Promote to `1.0.0` only after the real-server checklist in docs/TESTING.md passes.

## Install / rollback

See README.md. Rollback = stop server, remove the jar, start; data stays in `plugins/CCSocial/` and is untouched by older/other versions (a database from a *newer* CCSocial is refused, not downgraded).
