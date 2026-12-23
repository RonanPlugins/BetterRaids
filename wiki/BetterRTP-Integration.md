# Optional BetterRTP integration

BetterRaids can run fully standalone. With compatible BetterRTP installed (3.7.6 or newer compatible API), it extends the existing RTP command without requiring BetterRTP Addons.

## Near

`/rtp near` selects an eligible online player at random in your current world and requests a random safe location around that player's snapshotted position. The target isn't tracked during delay/search and exact coordinates are not disclosed. Unless authorized inventory viewing is enabled, the selected player's name is not disclosed.

```yaml
Near:
  Enabled: true
  MinRadius: 100
  MaxRadius: 500
  InventoryView:
    Enabled: false
    Duration: 60
```

Near excludes the requester, other worlds, spectators, Bukkit-hidden players, players with true vanished metadata, and players with `betterrtp.raids.near.exempt`. Vanish systems not exposing standard visibility/metadata should grant the exempt permission. Players cannot supply their own target or override the radius. Require `1 <= MinRadius < MaxRadius <= 30000000`; invalid bounds disable the command. The permission `betterrtp.raids.near` is required, along with normal BetterRTP permissions.

The request uses temporary circle bounds through Core. Core still applies its cooldown, limits, economy, delay, hunger, world/permission configuration, border, Y range, biome, safe-block and enabled protection rules. The request remains in the target's actual world: it does not reinterpret coordinates in an override world. If no eligible target or valid destination exists, Near fails instead of retrying with another target.

## Read-only inventory scouting

Set `Near.InventoryView.Enabled: true` and give authorized players `betterrtp.raids.near.view` in addition to normal Near permission. This is optional, disabled by default. The view session duration is measured from confirmed successful Near teleport, 1–3600 seconds (default 60).

After successful Near teleport, BetterRaids finds eligible online players within `Near.MaxRadius` of the actual landing point. This can include other nearby eligible players, not just the target. It opens a 4-row chest: three rows of up to 27 sorted player heads, plus a bottom row with previous/next and page indicator. Clicking a player opens a 5-row snapshot:

- Top row: helmet, chestplate, leggings, boots, offhand (blank on versions without it), and Back navigation.
- Next three rows: 27 main inventory slots.
- Bottom row: 9 hotbar slots.

`/rtp near view` reopens the current menu, and `/rtp near view <token>` opens an authorized player inventory. Tokens are private, bound to the requester and successful Near session; only active tokens appear in tab completion. A new successful Near replaces the old session. Failed/ordinary RTPs do not grant access.

Every open rechecks permissions, viewer world, target online/world/exemption/vanish and visibility. Targets need not stay in range; changing worlds prevents opening old-world sessions. Target disconnect invalidates that token. Reload, shutdown, successful new Near, expiry and requester disconnect invalidate the session. An already-open copy of a disconnected target contains only its earlier snapshot.

Inventory snapshots are **read-only**: no live item references, modifications, shift-click, drag, hotbar-swap or creative-clone behavior. No EssentialsX integration or inventory permission is required or granted. Menu labels and hints are configurable in the language file. On Folia snapshots are taken on the target's owning region and displayed on the viewer's owning region.

## Base

`/rtp base` selects an eligible claim in your current world and teleports to a random safe location outside its border. Claim owners need not be online. This feature does not grant inventory viewing.

```yaml
Base:
  Enabled: true
  SearchRadius: 5000
  MinDistance: 10
  MaxDistance: 50
  Blacklist: []
```

`SearchRadius` is horizontal distance from your origin at command time (3–30,000,000). Both the selected claim and destination region must intersect/remain within the original radius, respectively. `MinDistance` and `MaxDistance` are horizontal distances outside the target boundary. Minimum must be nonnegative and maximum at least five greater; maximum 30,000,000. Blacklist entries are case-insensitive provider:claim identifiers and independent of Raids.Blacklist. See [Claim providers](Claim-Providers).

Target selection excludes owned/member/unknown territories and admin/ownerless or inactive claims where identifiable. Each eligible claim has equal selection weight regardless of area. BetterRaids searches for a bounded circular patch entirely outside the target footprint, within both the boundary distance and original search radius constraints. The checked snapshot and patch remain independent of live provider records.

The original BetterRTP safe-location engine handles live destination checks, retries, other enabled protections, world border, terrain, biome/Y range, delay, economy, cooldown, and usage limits. There is no inside-claim mode, no global config mutation, and no claim bypass.

The command requires `betterrtp.raids.base` and ordinary Core permissions. Core's `Settings.Respect` must actively respect the chosen primary provider, or Base refuses the request. BetterRTP 3.7.6's legacy Pueblos hook does not cover current BetterClaims; the standalone raid integration supports modern BetterClaims, while Base must await a compatible Core hook.

## Reload and safety

Use Core's `/rtp reload` to reload the integration, configuration and language; pending searches and inventory sessions are invalidated. Standalone `/raid reload` also reloads BetterRaids. Reload ends existing raid sessions. Restart after installing/removing either BetterRTP or a claim provider. Native API compatibility depends on the actual server/provider versions. BetterRTP-based teleports are not a prerequisite for participating in raids, and do not grant raid-use permission.
