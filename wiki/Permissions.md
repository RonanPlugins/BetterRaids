# Permissions

The plugin uses Bukkit permission checks; use your existing permissions plugin to assign access.

| Permission | Default | Purpose |
| --- | --- | --- |
| `betterraids.raid.use` | op | Start, join, defend and manage your own raid participation; required for objective capture credit and viewing your own recorded raid history. |
| `betterraids.raid.admin` | op | List and cancel any active raid, view all recorded raid history and reload BetterRaids. |
| `betterrtp.raids.near` | op | Use /rtp near. |
| `betterrtp.raids.near.view` | op | Open authorized nearby player inventory snapshots following successful Near. |
| `betterrtp.raids.near.exempt` | false | Never selected as a Near target or as a nearby inventory scouting target. |
| `betterrtp.raids.base` | op | Use /rtp base. |

An `op` default grants the permission automatically to server operators, not to ordinary players. The two standalone permissions are independent; give trusted administrators the admin permission, and grant the use permission to groups intended to participate. A player on the attacking or defending team still needs to satisfy the normal eligibility and objective occupancy rules. A permission does not grant ownership or membership in a claim.

The optional BetterRTP permissions additionally require the relevant BetterRTP command and destination-world permissions. Enabling the inventory permission does not grant a generic invsee command or bypass any other plugin's permissions; the scouting session must be authorized by a successful Near teleport.

Example using LuckPerms (substitute your player group names):

```
/lp group raider permission set betterraids.raid.use true
/lp group admin permission set betterraids.raid.admin true
```

Optional BetterRTP access:

```
/lp group raider permission set betterrtp.raids.near true
/lp group raider permission set betterrtp.raids.base true
/lp group scout permission set betterrtp.raids.near.view true
```

Granting additional permissions from Core is necessary where appropriate. None of these permissions grants PvP, building, inventory modification, or bypass privileges.
