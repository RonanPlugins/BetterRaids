# BetterRaids

A free, standalone Minecraft plugin for non-destructive, objective-based claim raids with optional BetterRTP integration. Players declare timed raids against nearby enemy claims, assemble teams and contest a capture point, with optional team combat restrictions, limited lives and command-based rewards. The optional Near, Base and nearby-inventory features originated in [BetterRTP PR #290](https://github.com/RonanPlugins/BetterRTP/pull/290).

**Documentation:** [GitHub Wiki](https://github.com/RonanPlugins/BetterRaids/wiki) · [Installation](wiki/Installation.md) · [Configuration](wiki/Configuration.md) · [Commands](wiki/Commands.md) · [Permissions](wiki/Permissions.md) · [Raid mechanics](wiki/Raid-Mechanics.md) · [Claim providers](wiki/Claim-Providers.md) · [BetterRTP integration](wiki/BetterRTP-Integration.md)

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

## Standalone raids

Start a timed raid near the boundary of a player-owned enemy claim. BetterRaids creates a preparation phase, an attacking team, a defending team and an active phase, independent of BetterRTP. Attackers win by capturing the objective; defenders win by holding it until the active timer expires or eliminating all attackers when limited lives are enabled. **Raids are non-destructive:** they do not override protection flags, enable PvP or block/container access, teleport combatants, directly grant loot or modify claims. Raid results are announced and recorded in bounded local history by default. Administrators can optionally configure winner reward commands.

| Command | Usage |
| --- | --- |
| `/raid start` | Declare a raid against the nearest eligible claim while alive in survival or adventure mode. Stand outside its footprint and within the configured distance. Equally near claims are rejected rather than selected arbitrarily. |
| `/raid invite <player>` | The attacking leader invites an online player during preparation. Pending invites occupy team slots. |
| `/raid accept`, `/raid decline` | Respond to your pending invitation. Acceptance checks eligibility and cooldown again. |
| `/raid defend <id>` | Join as a verified owner or member of the target claim. Online known owners receive the raid ID when it is declared. |
| `/raid status` | Display your raid ID, target, phase, remaining seconds, team sizes, capture point coordinates and objective progress, plus your own death count/lives when enabled. |
| `/raid leave` | Leave the team. The attacking leader leaving ends the raid in a defender victory if active. |
| `/raid surrender` | End the raid as its attacking leader or an enrolled, verified claim owner. During an active raid, the opposing side wins. |
| `/raid history [page]` | View your own recorded raid outcomes, newest first (10 per page). |
| `/raid admin list` | List current sessions and their IDs. |
| `/raid admin history [page]` | View all recorded raid outcomes, newest first (10 per page). |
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
  BossBar: true
  Objective:
    Mode: CAPTURE_POINT
    CapturePoint:
      Duration: 30
      Radius: 5
      VerticalTolerance: 4
  Combat:
    Enabled: false
    FriendlyFire: false
    ProtectNonParticipants: true
    DeathLimit: 0
    CountDisconnectAsDeath: false
  History:
    Enabled: true
    MaxEntries: 250
  Rewards:
    Enabled: false
    Attackers: []
    Defenders: []
  Blacklist:
    - 'WorldGuard:spawn'
```

All times are seconds; StartDistance is measured horizontally in blocks (1–256). Preparation takes 1–3600 seconds; the active phase takes 1–86400 seconds. MaxAttackers includes the leader (1–50). Cooldown and ShieldDuration are 0–2592000 seconds; zero disables the respective post-raid restriction. The cooldown is per attacker across all worlds; the shield is per provider/world/claim ID. The raid blacklist is separate from Base.Blacklist and uses the same identifiers.

The selected provider must identify the target as player-owned, with known owners, and classify an attacker as an outsider. Unknown memberships are rejected. Declaration requires an explicit known owner online by default; activation also accepts an online, enrolled and verified member. This is not a complete claim roster or an online/vanish protection system. Disconnects do not automatically end a session unless the opt-in disconnect penalty eliminates the last attacker. The declaration location is the capture point; participants may move freely. Claim ownership/boundary and participant eligibility are rechecked during the raid. If the target disappears, becomes unverified, or the primary provider fails, the session ends without bypassing protection. Other installed claim plugins remain independent.

Cooldown reservations begin when an attacker joins and end after the session plus the configured cooldown. A shield is reserved when the raid becomes active, not when it is declared. Ending a session normally starts the configured post-raid deadlines immediately; attackers who leave early retain their original cooldown reservation. Deadlines are stored locally in `raid-state.properties` using atomic replacement. Clean shutdown/reload ends sessions rather than resuming them. After an unexpected shutdown, the conservative reserved deadlines remain (up to the original scheduled end plus the configured restriction). Storage failure disables the raid engine instead of silently resetting restrictions. Fix the storage problem and use `/raid reload`. Do not edit the ledger while the server is running. This is not cross-server synchronization.

### Capture point objective

The first objective mode, `CAPTURE_POINT`, uses the attacking leader's exact declaration position (world and X/Y/Z) as a fixed capture point, with its center outside the claim. The declaration, activation, joining and status messages give participants the location and objective instructions. Capture begins only after preparation. To count, a player must be enrolled in the raid, online, alive, not eliminated, have the raid-use permission, be in survival or adventure mode, and be within the configured horizontal radius and vertical tolerance of the point in the same world. Claim owners/members must enroll through `/raid defend <id>`; merely standing at the point does not count.

| Occupancy | Objective behavior |
| --- | --- |
| At least one attacker, no defenders | Capture advances by one credited game second per complete 20-tick sampling round; more attackers do not accelerate it. |
| Attackers and defenders | Contested: capture pauses. |
| Defenders only | Defended: capture pauses. |
| No participants, missing or stale sample | Capture pauses; elapsed time is never credited retroactively. |

Progress accumulates; pausing does not erase it. The first sample earns no credit until it is complete and at least 900 ms have passed since its start (normally 20 ticks); a round older than 2.5 seconds, or invalidated by a player connection change, is discarded. Missing or delayed rounds are never credited retroactively. Capture may take longer in wall-clock time when the server lags; the active deadline still runs in real time. The default capture requires 30 uncontested credited seconds (integer 1 to less than Raids.Duration), within a five-block horizontal radius and four blocks above or below the point (both distance settings accept integers 1–32). Completing capture ends the raid immediately in an attacker victory; surviving the active time limit results in a defender victory. The surrendering side forfeits an active raid; a preparation failure/timeout, administrative cancellation, invalid target or reload ends without a winner. Shields and cooldowns retain their normal lifecycle.

`Raids.Objective.Mode` selects the server's raid mode. Unknown modes or invalid values disable the standalone raid engine until corrected and reloaded. The mode accepts the case-insensitive identifier `CAPTURE_POINT` or `capture-point`. The objective model is separated from the raid lifecycle so additional objectives can be introduced without duplicating team or timer logic; see the [developer guide](wiki/Developer-Guide.md). `Raids.BossBar` defaults to true and shows each enrolled player the preparation time or objective progress with the remaining raid time on servers supporting the Bukkit boss bar API. Players on older servers or with the boss bar disabled can use chat announcements and `/raid status`. Boss bars do not grant permissions, move players, or mark blocks in the world.

The capture point is virtual, not a physical block, particle marker, or structure; its coordinates are announced and progress is shown in chat/status or boss bars. The declaration position is not independently checked for terrain accessibility or safety; administrators should configure appropriate raid areas and players should choose an accessible location. Existing protections and the server's normal combat rules always apply.

### Optional raid combat and limited lives

Set `Raids.Combat.Enabled: true` to activate combat rules **only during an active raid**, within its objective zone. An enabled combat section does not turn on server PvP: BetterRaids can cancel otherwise allowed player damage, but never permits damage forbidden by the server or another protection plugin. Configure your existing world/claim protections separately if you want opposing sides to fight.

- `FriendlyFire` (default false): deny direct attacks and player-shot projectile damage between teammates. True leaves teammate damage to normal server rules.
- `ProtectNonParticipants` (default true): deny such damage between a raid participant and a non-participant. Unrelated fights between non-participants are unaffected.
- `DeathLimit` (default 0): 0 allows unlimited deaths; 1–50 limits deaths per enrolled player per raid. Any death inside the active objective zone counts, regardless of cause. An eliminated player no longer contributes to objective occupancy and cannot exchange direct or player-shot damage with their raid's other participants inside the zone. Death counts and elimination are retained if a player leaves or rejoins the same session; leaving does not let an eliminated player resume combat against enrolled participants in the zone. Eliminating all attackers wins the raid for defenders; eliminated defenders alone do not grant an attacker victory.
- `CountDisconnectAsDeath` (default false): when limited lives are enabled, count quitting alive inside the active objective zone as one death (an already dead player is not counted twice). Voluntary and involuntary disconnects cannot be distinguished reliably. This does not kill the player, remove items, or change respawn locations.

For damage rules, the victim's position must be inside the objective zone (same world, horizontal radius and vertical tolerance); a ranged shooter may be outside it. This covers direct player attacks and player-shot projectile damage between distinct players, not self-damage, pets, TNT, indirect/environmental damage, or non-damage effects such as potion effects. If multiple active raid zones overlap, any applicable denial takes precedence. Vanilla/server respawn and item-drop behavior remains unchanged. The current combat policy does not modify protection flags or claim data.

### Raid history and rewards

`Raids.History.Enabled` defaults to true. It records ended raids (including cancellations, reload and clean server shutdown) and participant UUIDs locally in `plugins/BetterRaids/raid-history.dat`. `MaxEntries` retains at most 250 entries by default (integer 1–10000); older records are trimmed. Players view their own history with `/raid history [page]` and administrators view all records with `/raid admin history [page]`, newest first, 10 per page. History contains no capture coordinates and never resumes an ended raid. Unexpected crashes may leave no outcome record.

Configure `Raids.Rewards` to run administrator-defined console commands after a recorded active raid victory. Rewards are disabled by default and require history to be enabled. There is no built-in loot or currency payout and no Vault dependency. Each side supports up to 20 command templates of up to 1,024 characters; control characters and unknown placeholder tokens are rejected.

For example, to send distinct winning-side messages, add the following under the existing `Raids` section:

```yaml
  Rewards:
    Enabled: true
    Attackers:
      - 'tell %player% Congratulations on your successful raid!'
    Defenders:
      - 'tell %player% Congratulations on defending your claim!'
```

Each command is a console command without the leading slash and should include `%player%` (validated username) or `%uuid%` (player UUID). Only these placeholders are supported. Commands are run once per eligible winner, after the active outcome has been recorded, and only when that winner is still enrolled, not eliminated, online, verified eligible by the claim provider and has contributed at least one valid confirmed objective sample. Cancelled raids and preparation-only outcomes never grant rewards. Failed commands are not retried. Administrators are responsible for the behavior and safety of the configured commands and for using commands compatible with their server (including Folia when applicable).

History storage is separate from essential cooldown/shield storage. A history write failure disables history and rewards until a successful reload, but standalone raids continue. The cooldown/shield ledger still fails closed on storage errors. Back up both files and do not edit them while the plugin is running.

See [Raid mechanics](wiki/Raid-Mechanics.md) and [Configuration](wiki/Configuration.md) for the complete rules and settings.

### Documentation and development

Update both this README and the appropriate pages in [`wiki/`](wiki) in every feature/configuration/command change. The repository's wiki directory is the source of truth for these published pages. On a push to main that changes the wiki, the [Wiki sync workflow](.github/workflows/wiki-sync.yml) copies the managed Markdown pages to the GitHub Wiki (it also supports a manual run). Initialize the GitHub Wiki by creating its first page before the first sync and ensure the workflow's token can write to it. The built-in Actions token is used by default. Only if that token lacks wiki write access, add a repository Actions secret named `WIKI_SYNC_TOKEN` containing a personal access token limited to this repository's contents/wiki write permissions where supported; do not put the token into documentation or config. Other, unmanaged wiki pages are preserved. Do not edit managed pages directly on the remote wiki: the next sync will overwrite those edits.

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
