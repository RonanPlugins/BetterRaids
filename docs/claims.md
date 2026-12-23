# Claim integration architecture

BetterRaids has one active claim provider, independent of BetterRTP. Keep upstream APIs at the boundary so new raid features can be implemented once in BetterRaids rather than once per plugin.

## Layers

```text
BetterRaids feature (Base, timed raid objectives)
         |
         |  ClaimQuery / ClaimSnapshot / ClaimKey
         v
ClaimService (one configured provider, validation and errors)
         |
         v
ClaimAdapter
  - BetterClaimsAdapter
  - TownyAdapter
  - GriefPreventionAdapter
  - GriefDefenderAdapter
  - WorldGuardAdapter
         |
         v
The selected protection plugin
```

- `claims/` contains the shared model and provider service. Only the adapters in `claims/providers/` use upstream claim APIs; provider selection also uses Bukkit's plugin manager.
- `ClaimService.open()` binds exactly one enabled plugin at startup/reload. Reload and shutdown close the previous service so stale references cannot make another successful lookup. No discovery fallback.
- `ClaimAdapter.discover()` reads world-local finite footprints and returns normalized data. Reflection is localized to the adapters that need it; use typed APIs when an appropriate build dependency is available.
- `BaseTargetPolicy` decides which claims are eligible for Base. Blacklists, raid eligibility, cooldowns, costs and other gameplay decisions do not belong in adapters. The existing BetterRTP bridge still checks that Core actively respects the selected provider for Base.
- `ClaimGeometry` evaluates immutable snapshots independently of Bukkit and the protection plugins.

## The shared read contract

| Type | Responsibility |
| --- | --- |
| `ClaimQuery` | World, actor UUID and known name, origin, horizontal candidate radius |
| `ClaimKey` | Provider, world UUID and native claim ID; equality is based on all three |
| `ClaimSnapshot` | Key, display name, kind, known owner UUIDs/names, actor-relative relationship, identifiers/aliases, full discovered horizontal footprint |
| `ClaimArea` | Immutable polygon or rectangle, vertex access, bounds and distance calculations |
| `ClaimRelation` | `OWNER`, `MEMBER`, `OUTSIDER`, `UNKNOWN` |
| `ClaimLookupException` | Native query failed/unavailable; distinct from a successful empty result |

A query is a bounded **candidate discovery** read, not an exhaustive territorial index. Adapters may include claims whose bounding boxes intersect the query radius; filter exact distances during async geometry processing. GP/GD/BetterClaims return main supported rectangular claims, Towny groups town blocks within the specified world, and WorldGuard returns finite cuboids/polygons. Global regions, unidentifiable claims and unsupported shapes are not snapshots. This is not a complete map of every protection rule or all nested claims.

`PLAYER_OWNED` identifies the provider's recognized player-owned territory. `NON_PLAYER` includes admin/ownerless territory; `INACTIVE` represents known inactive territory such as ruined towns. Base only targets `PLAYER_OWNED` + `OUTSIDER`, then applies its blacklist. A snapshot of one's own claim, a member's claim or an unresolved-group claim is useful for future features even though Base will reject it. Known owner sets are not guaranteed complete (e.g. group or name-only ownership); owner names and ancestor identifiers are preserved where available. Membership is evaluated for the supplied actor, not a full member roster. `OUTSIDER` means no recognized direct relationship, **not** permission to bypass protection.

| Provider | Native ID | Relationship |
| --- | --- | --- |
| BetterClaims | Claim ID | Owner UUID, member UUID |
| Towny | Town UUID (with name alias) | Mayor UUID, resident membership |
| GriefPrevention | Claim ID | Owner UUID, explicit trusts (UUID/name); unresolved public/group grants = unknown |
| GriefDefender | Claim UUID | Owner UUID, trusted actor; unresolved group trusts = unknown |
| WorldGuard | Region ID | Direct/inherited UUID/name owners and members; unresolved groups = unknown |

