# Installation

## Requirements

- A Bukkit-compatible server and a compatible version of one of the supported claim plugins: BetterClaims, Towny, GriefPrevention, GriefDefender, or WorldGuard.
- BetterRaids JAR; the repository builds on JDK 17 and produces Java 8 bytecode targeting the Spigot 1.13.2 API. The server and installed claim plugins may have higher Java or Minecraft version requirements.
- Optional BetterRTP 3.7.6 or compatible newer version for Near and Base. BetterRTP Addons is not required. Standalone raid gameplay does not depend on BetterRTP.

The plugin uses legacy Bukkit scheduling and modern Paper/Folia scheduler bridges. This is not a guarantee that every supported claim plugin can run on every platform or Minecraft version. Test your exact server/provider combination before enabling raids for production players.

## Setup

1. Stop the Minecraft server and place BetterRaids and your chosen protection plugin in the `plugins/` directory.
2. Start the server once to generate files in `plugins/BetterRaids/`. BetterRaids disables itself until a primary provider has been explicitly selected.
3. Edit `plugins/BetterRaids/config.yml`. For example:

   ```yaml
   ProtectionPlugins:
     BetterClaims: false
     Towny: true
     GriefPrevention: false
     GriefDefender: false
     WorldGuard: false
   ```

   Replace Towny with your installed provider as appropriate. Exactly one selection must be true.
4. Restart the server. Verify the selected primary provider is logged at startup.
5. Set your [configuration](Configuration) and grant the desired [permissions](Permissions). By default only operators can use raid commands. Use `/raid reload` to apply configuration and language changes; existing raids will end.
6. Test a raid between two players, one of whom owns an eligible claim. If you enable optional combat or limited lives, test direct attacks, projectiles, non-participant protection, and the configured elimination rules in the active objective zone. See [Raid mechanics](Raid-Mechanics).

## Updating

Stop the server, replace the BetterRaids JAR and restart. Existing config/language files are not replaced. New omitted settings use documented defaults (including disabled raid combat and unlimited deaths), and missing language keys fall back to bundled English; copy settings to your config if you want to customize them. Always back up configuration, `raid-state.properties` and (if present) `raid-history.dat` before upgrading.

Migrating from the experimental BetterRTPRaids module: remove the former JAR before installing BetterRaids. Copy the configuration and language files to `plugins/BetterRaids/`, add `ProtectionPlugins`, and update old `Pueblos:` blacklist identifiers to `BetterClaims:` when using modern BetterClaims. Legacy `betterrtp.raids.*` permission names are unchanged.

Restart after adding/removing BetterRTP or a protection plugin; hot-loading/unloading is not supported.

## Troubleshooting

- **BetterRaids disables itself:** choose exactly one installed, enabled claim provider. Values must be YAML booleans, not strings. Fix the config and restart.
- **Standalone raids are disabled:** check `Raids.Enabled`, validate the settings against [Configuration](Configuration), check errors in the console, and ensure the plugin directory is writable. Correct the issue and reload.
- **Players cannot fight in an active raid:** enabling raid combat does not turn on PvP or bypass claim restrictions; verify normal server/world/protection settings, team membership, elimination state and combat configuration. The optional policy can only deny player damage.
- **History or rewards unavailable:** check `Raids.History.Enabled`, history storage errors and plugin-directory write access. Rewards require a successful history write and their own enable/configuration; consult [Raid mechanics](Raid-Mechanics) for winner eligibility and command restrictions. Correct the issue and reload.
- **Near/Base not available:** install a compatible BetterRTP and grant its own RTP permissions plus the relevant BetterRaids permission. Base also requires Core to actively respect the primary claim provider. See [BetterRTP integration](BetterRTP-Integration).
- **No valid raid target:** stand outside a player-owned claim near its boundary. Check memberships, online-defender rules, claim blacklists, cooldowns and shields. Unknown group trusts or tied nearest claims are refused conservatively.
- **Capture is not advancing:** wait for preparation to end, be an enrolled eligible attacker in the correct world and within both capture distances, and ensure no enrolled defender is contesting. Unknown presence samples pause progress.

## Building from source

Use Maven and JDK 17. BetterRTP is a provided compile-time dependency, not bundled in the resulting plugin.

```sh
curl --fail --location --output BetterRTP-3.7.6.jar https://github.com/RonanPlugins/BetterRTP/releases/download/v3.7.6/BetterRTP-3.7.6.jar
echo 'ed47fc813e4f6b5f4ea665f6ff36155e1421495e7e47981244b88b8b25dcac94  BetterRTP-3.7.6.jar' | sha256sum --check
mvn install:install-file -Dfile=BetterRTP-3.7.6.jar -DgroupId=me.SuperRonanCraft -DartifactId=BetterRTP -Dversion=3.7.6 -Dpackaging=jar -DgeneratePom=true
mvn clean verify
```

The build produces `target/BetterRaids-0.1.0-SNAPSHOT.jar`. GitHub Actions uploads this build artifact without automatically releasing it.
