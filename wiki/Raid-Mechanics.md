# Raid mechanics

BetterRaids supports non-destructive timed raids using a virtual capture objective. The selected claim provider remains authoritative for protection rules. BetterRaids does not bypass PvP, container or block protections, teleport combatants, award currency or loot, change ownership, or store match history.

## 1. Declaration

A living attacker in survival or adventure mode with the raid-use permission stands **outside** the discovered claim footprints and within `Raids.StartDistance` horizontal blocks of the nearest eligible hostile player-owned claim, then runs `/raid start`. Tied nearest claims are refused. With the default `RequireOnlineDefenders: true`, a known claim owner must be online at declaration.

The fixed capture point is the declaring player's exact X/Y/Z in that world at command time. Its center is outside the target claim. BetterRaids does not place a capture block/structure or particle marker or independently check terrain safety, accessibility, or whether the surrounding capture zone intersects claim borders. Choose a suitable accessible declaration location; protections still apply.

The declaration notifies the attacking leader and known online owners with the raid ID, preparation time, and capture coordinates. The selected mode’s instructions explain how each team wins or contests the point. They appear at declaration, activation, when joining, and in `/raid status` alongside the coordinates and progress.

A single attacker cannot join multiple raids; there can be only one raid per target claim.

## 2. Preparation

The attacking leader can invite online players with `/raid invite <player>`. An invited player uses `/raid accept` or `/raid decline`. Team membership, eligibility, cooldown, and capacity are verified; pending invitations count toward `MaxAttackers`. Invitations close at activation.

The claim's owners/members must enroll with `/raid defend <id>`; they are not automatically participants simply by being online. The online-defender requirement is checked again at activation, and an enrolled verified member or known owner can satisfy it. Attacker eligibility and claim ownership/boundary are revalidated. A cancelled or invalid preparation does not award a victory.

## 3. Active capture

The first objective mode is `CAPTURE_POINT`. Only enrolled participants count toward occupancy. They must be online, alive, in survival or adventure mode, possess the raid-use permission, and be in the same world and within both the horizontal capture radius and vertical tolerance around the fixed point. Claim membership and eligibility are periodically rechecked. Other players (including non-enrolled claim owners) do not advance or contest the capture.

The default objective needs 30 credited seconds, a horizontal radius of 5 blocks, and vertical tolerance of 4 blocks. Configure these under `Raids.Objective.CapturePoint`.

| Presence at the capture point | Status | Effect |
| --- | --- | --- |
| One or more attackers, zero defenders | CAPTURING | Advance one credited game second per complete 20-tick sampling round. |
| Both teams present | CONTESTED | Pause progress. |
| One or more defenders, zero attackers | DEFENDED | Pause progress. |
| Neither team present | WAITING | Pause progress. |
| Incomplete or stale presence sample | INCOMPLETE | Pause; no unconfirmed time is awarded. |
| Required capture seconds reached | CAPTURED | Attacker victory immediately ends the session. |

More attackers do not speed up capture. Progress is cumulative: a pause preserves earned capture seconds, and defenders do not erase them. There is no initial progress credit until the first complete confirmed sample with at least 900 ms elapsed since its start (normally 20 ticks). A round older than 2.5 seconds, or invalidated by a disconnect/reconnect changing a sampled player's connection, is discarded. Missed rounds, lag or delayed entity-scheduler callbacks do not retroactively earn time. Under lag, capture may take more wall-clock time than its configured credited duration. The active raid still has its configured real-time deadline. Presence checks are discrete samples, not continuous movement tracking.

Players leaving the world, dying, changing to spectator/creative mode, going offline or leaving the raid stop contributing. Disconnecting does not by itself end the raid. An enrolled returning player can participate again if eligible; the raid session must still exist.

### Raid display

With `Raids.BossBar: true`, enrolled participants can see raid preparation time, capture progress/state, and active time remaining in per-player boss bars on compatible servers. Servers without the boss bar API and configurations that disable it still have chat announcements and `/raid status`.

## 4. Outcomes

| Result | Condition |
| --- | --- |
| Attacker victory | Complete the capture point objective or the defending enrolled owner surrenders an active raid. |
| Defender victory | The active raid time limit expires before capture, or the attacking leader surrenders/leaves an active raid. |
| No winner | Preparation expires without activation, target/role validation fails, a raid is administratively cancelled, the server/plugin stops, configuration reloads, or preparation is surrendered. |

No rewards, statistics, ownership changes, or persistent match history are attached to these outcomes. Claim protection remains unchanged throughout.

## 5. Cooldowns and shields

Each attacker reserves a cooldown when joining, and the target claim's shield is reserved at activation. Normal session completion starts the configured post-raid restrictions at the end time. A departing attacker retains their initial cooldown reservation to prevent leaving/rejoining to bypass it. A raid ending during preparation does not impose an active-raid shield.

Deadlines persist locally in `plugins/BetterRaids/raid-state.properties`; the attacker cooldown applies across worlds and the claim shield is keyed by provider, world and native claim identifier. Clean reload/shutdown ends sessions rather than resuming them. Unexpected shutdown retains conservative reservations through the original scheduled end plus the configured restriction. If storage fails, the engine stops rather than ignoring restrictions. This is not cross-server synchronization.

## Example

1. Attacker declares outside an enemy claim, with 60 seconds of preparation.
2. The defending owner enrolls and sees the virtual capture point location.
3. Once active, the attacker occupies the point for 10 uncontested confirmed seconds.
4. A defender arrives and both remain inside; the objective pauses at 10/30.
5. Defender leaves, and the attacker completes 20 more confirmed seconds. Attackers win if the active deadline has not expired first; the claim shield and attacker cooldown take effect.

Configure these mechanics in [Configuration](Configuration). The [Developer guide](Developer-Guide) describes the extensible objective framework.