Keys qualify IDs by world because multiple worlds may have the same native ID. They are not eternal identities: a region ID can be reused or renamed, and a claim can be deleted or transferred. Re-resolve and verify current ownership and existence before using a persisted key for a later raid action. Never persist provider objects as raid state.

## Scheduling and failure handling

Capture requester data on the player's owning region, call the native read on a scheduler safe for that provider (Base uses Core's global scheduler), then pass only immutable returned snapshots to asynchronous geometry. Do not access live worlds, players, or native claim objects from the geometry worker. BetterClaims copies under its own shared state lock. Folia support depends on the installed protection plugin; a global-scheduler call alone does not prove a third-party API is Folia-safe.

A lookup failure discards the entire result, logs once until the provider recovers, and throws `ClaimLookupException`. A caller must not treat it as unclaimed land or retry using another provider. The Base command refuses a request if Core cannot protect the selected provider and checks the service binding again before dispatch. The service refuses retired or replaced dependency instances.

Towny takes a two-pass world-local snapshot: identify nearby towns using bounds, then collect their full footprint. This avoids treating disconnected parts of a town as separate claims or silently publishing truncated geometry. It can require more snapshot memory for particularly large towns; profile before adding caches.

## Adding future mechanics

1. Inject the active `ClaimService` into feature code. Make the feature's rules consume `ClaimSnapshot` and `ClaimKey`, not a plugin-specific class.
2. Implement actual raid state, cost, timers, participation and eligibility policies in BetterRaids. Use a repository keyed by `ClaimKey` (and its own raid ID), with current-claim validation instead of storing synthetic flags in each provider.
3. For a new protection operation (e.g. check a player's ability to open a particular chest or temporarily permit a particular action), define a small operation-specific adapter contract using a live actor, location and action. Add implementations for the supported providers only after verifying equivalent semantics and safe scheduling. An unsupported, unresolved or failed operation must be explicit and fail closed; membership alone does not prove build/container/PvP access. Keep provider-specific calls inside the adapter layer.
4. If adding a new integration later, implement `ClaimAdapter`, register its factory in `ClaimService.open()`, list it in the config and soft-dependencies, and verify canonical IDs, actor relationships, native geometry, failure semantics and relevant runtime versions. A feature should not need a new switch for each plugin.

There is intentionally no placeholder protection bypass or generic allow/deny implementation in the read-only provider contract. Active raid state and capture objectives live outside the claim adapters. Define future protection-action contracts with a real gameplay requirement rather than guessing flags across five APIs. The package is an internal architecture, not a versioned public API for other plugins.

## Tests

`mvn clean verify` builds the plugin and runs the shared contract tests. They cover world/provider-qualified identity, defensive copying, the same eligibility policy for all five providers, blacklist inheritance and bounded geometry. Native runtime interoperability must also be checked against live server/provider versions; pure tests cannot certify it.

## Raid lifecycle

The standalone raid engine consumes the same actor-relative claim snapshots as Base.
Its command layer captures player locations on the player scheduler, reads native
claim APIs on the global scheduler, and serializes session transitions. It records
owner identity and the declaration anchor, revalidates roles before activation and
periodically rechecks the target. The deadline ledger contains only cooldown/shield
deadlines, never native provider records or mutable claim settings. Optional bounded
raid history stores ended outcomes and participant UUIDs separately; command rewards
revalidate winning participants against the provider before dispatch, never grant
native protection exceptions. No provider
adapter may grant raid permissions in this phase. The non-destructive capture point
objective uses confirmed player presence and never changes claim data. Optional raid combat rules consume immutable raid-zone and
roster snapshots to restrict existing player damage and track lives; they neither
query native provider access from damage events nor undo native protection denials.
Future permission features must introduce explicit capability contracts and live-provider tests. See the [objective developer guide](../wiki/Developer-Guide.md)
for extending the gameplay lifecycle.
