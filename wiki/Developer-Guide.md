# Developer guide

## Architecture

BetterRaids separates its standalone raid runtime, objective state, claim-discovery services, and optional BetterRTP integration. Capture point gameplay is independent of each native claim plugin.

- The raid runtime coordinates commands, scheduler-safe player presence collection, active time deadlines, team membership, target/participant validation, and outcome handling.
- The pure-Java `raid/objective/RaidObjective` contract owns objective-specific progress and completion; `RaidObjectives` maps mode identifiers to independent per-session implementations. `CapturePointObjective` uses immutable `ObjectivePoint` coordinates and confirmed occupancy counts. `RaidObservation` tracks each sample generation over the enrolled roster, and only complete, fresh generations are consumed by the serialized runtime. Objectives never manipulate Bukkit worlds, native claims, inventories or permissions.
- Optional combat consumes immutable active-session snapshots of the roster, zone, deadline and policy. Damage cancellation uses the victim's event-thread coordinates and player identities, and never lifts an existing cancellation. Death/disconnect events submit immutable loss notifications to the serialized runtime; life counts and elimination remain session-owned. No cross-region player-location reads are needed.
- The claim service and adapters expose immutable actor-relative snapshots; see the [claim architecture](https://github.com/RonanPlugins/BetterRaids/blob/main/docs/claims.md).
- Optional RTP integration is isolated; gameplay never requires the BetterRTP dependency to be installed.
- Cooldown/shield persistence is separate from objective state. Bounded outcome history stores ended raids and participant UUIDs separately from the essential deadline ledger; this is not a session-resumption mechanism. History failures disable history and reward execution but not the gameplay engine.
- Optional winner commands are eligible only after an active, winning outcome has been persisted. The engine determines current enrollment, elimination and confirmed contribution; live claim/online checks gate dispatch. Reward execution happens once per outcome, never by replaying historical records. Commands have limited player/UUID substitution and no transaction or retry guarantee.

## Adding another raid mode

1. Implement `RaidObjective` in the objective package with objective-specific state, spatial checks, and stable completion semantics rather than adding a second copy of team/timer handling. The initial factory/observations are shaped around one control point; other objective shapes can extend this contract without adding a parallel raid engine.
2. Register a configurator with the `RaidObjectives` registry, returning a validated immutable `Configured` factory, and reject unsupported modes explicitly. Validate inputs at the config boundary before creating sessions.
3. Expose an immutable `ObjectiveZone` snapshot and consume freshly confirmed observations supplied by the runtime; never access live entities from a worker or from a different Folia ownership region. Missing and stale observations must not advance gameplay.
4. Return generic `RaidObjective.Outcome` results and route wins/cancellations through the normal raid lifecycle so cooldowns, shields, announcements and boss bar cleanup remain consistent.
5. Add mode-specific localized `Raid.Messages.Objective.Mode.<MODE>.Point` and `Instructions` messages, and targeted tests for completion, contention, and any invalid inputs or missing data. Document the mode and its defaults in both README and the wiki.

Protection overrides, PvP grants and reward command execution are intentionally not part of the objective contract. The optional combat policy is deny-only and independent of claim adapters. Adding protection exceptions would require explicit, provider-specific verified semantics rather than inferring permission from a membership snapshot.

## Documentation and wiki synchronization

The version-controlled [README](https://github.com/RonanPlugins/BetterRaids/blob/main/README.md) and [wiki/ pages](https://github.com/RonanPlugins/BetterRaids/tree/main/wiki) are updated together with each feature/configuration change. Repository instructions are in [AGENTS.md](https://github.com/RonanPlugins/BetterRaids/blob/main/AGENTS.md).

The Wiki sync workflow runs on main when wiki pages change, and can also be manually dispatched on main. Initialize GitHub Wiki first by enabling Wikis in repository settings and saving its first Home page. The workflow uses the repository's built-in GitHub Actions token with contents-write permission by default; no additional secret is required. If an organization policy or token limitation prevents wiki writes, create a personal access token with write access to the repository's Wiki, using the narrowest available repository/Contents write scope, and store it in the repository's Actions secrets as `WIKI_SYNC_TOKEN`. The workflow uses only that configured secret when present. Never commit or share the token. If access still fails the job reports an error; it never force-pushes.

The workflow overlays managed Markdown pages, preserves unrelated pages, and pushes a normal non-forced commit only if content changed. Treat repository pages as authoritative: direct edits to managed published wiki pages are overwritten on the next sync. Renaming or removing a page in the source does not delete the old wiki page automatically; remove obsolete pages intentionally after checking for inbound links.

## Validation

Run `mvn clean verify` with the pinned compile-time BetterRTP dependency (see [Installation](Installation)). Unit tests validate contract/geometry, raid/objective behavior, combat policy/life-limit logic, history and reward rules; they do not replace live server tests across supported Bukkit/Paper/Folia versions and native claim plugins.
