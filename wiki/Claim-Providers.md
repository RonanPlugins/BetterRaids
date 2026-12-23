# Claim providers

BetterRaids reads claims through one explicitly selected primary provider. Other installed protection plugins keep enforcing their normal protections. BetterRaids does not combine providers or automatically fall back to a different one.

| Provider | Supported territory snapshot | Blacklist identifier |
| --- | --- | --- |
| BetterClaims | Main claim rectangle | Claim name or numeric ID |
| Towny | Town (union of town blocks in current world) | Town name or UUID |
| GriefPrevention | Player claim rectangle | Numeric claim ID |
| GriefDefender | Top-level player claim rectangle | Claim UUID |
| WorldGuard | Player-owned finite cuboid/polygon regions | Region ID |

Set `ProtectionPlugins.<provider>: true` for exactly one provider. If zero or multiple are enabled, or the chosen provider is missing, BetterRaids disables itself at startup/reload. See [Installation](Installation).

## Eligibility and blacklists

The primary provider must identify a player-owned claim and its owners, and verify the initiating attacker is an outsider. Trusted members and owners cannot declare against their own claims. Admin, wilderness, ruined and ownerless territory is excluded where identifiable. Group/public grants that cannot be resolved are treated conservatively as unknown, not outsider. Only verified owners/members can enroll as defenders.

Native IDs are qualified by world and provider; region IDs and names can be reused or changed. An active raid rechecks the target and participant relations to avoid acting on stale claim records. The plugin's discovery adapter may not distinguish every player-owned region created by an administrator from ordinary territory; use blacklist entries to exclude them.

```yaml
Raids:
  Blacklist:
    - 'WorldGuard:spawn'
    - 'WorldGuard:market'
Base:
  Blacklist:
    - 'WorldGuard:spawn'
```

Other examples: `GriefPrevention:42`, `BetterClaims:MyClaim`, `Towny:SpawnTown`. Blacklists are case-insensitive, match identifiers/aliases from the chosen provider, and apply across worlds. Raids and Base lists are independent.

## Compatibility and limitations

- BetterRaids currently uses provider APIs to discover and validate claims; the capture point mode never modifies provider flags or permissions.
- Native API failures stop relevant operations rather than treating land as unprotected. Unsupported shapes and unresolved ownership/trust do not become valid targets.
- Running BetterRaids on Folia does not make its selected provider Folia-compatible; verify that plugin's supported versions.
- Optional `/rtp base` additionally requires BetterRTP to have an active, respected hook for the same provider. BetterRTP 3.7.6 supports the legacy Pueblos hook, not modern BetterClaims, so selecting BetterClaims allows standalone claims and raids but Base refuses the request until a compatible Core hook exists.

Developers can read the [claim integration architecture](https://github.com/RonanPlugins/BetterRaids/blob/main/docs/claims.md) for the shared contract; a claim adapter is not automatically a protection override API.
