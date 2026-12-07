# Permissions

All nodes are declared in `plugin.yml`. None are `op`-by-default, none use wildcards. Use LuckPerms (or any permission plugin) to deny individual nodes; denying a child works even though `ccsocial.use` grants them.

| Node | Default | Grants |
| --- | --- | --- |
| `ccsocial.use` | **true** | Everything players need; parent of the five nodes below. `/social`, menus, help. |
| `ccsocial.friends` | via `ccsocial.use` | `/friend`, `/friends`, friend menus |
| `ccsocial.party` | via `ccsocial.use` | `/party` and party menus |
| `ccsocial.party.chat` | via `ccsocial.use` | `/pc` |
| `ccsocial.profile` | via `ccsocial.use` | `/profile`, player search |
| `ccsocial.block` | via `ccsocial.use` | block / unblock |
| `ccsocial.admin` | **false** | `/social admin` (read-only diagnostics + reload). **Also** requires: a verified session AND the player's UUID listed in `admin.owner-uuids`. The console is always allowed. |

Notes

* The permission alone never opens `/social admin`; a mistakenly granted `*` or `ccsocial.*` cannot expose diagnostics to unpinned players.
* Social relationships grant **no** permissions anywhere. CCSocial changes no permission data, no groups, no OP status, and installs no command blockers.
* Unverified players (not logged in, spoofed UUID) are refused by every command before permission checks matter.
