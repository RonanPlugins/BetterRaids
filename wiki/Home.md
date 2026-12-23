# BetterRaids

BetterRaids is a free standalone Minecraft plugin that introduces objective-based, non-destructive raids to supported claim systems. It can also extend BetterRTP with nearby-player teleports, claim discovery teleports, and optional inventory scouting.

## Getting started

1. [Install BetterRaids and a compatible claim plugin](Installation) and choose exactly one primary claim provider in the configuration.
2. [Configure your raid rules](Configuration), including preparation time, capture duration, range, cooldowns, shields, optional combat/life limits, history and rewards.
3. [Grant permissions](Permissions) for players to participate and administrators to manage raids.
4. Read [raid mechanics](Raid-Mechanics) to understand declaration, capture, team membership, combat rules, outcomes and winner rewards.
5. Use the [command reference](Commands) for player and administrative actions.

## Reference

- [Claim providers](Claim-Providers): provider selection, target eligibility, identifiers, and compatibility limits.
- [BetterRTP integration](BetterRTP-Integration): optional Near/Base commands and inventory viewing.
- [Developer guide](Developer-Guide): objective architecture, tests, and contribution/documentation workflow.

Raid objectives do not override claim protections or change blocks, inventories, or account balances. Optional raid combat can add restrictions to otherwise allowed player damage and track limited lives, but cannot override existing PvP denials. The selected protection provider and other existing protections remain authoritative. Live compatibility depends on the server and installed claim plugin versions.

These pages are maintained in the [repository's wiki/ directory](https://github.com/RonanPlugins/BetterRaids/tree/main/wiki). Changes to managed pages should be submitted there, rather than editing the published wiki directly.
