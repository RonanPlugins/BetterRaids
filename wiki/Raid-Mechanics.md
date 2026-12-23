# Raid mechanics

BetterRaids supports non-destructive timed raids using a virtual capture objective, with optional player damage rules and limited lives. The selected claim provider remains authoritative for protection rules. BetterRaids does not bypass PvP, container or block protections, teleport combatants, directly grant currency or loot, or change ownership. Bounded local raid history is enabled by default; optional commands can reward eligible winners.

## 1. Declaration

A living attacker in survival or adventure mode with the raid-use permission stands **outside** the discovered claim footprints and within `Raids.StartDistance` horizontal blocks of the nearest eligible hostile player-owned claim, then runs `/raid start`. Tied nearest claims are refused. With the default `RequireOnlineDefenders: true`, a known claim owner must be online at declaration.

The fixed capture point is the declaring player's exact X/Y/Z in that world at command time. Its center is outside the target claim. BetterRaids does not place a capture block/structure or particle marker or independently check terrain safety, accessibility, or whether the surrounding capture zone intersects claim borders. Choose a suitable accessible declaration location; protections still apply.

The declaration notifies the attacking leader and known online owners with the raid ID, preparation time, and capture coordinates. The selected mode’s instructions explain how each team wins or contests the point. They appear at declaration, activation, when joining, and in `/raid status` alongside the coordinates and progress.

A single attacker cannot join multiple raids; there can be only one raid per target claim.

## 2. Preparation

The attacking leader can invite online players with `/raid invite <player>`. An invited player uses `/raid accept` or `/raid decline`. Team membership, eligibility, cooldown, and capacity are verified; pending invitations count toward `MaxAttackers`. Invitations close at activation.

The claim's owners/members must enroll with `/raid defend <id>`; they are not automatically participants simply by being online. The online-defender requirement is checked again at activation, and an enrolled verified member or known owner can satisfy it. Attacker eligibility and claim ownership/boundary are revalidated. A cancelled or invalid preparation does not award a victory.

## 3. Active capture

The first objective mode is `CAPTURE_POINT`. Only enrolled participants count toward occupancy. They must be online, alive, not eliminated, in survival or adventure mode, possess the raid-use permission, and be in the same world and within both the horizontal capture radius and vertical tolerance around the fixed point. Claim membership and eligibility are periodically rechecked. Other players (including non-enrolled claim owners) do not advance or contest the capture.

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

Players leaving the world, dying, changing to spectator/creative mode, going offline or leaving the raid stop contributing. Disconnecting normally does not end the raid. An enrolled returning player can participate again if eligible and not eliminated; the raid session must still exist. Limited-life and disconnect rules are described below.

### Raid display

With `Raids.BossBar: true`, enrolled participants can see raid preparation time, capture progress/state, and active time remaining in per-player boss bars on compatible servers. Servers without the boss bar API and configurations that disable it still have chat announcements and `/raid status`.

## 4. Optional raid combat

Combat is off by default. Set `Raids.Combat.Enabled: true` to enable these rules for active raid sessions. The objective zone defines the combat area: for capture-point mode, this means the same world, horizontal capture radius and vertical tolerance.

### Player damage rules

The policy applies to direct player attacks and player-shot projectiles **when the victim is inside the active objective zone**. A ranged shooter may be outside the zone. At least one player must be enrolled in that raid.

| Interaction | Result with default combat settings |
| --- | --- |
| Same-team participants | Blocked unless `FriendlyFire: true`. |
| Opposing eligible participants | Left to the ordinary server and protection-plugin rules. |
| Participant and non-participant (either direction) | Blocked unless `ProtectNonParticipants: false`. |
| Eliminated player (even after leaving the raid) and a currently enrolled participant in that raid | Blocked regardless of friendly fire or non-participant settings. |
| Two non-participants or self-damage | Unchanged. |
| Outside the objective zone, during preparation, or after the active deadline | Unchanged. |

Any applicable cancellation wins if two active raid zones overlap. BetterRaids never un-cancels a damage event: if the server or claim protection denies the damage, neither these settings nor raid enrollment permit it. Combat does not change global/world PvP, claim flags, block permissions, container permissions or ownership.

The policy is not a complete anti-interference system. It does not cover pets, TNT, other indirect or environmental damage, non-damaging potion effects, or unrelated player interactions. Ordinary server protections continue to apply. Test the desired rules against your actual combat/protection plugins and server version.

### Limited lives

Set `Raids.Combat.DeathLimit` to 1–50 to limit each player's deaths in a particular raid. The default 0 means unlimited deaths and no elimination.

- A life is lost only by an enrolled player inside the active objective zone. Any cause of death counts, including environmental damage.
- A player who reaches the death limit is eliminated. They no longer occupy/contest the objective or participate in direct/player-shot combat against their raid's other participants inside the zone. Leaving does not clear the death count or elimination: even a former participant who was eliminated remains excluded from occupancy and is blocked from fighting currently enrolled participants inside that same raid's zone.
- If all attackers are eliminated, defenders win immediately. Eliminating all defenders does not win the raid for attackers; the capture objective must still be completed.
- BetterRaids does not force a respawn, teleport, kill, or additional item loss. Server death/respawn rules are unchanged.
- `/raid status` includes the player's own death count/lives with a positive limit, and life loss/elimination notifications are announced. These counters are scoped to the live session; they are not persistent player statistics.

