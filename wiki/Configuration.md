# Configuration

The configuration file is `plugins/BetterRaids/config.yml`. Edit it using YAML, preserving indentation and boolean/integer types. Reload with `/raid reload` (or `/rtp reload` when the BetterRTP integration is available); all existing standalone raids end during reload. An invalid primary provider disables BetterRaids until restarted.

## Language and primary provider

```yaml
Language-File: en.yml

ProtectionPlugins:
  BetterClaims: false
  Towny: false
  GriefPrevention: false
  GriefDefender: false
  WorldGuard: false
```

Enable **exactly one** installed primary claim provider. The default all-false configuration intentionally requires an administrator's explicit selection. See [Claim providers](Claim-Providers). The chosen language file must be a YAML filename in `plugins/BetterRaids/lang/`; missing keys use bundled English. All raid chat and boss bar messages are configurable in the language file.

## Standalone raids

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
  Blacklist: []
```

| Setting | Default | Meaning |
| --- | --- | --- |
| `Enabled` | true | Enable standalone raid sessions, independent of optional RTP commands. |
| `PreparationTime` | 60 | Preparation in seconds; integer 1–3600. |
| `Duration` | 900 | Active raid duration in real-time seconds; integer 1–86400, and strictly greater than CapturePoint.Duration when using capture point mode. Includes time spent contesting or waiting. |
| `MaxAttackers` | 5 | Team size including the leader; integer 1–50. Pending invitations occupy slots. |
| `Cooldown` | 3600 | Post-raid attacker cooldown in seconds across worlds; integer 0–2592000; 0 disables the post-raid delay. |
| `ShieldDuration` | 86400 | Post-raid shield in seconds for the target claim; integer 0–2592000; 0 disables the post-raid shield. Shields start after the active raid, not preparation. |
| `StartDistance` | 64 | Maximum horizontal blocks from claim boundary to declaration point; integer 1–256. |
| `RequireOnlineDefenders` | true | Require a known owner online at declaration, or an enrolled, verified member/owner at activation. Does not automatically enroll claim members. |
| `BossBar` | true | Enable preparation and objective bars for enrolled players when the server offers a compatible Bukkit boss bar API. Normal chat remains available. |
| `Objective.Mode` | CAPTURE_POINT | Selects the raid objective. CAPTURE_POINT is the currently supported mode (case-insensitive; capture-point also accepted). |
| `Objective.CapturePoint.Duration` | 30 | Uncontested credited game seconds required to capture the point; one credit per complete 20-tick sampling round, no lag catch-up; integer from 1 to strictly less than the active raid duration (`Raids.Duration`). |
| `Objective.CapturePoint.Radius` | 5 | Horizontal capture radius, in blocks; integer 1–32. |
| `Objective.CapturePoint.VerticalTolerance` | 4 | Maximum vertical distance above/below the point, in blocks; integer 1–32. |
| `Combat.Enabled` | false | Enable optional player damage restrictions and limited lives inside active objective zones. Does not enable PvP otherwise forbidden by the server/protection plugins. |
| `Combat.FriendlyFire` | false | Allow same-team direct/player-shot damage when ordinary PvP rules permit. False denies it inside the relevant active zone. |
| `Combat.ProtectNonParticipants` | true | Deny direct/player-shot damage between enrolled participants and non-participants inside the relevant active zone. |
| `Combat.DeathLimit` | 0 | Deaths per enrolled player per raid; integer 0–50. Zero is unlimited. A death from any cause inside the active objective zone counts. |
| `Combat.CountDisconnectAsDeath` | false | With a positive DeathLimit, count a living participant's disconnect inside the active objective zone as one death. Cannot distinguish deliberate quits from connection loss. |
| `History.Enabled` | true | Record ended raids and participant UUIDs in bounded local history, including cancellation and clean shutdown. Required for reward commands. |
| `History.MaxEntries` | 250 | Maximum retained outcome records; integer 1–10000. Older records are trimmed. |
| `Rewards.Enabled` | false | Enable optional command rewards for verified, participating, online winners of recorded active raid outcomes; requires History.Enabled. |
| `Rewards.Attackers` | [] | List of console command strings to run once each per eligible winning attacker. No leading slash; use `%player%` or `%uuid%`. At most 20 templates per side, 1,024 characters each; no control characters or unknown placeholder tokens. Empty list grants nothing. |
| `Rewards.Defenders` | [] | List of console command strings to run once each per eligible winning defender. Same rules as attacker commands. |
| `Blacklist` | [] | Case-insensitive provider:claim identifiers. Separate from Base.Blacklist. |

Times are seconds; distances are blocks. Invalid settings or unknown objective modes disable standalone raids instead of silently running unexpected rules. Capture point is fixed at the player's declaration position; no physical blocks are created. See [Raid mechanics](Raid-Mechanics) for sampling and win conditions. Existing claims, other protection plugins and PvP configuration are never modified. Combat rules are disabled by default; enabling them only adds restrictions to allowed damage, never removes restrictions. See [Raid mechanics](Raid-Mechanics) for exact damage coverage, elimination and disconnect behavior.

### Example: fast, small-team raids

```yaml
Raids:
  Enabled: true
  PreparationTime: 30
  Duration: 300
  MaxAttackers: 3
  Cooldown: 1800
  ShieldDuration: 7200
  StartDistance: 48
  RequireOnlineDefenders: true
  BossBar: true
  Objective:
    Mode: CAPTURE_POINT
    CapturePoint:
      Duration: 20
      Radius: 4
      VerticalTolerance: 3
  Combat:
    Enabled: true
    FriendlyFire: false
    ProtectNonParticipants: true
    DeathLimit: 3
    CountDisconnectAsDeath: false
  History:
    Enabled: true
    MaxEntries: 100
  Rewards:
    Enabled: true
    Attackers:
      - 'tell %player% Raid won!'
    Defenders:
      - 'tell %player% Claim defended!'
  Blacklist:
    - 'WorldGuard:spawn'
    - 'WorldGuard:market'
