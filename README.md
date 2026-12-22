# BetterRaids

A free, standalone Minecraft plugin foundation for raid mechanics with optional BetterRTP integration. This initial extraction preserves the Near, Base and nearby-inventory functionality from [BetterRTP PR #290](https://github.com/RonanPlugins/BetterRTP/pull/290). It also provides the first standalone, non-destructive timed raid lifecycle.

## Installation and current scope

- Install `BetterRaids` in your server's `plugins/` directory along with one supported claim plugin. Configure the primary claim provider before restarting the server. BetterRTP is optional.
- Install BetterRTP **3.7.6** (or a compatible newer version) to enable the existing `/rtp near` and `/rtp base` integrations, including the optional inventory menu. BetterRTP Addons is not required.
- In standalone mode, use the independent `/raid` commands below. No random teleport engine is duplicated.
- Exactly one primary claim provider is required. BetterRaids handles target discovery only through that provider; it never automatically selects a different installed plugin.
- If moving from the experimental BetterRTPRaids module, stop the server, remove its old JAR, and copy its configuration/language files into `plugins/BetterRaids/`. The existing `betterrtp.raids.*` permissions are unchanged. Do not run both plugins together.
- Restart the server after installing or removing BetterRTP or a claim plugin; hot-loading/unloading plugins is not supported.

## Primary claim provider

In `plugins/BetterRaids/config.yml`, enable exactly one of these five providers. For example, a Towny server would use:

```yaml
ProtectionPlugins:
  BetterClaims: false
  Towny: true
  GriefPrevention: false
  GriefDefender: false
  WorldGuard: false
```

All five default to `false` so the administrator must explicitly choose the provider. BetterRaids disables itself before registering commands if none or more than one is enabled, a selection is not a boolean, or the selected plugin is missing or disabled. Fix the configuration and restart the server. Existing configurations from the experimental module must add this section. Other installed protection plugins can continue to protect their own territory, but BetterRaids does not discover raid targets through them. There is no automatic fallback or merging of claim data.

If BetterRTP is installed, the optional `/rtp reload` command revalidates this selection, clears pending searches and reloads the integration. An invalid selection disables BetterRaids until the next restart. BetterRTP's independent `Settings.Respect` settings still govern destination protection checks; `/rtp base` requires an active, respected Core hook for the selected primary provider. The current pinned BetterRTP 3.7.6 release still has a legacy Pueblos hook, not a BetterClaims hook. Modern BetterClaims can be selected and discovered by the standalone foundation, but Base requests using it are refused until a compatible Core hook exists. Near remains unchanged. 

## Build

Build with Maven and JDK 17. BetterRTP is a **provided compile-time dependency**, not bundled in BetterRaids. Install the official pinned release into the local Maven repository once:

```sh
curl --fail --location --output BetterRTP-3.7.6.jar https://github.com/RonanPlugins/BetterRTP/releases/download/v3.7.6/BetterRTP-3.7.6.jar
echo 'ed47fc813e4f6b5f4ea665f6ff36155e1421495e7e47981244b88b8b25dcac94  BetterRTP-3.7.6.jar' | sha256sum --check
mvn install:install-file -Dfile=BetterRTP-3.7.6.jar -DgroupId=me.SuperRonanCraft -DartifactId=BetterRTP -Dversion=3.7.6 -Dpackaging=jar -DgeneratePom=true
mvn clean verify
```

The build produces `target/BetterRaids-0.1.0-SNAPSHOT.jar` (Java 8 bytecode). GitHub Actions builds and uploads the JAR for CI review without creating a release. Claim API compatibility and live-server compatibility depend on the installed server and plugin versions.

## Standalone raids (first gameplay foundation)

Start a timed raid near the boundary of a player-owned enemy claim. BetterRaids creates a preparation phase, an attacking team, a defending team and an active phase, independent of BetterRTP. **This is non-destructive:** it does not override any protection flags, allow PvP or block/container access, teleport combatants, determine a winner, grant loot or modify claims. Those mechanics are intended for later updates.

| Command | Usage |
| --- | --- |
| `/raid start` | Declare a raid against the nearest eligible claim. Stand outside its footprint and within the configured distance. Equally near claims are rejected rather than selected arbitrarily. |
| `/raid invite <player>` | The attacking leader invites an online player during preparation. Pending invites occupy team slots. |
| `/raid accept`, `/raid decline` | Respond to your pending invitation. Acceptance checks eligibility and cooldown again. |
| `/raid defend <id>` | Join as a verified owner or member of the target claim. Online known owners receive the raid ID when it is declared. |
| `/raid status` | Display your raid ID, target, phase, remaining seconds and team sizes. |
| `/raid leave` | Leave the team. The attacking leader leaving ends the raid. |
| `/raid surrender` | End the raid as its attacking leader or an enrolled, verified claim owner. No rewards or winner are recorded. |
| `/raid admin list` | List current sessions and their IDs. |
| `/raid admin cancel <id>` | End a session during either phase. |
| `/raid reload` | Reload configuration and language. Ends existing raid sessions and revalidates the primary provider. |

Grant `betterraids.raid.use` to players allowed to participate, and `betterraids.raid.admin` to trusted administrators. Both default to operators. Command and message handling uses standard Bukkit and the modern global/entity schedulers on Paper/Folia without relying on BetterRTP.

```yaml
Raids:
  Enabled: true
  PreparationTime: 60
  Duration: 900
  MaxAttackers: 5
  Cooldown: 3600
  ShieldDuration: 86400
  StartDistance: 64
  RequireOnlineDefenders: true
  Blacklist:
    - 'WorldGuard:spawn'
```

All times are seconds; StartDistance is measured horizontally in blocks (1–256). Preparation takes 1–3600 seconds; the active phase takes 1–86400 seconds. MaxAttackers includes the leader (1–50). Cooldown and ShieldDuration are 0–2592000 seconds; zero disables the respective post-raid restriction. The cooldown is per attacker across all worlds; the shield is per provider/world/claim ID. The raid blacklist is separate from Base.Blacklist and uses the same identifiers.

The selected provider must identify the target as player-owned, with known owners, and classify an attacker as an outsider. Unknown memberships are rejected. Declaration requires an explicit known owner online by default; activation also accepts an online, enrolled and verified member. This is not a complete claim roster or an online/vanish protection system. Disconnects do not automatically end a session. The declaration location is a snapshot, not a requirement to remain there. Claim ownership/boundary and attacker eligibility are rechecked at activation; the leader/target are periodically verified thereafter. If the target disappears, becomes unverified, or the primary provider fails, the session ends without bypassing protection. Other installed claim plugins remain independent.

Cooldown reservations begin when an attacker joins and end after the session plus the configured cooldown. A shield is reserved when the raid becomes active, not when it is declared. Ending a session normally starts the configured post-raid deadlines immediately; attackers who leave early retain their original cooldown reservation. Deadlines are stored locally in `raid-state.properties` using atomic replacement. Clean shutdown/reload ends sessions rather than resuming them. After an unexpected shutdown, the conservative reserved deadlines remain (up to the original scheduled end plus the configured restriction). Storage failure disables the raid engine instead of silently resetting restrictions. Fix the storage problem and use `/raid reload`. Do not edit the ledger while the server is running. This is not cross-server synchronization.

The remaining sections document optional BetterRTP integration.

## Near

`/rtp near` selects another eligible online player in your current world at random and requests a random location in a circle around their position. Unless optional inventory viewing is enabled, it does not reveal their name; it never reveals exact target coordinates, and the target's position is snapped at selection time (not tracked during delay/search).

```yaml
Language-File: en.yml

Near:
  Enabled: true
  MinRadius: 100
  MaxRadius: 500
  InventoryView:
    Enabled: false
    Duration: 60
```

Distances are horizontal blocks; require `1 <= MinRadius < MaxRadius <= 30000000`. Invalid bounds disable the command with a warning. Other worlds, spectators, Bukkit-hidden players, players with true `vanished` metadata and exempt players are excluded. Vanish plugins that do not expose Bukkit visibility or metadata can grant the exempt permission. With no eligible players the request stops without starting RTP. Players cannot supply a target or custom radius in the teleport command; help and root tab completion follow BetterRTP's existing permission checks. The command is registered only while enabled.

| Permission | Default | Purpose |
| --- | --- | --- |
| `betterrtp.raids.near` | op | Use `/rtp near` (also requires normal BetterRTP use and destination-world permissions). |
| `betterrtp.raids.near.exempt` | false | Never be selected by Near, including inventory access. |
| `betterrtp.raids.near.view` | op | Open the player menu or an authorized inventory token after Near (also requires normal Near permission). |

The selection uses temporary circular bounds via Core's existing request API. It keeps the request in the target's actual world rather than remapping coordinates into a configured override world. Normal world/permission-group configuration, cooldown, limits, economy, hunger, delay, effects, biome filters, border, unsafe-block and enabled protection checks still apply. No special permission bypasses or persistent config edits are used. This may find an unclaimed location near a protected player; it does not bypass protection to enter a claim. If Core cannot find a safe location in the chosen bounds it returns the normal failure message. Near does not retry with a different target after Core starts a request.

Customize `plugins/BetterRaids/lang/en.yml` or set `Language-File` to a custom YAML file in its lang directory. `/rtp reload` reloads these settings and messages. The Core prefix and its normal RTP messages are reused.

Folia uses the Core scheduler: target checks and coordinates are read on the target's owning region, requester visibility and RTP dispatch on the requester's owning region. Outstanding target searches are cancelled on reload, disable or requester disconnect.

## Optional inventory viewing

Enable `Near.InventoryView.Enabled` and give players `betterrtp.raids.near.view`. Ordinary Near still works without this permission or with the option disabled. `Duration` is 1–3600 seconds, default 60, measured from the confirmed successful Near teleport. No permissions are granted to EssentialsX or any other inventory command.

After a successful Near RTP, BetterRaids checks online players within `Near.MaxRadius` horizontal blocks of the actual landing location (including other eligible nearby players, not just the originally selected player). Self, other worlds, spectators, hidden/vanished and exempt players are excluded. After discovery completes, a four-row chest menu opens automatically. The first three rows show up to 27 eligible players, sorted by name, as named player heads (a named fallback icon if a skin cannot be resolved). The last row has previous/next arrows and a page indicator. Click a player to view their inventory. No tokens or commands are broadcast in chat; each target still gets a private requester-bound token. An empty menu indicates that no eligible targets were found.

```
/rtp near view
/rtp near view <token>
```

The first command reopens the player menu; the second opens a particular authorized inventory directly. Tab completion suggests only the requester's active tokens. Each token belongs to one target and one successful Near session; other players cannot use it, even if they see it in chat or logs. Later ordinary or failed RTPs do not grant access. A successful new Near replaces the old session. Access expires, and any open snapshot is closed on timeout, requester disconnect, reload or BetterRaids disable. Target disconnect invalidates that target's token; an already-open copy contains only the earlier snapshot. On each open, recheck viewer permissions/world, target online/world/exemption/vanish and Bukkit visibility; the recorded target need not remain within range. Moving worlds prevents reopening a token from the old world.

The inventory is a fresh **read-only snapshot** on each open, not the live PlayerInventory. The five-row chest shows helmet, chestplate, leggings, boots and offhand in the first row, the 27 main storage slots in the next three rows, and the nine hotbar slots in the last row. A back arrow at the end of the first row returns to the originating player page. Pre-offhand versions leave that slot blank. Menu titles, button names, player labels and hints are configurable in the language file. Locked clicks and drags include the player's own inventory, hotbar swaps, shift clicks and creative cloning. No live item references, no persistent permissions, no EssentialsX or other dependency. On Folia the snapshot is taken on the target owner, then displayed on the viewer owner. The safety listener remains registered through Core until delayed inventory closes finish on BetterRaids shutdown. Like Folia itself, hot-unloading Core is not supported.

## Base

`/rtp base` selects another player's eligible claim in your current world, then teleports to a random safe location **outside** that claim. Claim owners do not need to be online; this feature does not grant inventory viewing.

```yaml
Base:
  Enabled: true
  SearchRadius: 5000
  MinDistance: 10
  MaxDistance: 50
  Blacklist: []
```

| Setting | Description |
| --- | --- |
| `SearchRadius` | Horizontal search radius, centered on the player's position when the command starts. Both the selected claim footprint and the final landing region must be within this search radius (a claim may intersect it rather than be entirely inside). |
| `MinDistance` / `MaxDistance` | Horizontal distance from the selected claim's boundary, outside the claim. Require `MinDistance >= 0` and `MaxDistance >= MinDistance + 5` to allow a small landing region; distances cannot exceed 30,000,000. |
| `Blacklist` | Case-insensitive `provider:claim` identifiers (see provider table below). Applies across worlds. |

```yaml
Base:
  Enabled: true
  SearchRadius: 3000
  MinDistance: 20
  MaxDistance: 75
  Blacklist:
    - 'WorldGuard:spawn'
    - 'WorldGuard:market'
```

Use `betterrtp.raids.base` (default: op) in addition to normal BetterRTP use and destination-world permissions. The command joins Core help, tab completion and reload independently of Near. If no eligible supported provider/claim or landing area is found, no RTP starts.

### Claim providers

Base discovers targets through the single provider selected in `ProtectionPlugins`:

| Primary provider | Territory | Blacklist identifier after `provider:` |
| --- | --- | --- |
| `BetterClaims` | Main claim rectangle | Claim name or numeric ID |
| `Towny` | Town (union of town blocks in the current world) | Town name or UUID |
| `GriefPrevention` | Player claim rectangle | Numeric claim ID |
| `GriefDefender` | Top-level player claim rectangle | Claim UUID |
| `WorldGuard` | Player-owned cuboids and polygons | Region ID |

Examples: `GriefPrevention:42`, `BetterClaims:MyClaim`, `WorldGuard:spawn`. The blacklist applies only to the selected provider; update any old `Pueblos:` identifiers to `BetterClaims:` when migrating to modern BetterClaims.

Claim selection excludes the requester’s own territories and explicitly trusted/member territories when the provider exposes that information. Admin, wilderness, ruined and ownerless claims are excluded where identifiable through the API. WorldGuard group-based domains, GriefPrevention group/public trusts and GriefDefender group trusts are skipped conservatively. A plugin may not distinguish an ordinary player-owned region created by an administrator from any other player claim: use the blacklist for such protected targets. No owner online check is made.

The discovery adapters use public API methods on the installed plugin. API differences or failures are logged and the search stops without a target, rather than guessing a footprint or using a different provider. BetterClaims discovery reads the current claim API under its shared state lock. Runtime compatibility still depends on the installed provider version. A claim-provider adapter does not imply that its upstream plugin supports Folia. The five integrations are a claim-discovery foundation, not a promise of identical capabilities for future raid mechanics. See [the claim integration architecture](docs/claims.md) for the internal provider contract and extension guidance.

### Destination guarantees

Provider data is snapshotted on the global scheduler, then read-only geometry is evaluated off-thread. Randomly select an eligible territory rather than weighting the lottery by claim area. Choose a small circular landing patch near its boundary whose **entire** horizontal footprint lies outside that territory, respects the minimum/maximum distance and is within the original player-centered search radius. WorldGuard polygon distances use horizontal block-center geometry with a conservative safety margin; Towny uses the union of its claimed town-block footprints; the other three use claim rectangles. Towny snapshots the full footprint in the queried world for nearby towns, but only nearby edges are examined during landing selection. The bounded search can fail rather than expanding the configured radius.

The existing one-off RTP options API passes only that patch to Core, even for retries or Core event-based in-bounds location changes. No global config change, claim bypass, named-location routing, or custom teleport engine is needed. Core handles actual world border clipping, terrain, biomes, Y range, **all enabled protection plugins**, ordinary economy, delay, cooldown and limits. Claim ownership and geometry are discovery-time snapshots; Core still checks the live destination for protections. If Core cannot find a safe block within the selected patch, the ordinary RTP failure is returned rather than silently teleporting elsewhere.

No inside-claim mode is provided.