If `CountDisconnectAsDeath: true` and the death limit is positive, leaving the server while alive inside the active zone consumes one life for that player. A player who is already dead is not charged another life merely for disconnecting. This includes involuntary connection loss: the server cannot reliably distinguish it from a deliberate disconnect. The event does not actually kill the player or remove items. A quit outside the zone, during preparation, with combat disabled, or with unlimited deaths does not cost a life. A player who has remaining lives can reconnect and continue if eligible and the raid is still active.

## 5. Outcomes

| Result | Condition |
| --- | --- |
| Attacker victory | Complete the capture point objective or the defending enrolled owner surrenders an active raid. |
| Defender victory | The active raid time limit expires before capture, the attacking leader surrenders/leaves an active raid, or limited lives eliminate every attacker. |
| No winner | Preparation expires without activation, target/role validation fails, a raid is administratively cancelled, the server/plugin stops, configuration reloads, or preparation is surrendered. |

Claim protection remains unchanged throughout. Outcomes can be recorded in history; optional reward commands run only for eligible winners of recorded active outcomes, as described below. There are no built-in payouts or ownership changes.

## 6. Cooldowns and shields

Each attacker reserves a cooldown when joining, and the target claim's shield is reserved at activation. Normal session completion starts the configured post-raid restrictions at the end time. A departing attacker retains their initial cooldown reservation to prevent leaving/rejoining to bypass it. A raid ending during preparation does not impose an active-raid shield.

Deadlines persist locally in `plugins/BetterRaids/raid-state.properties`; the attacker cooldown applies across worlds and the claim shield is keyed by provider, world and native claim identifier. Clean reload/shutdown ends sessions rather than resuming them. Unexpected shutdown retains conservative reservations through the original scheduled end plus the configured restriction. If storage fails, the engine stops rather than ignoring restrictions. This is not cross-server synchronization.

## 7. History and rewards

### Recorded raid history

With `Raids.History.Enabled: true` (the default), each normally ended raid records its outcome and participant UUIDs in `plugins/BetterRaids/raid-history.dat`. This includes wins, no-winner outcomes, administrative cancellation, reload and a clean server/plugin stop. `History.MaxEntries` bounds storage to the latest N records (default 250, integer 1–10000); older records are discarded. The history does not store capture coordinates or resume ended sessions. A server crash can interrupt recording, so this is not a complete audit trail.

- `/raid history [page]` shows your own recorded outcomes with `betterraids.raid.use`.
- `/raid admin history [page]` shows all recorded outcomes with `betterraids.raid.admin`.

Both show newest first, 10 records per page, and default to page 1. History is local to each server and separate from the cooldown/shield ledger. If a history write fails, history and rewards stop until a successful reload; the active raid engine continues. In contrast, a cooldown/shield storage failure stops the raid engine to prevent bypassing restrictions.

### Command-based winner rewards

Enable `Raids.Rewards.Enabled` and keep history enabled to run the configured console command list after an active raid outcome is recorded. The selected list is `Rewards.Attackers` for an attacker win, or `Rewards.Defenders` for a defender win. Both lists default to empty, and rewards are disabled by default. BetterRaids does not require Vault or implement an economy, item or loot distribution system.

A winner qualifies only if they:

- Are currently enrolled on the winning side and have not been eliminated.
- Contributed at least one valid confirmed objective-presence sample during the active phase.
- Remain eligible according to the live claim-provider membership check and are online when the reward is awarded.

Unenrolled players, offline players, eliminated participants and those who never contributed a confirmed sample do not qualify. Preparation-only surrender/cancellation, invalid target, reload and all other no-winner outcomes never grant rewards.

Each configured command runs once per eligible winner and is not retried on failure. An outcome must first be recorded successfully; a failed history write prevents payouts. The ordering prevents repeated payouts when an old history entry is read or the server restarts; commands themselves are not transactional, so a server interruption or failed command may leave some rewards undelivered.

Use a console command without its leading slash; each command should contain at least one of the supported placeholders: `%player%` (validated username) and `%uuid%` (player UUID). For example, `tell %player% Raid won!` sends a winner message. Use only trusted commands and ensure the underlying plugin supports the server's scheduling model, including Folia where applicable. Console permissions and the safety of a command's effects are the administrator's responsibility.

## Example

1. Attacker declares outside an enemy claim, with 60 seconds of preparation.
2. The defending owner enrolls and sees the virtual capture point location.
3. Once active, the attacker occupies the point for 10 uncontested confirmed seconds.
4. A defender arrives and both remain inside; the objective pauses at 10/30.
5. Defender leaves, and the attacker completes 20 more confirmed seconds. Attackers win if the active deadline has not expired first; the claim shield and attacker cooldown take effect.

Configure these mechanics in [Configuration](Configuration). The [Developer guide](Developer-Guide) describes the extensible objective framework.
