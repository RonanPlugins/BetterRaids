# Commands

## Standalone raid commands

Use `/raid help` for the in-game reference. The player commands require `betterraids.raid.use` (op by default), and administrative commands require `betterraids.raid.admin` (op by default).

| Command | Description |
| --- | --- |
| `/raid start` | Declare a raid against the nearest eligible enemy claim while alive in survival or adventure mode. Stand in a suitable accessible location outside claims and within the configured start distance; this becomes the fixed capture point. |
| `/raid invite <player>` | Attacking leader: invite an online player during preparation. Invitations occupy team slots. |
| `/raid accept` | Accept your pending attacker invitation. The plugin verifies role, cooldown, and capacity again. |
| `/raid decline` | Decline your pending invitation. |
| `/raid defend <id>` | Enroll as a verified owner or member of the raid's target claim. Known online owners receive the raid ID in the declaration announcement. |
| `/raid status` | See your raid's ID, target, phase, remaining time, team counts, objective point coordinates, mode instructions and objective progress; personal death count/remaining lives when limited lives are enabled. |
| `/raid leave` | Leave your team. The leader leaving ends the raid. A departed attacker's original cooldown reservation continues. |
| `/raid surrender` | Attacking leader or enrolled verified claim owner: surrender the raid. If active, the opposing side wins. |
| `/raid history [page]` | View your own recorded raid outcomes (10 per page, newest first; requires history enabled). |
| `/raid admin list` | List current raids and IDs, including status. |
| `/raid admin history [page]` | View all recorded raid outcomes (10 per page, newest first; requires history enabled). |
| `/raid admin cancel <id>` | Cancel a raid without declaring a winner. |
| `/raid reload` | Reload config, language, claim provider, and integration; ends existing raids without a winner. |

Tab completion is permission-aware; attacker-name completion uses server player completion, and raid IDs are available for administrative cancellation. `/raid defend` uses the actual ID shared in the declaration announcement. Players can view their own raid status and recorded history, but cannot use admin operations or see other players' history independently without the admin permission. History pages default to page 1 and do not expose capture coordinates.

### Example session

A player stands near a claim, declares a raid, and optionally invites a teammate:

```
/raid start
/raid invite Alex
```

Alex accepts via `/raid accept`. The claim owner and members may use the ID shared in the declaration to join the defense:

```
/raid defend <id>
```

When the preparation timer ends, contenders can advance or pause the objective by occupying the point. If the server has enabled optional raid combat or limited lives, participants must also follow those active-zone rules. Each team can follow the objective in its boss bar on supported servers or with `/raid status`. See [Raid mechanics](Raid-Mechanics).

## Optional BetterRTP commands

| Command | Description |
| --- | --- |
| `/rtp near` | Random teleport near another eligible player. |
| `/rtp near view` | Reopen the current successful Near session's nearby player inventory menu. |
| `/rtp near view <token>` | Open a specific authorized read-only inventory snapshot. |
| `/rtp base` | Random teleport outside another player's nearby eligible claim. |
| `/rtp reload` | BetterRTP's existing reload, including the optional BetterRaids integration when installed. |

Availability also depends on the integration, enabled configuration sections, and Core permissions. See [BetterRTP integration](BetterRTP-Integration) and [Permissions](Permissions).