```

In this example, participants have three lives while the raid is active. Disconnects do not consume lives, and normal server/protection PvP rules still apply. History keeps the latest 100 ended raids, and example reward commands send a message to eligible winners. Replace the sample commands with trusted, compatible commands only if you want actual rewards. Only blacklist identifiers from the selected provider are matched. Consult [Claim providers](Claim-Providers) for examples. Cooldowns and shields are stored locally in `raid-state.properties`, not in claim data. Do not edit the ledger while the plugin runs. History is a separate local file (`raid-history.dat`); a history write failure disables history and reward commands until reload, without disabling gameplay. See [Raid mechanics](Raid-Mechanics) for winner eligibility, storage and execution rules.

## Optional BetterRTP features

These sections are independent from `Raids.Enabled` and require the BetterRTP integration.

```yaml
Near:
  Enabled: true
  MinRadius: 100
  MaxRadius: 500
  InventoryView:
    Enabled: false
    Duration: 60

Base:
  Enabled: true
  SearchRadius: 5000
  MinDistance: 10
  MaxDistance: 50
  Blacklist: []
```

| Setting | Meaning |
| --- | --- |
| `Near.Enabled` | Enables /rtp near. |
| `Near.MinRadius`, `Near.MaxRadius` | Horizontal random teleport bounds; 1 ≤ MinRadius < MaxRadius ≤ 30,000,000. |
| `Near.InventoryView.Enabled` | Enables the read-only scouting inventory menu after successful Near teleports (requires view permission). |
| `Near.InventoryView.Duration` | Seconds after a successful Near teleport for which the view session is available; integer 1–3600. |
| `Base.Enabled` | Enables /rtp base. |
| `Base.SearchRadius` | Horizontal search radius in blocks from the command origin, 3–30,000,000. |
| `Base.MinDistance`, `Base.MaxDistance` | Horizontal distance outside the selected claim boundary; nonnegative minimum, maximum at least five greater, maximum 30,000,000. |
| `Base.Blacklist` | Case-insensitive provider:claim identifiers excluded from Base. Separate from Raids.Blacklist. |

See [BetterRTP integration](BetterRTP-Integration) for targeting, Core constraints, and inventory behavior.
