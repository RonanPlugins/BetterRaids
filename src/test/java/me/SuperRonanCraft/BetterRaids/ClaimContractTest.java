package me.SuperRonanCraft.BetterRaids;

import me.SuperRonanCraft.BetterRaids.claims.ClaimArea;
import me.SuperRonanCraft.BetterRaids.claims.ClaimKey;
import me.SuperRonanCraft.BetterRaids.claims.ClaimProvider;
import me.SuperRonanCraft.BetterRaids.claims.ClaimRelation;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.*;

public class ClaimContractTest {
    private final UUID world = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();

    @Test public void identityIsScopedByProviderAndWorld() {
        ClaimKey key = new ClaimKey(ClaimProvider.TOWNY, world, "123");
        assertEquals(key, new ClaimKey(ClaimProvider.TOWNY, world, "123"));
        assertEquals(key.hashCode(), new ClaimKey(ClaimProvider.TOWNY, world, "123").hashCode());
        assertNotEquals(key, new ClaimKey(ClaimProvider.WORLDGUARD, world, "123"));
        assertNotEquals(key, new ClaimKey(ClaimProvider.TOWNY, UUID.randomUUID(), "123"));
        assertNotEquals(key, new ClaimKey(ClaimProvider.TOWNY, world, "124"));
    }

    @Test public void snapshotsCopyGeometryAndMetadata() {
        double[] x = {0, 16, 16, 0}, z = {0, 0, 16, 16};
        ClaimArea area = new ClaimArea(x, z);
        List<ClaimArea> areas = new ArrayList<>(Collections.singletonList(area));
        Set<UUID> owners = new HashSet<>(Collections.singleton(owner));
        List<String> aliases = new ArrayList<>(Collections.singletonList("parent"));
        ClaimSnapshot claim = new ClaimSnapshot(new ClaimKey(ClaimProvider.WORLDGUARD, world, "child"),
                "Child", ClaimSnapshot.Kind.PLAYER_OWNED, actor, ClaimRelation.OUTSIDER, owners,
                Collections.emptySet(), aliases, areas);
        x[0] = 900;
        z[1] = 900;
        areas.clear();
        owners.clear();
        aliases.clear();
        assertEquals(0.0, claim.distance(1, 1), 0);
        assertEquals(1, claim.areas().size());
        assertEquals(Collections.singleton(owner), claim.ownerIds());
        assertTrue(claim.identifiers().contains("parent"));
        assertThrows(UnsupportedOperationException.class, () -> claim.areas().clear());
        assertThrows(UnsupportedOperationException.class, () -> claim.ownerIds().clear());
        assertThrows(UnsupportedOperationException.class, () -> claim.identifiers().clear());
    }

    @Test public void basePolicyRejectsUnknownMembershipAndNonPlayerClaimsForEveryProvider() {
        YamlConfiguration config = new YamlConfiguration();
        for (ClaimProvider provider : ClaimProvider.values()) {
            BaseSettings settings = new BaseSettings(config);
            for (ClaimRelation relation : ClaimRelation.values()) {
                for (ClaimSnapshot.Kind kind : ClaimSnapshot.Kind.values()) {
                    ClaimSnapshot claim = claim(provider, kind, relation, Collections.emptyList(),
                            ClaimArea.blocks(10, 10, 20, 20));
                    assertEquals(kind == ClaimSnapshot.Kind.PLAYER_OWNED && relation == ClaimRelation.OUTSIDER,
                            BaseTargetPolicy.eligible(claim, settings));
                }
            }
            config.set("Base.Blacklist", Collections.singletonList(provider.settingName() + ":Parent"));
            ClaimSnapshot blacklisted = claim(provider, ClaimSnapshot.Kind.PLAYER_OWNED, ClaimRelation.OUTSIDER,
                    Collections.singletonList("parent"), ClaimArea.blocks(10, 10, 20, 20));
            assertFalse(BaseTargetPolicy.eligible(blacklisted, new BaseSettings(config)));
        }
    }

    @Test public void landingPatchRemainsWithinRadiusAndOutsideMultiAreaClaim() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("Base.SearchRadius", 100);
        BaseSettings settings = new BaseSettings(config);
        ClaimSnapshot claim = claim(ClaimProvider.TOWNY, ClaimSnapshot.Kind.PLAYER_OWNED, ClaimRelation.OUTSIDER,
                Collections.emptyList(), ClaimArea.rectangle(48, 48, 64, 64),
                ClaimArea.rectangle(64, 48, 80, 64), ClaimArea.rectangle(48, 64, 64, 80));
        int found = 0;
        for (int seed = 0; seed < 100; seed++) {
            ClaimGeometry.Patch patch = ClaimGeometry.find(Collections.singletonList(claim), settings,
                    0, 0, -200, -200, 200, 200, new Random(seed));
            if (patch == null) continue;
            found++;
            assertEquals(claim.key(), patch.claim);
            for (int dx = -patch.radius; dx <= patch.radius; dx++) {
                for (int dz = -patch.radius; dz <= patch.radius; dz++) {
                    if (dx * dx + dz * dz > patch.radius * patch.radius) continue;
                    double px = patch.x + dx + 0.999, pz = patch.z + dz + 0.999;
                    assertTrue(Math.hypot(px, pz) <= settings.searchRadius);
                    double distance = claim.distance(px, pz);
                    assertTrue(distance >= settings.minDistance && distance <= settings.maxDistance);
                }
            }
        }
        assertTrue(found > 90);
    }

    private ClaimSnapshot claim(ClaimProvider provider, ClaimSnapshot.Kind kind, ClaimRelation relation,
                                List<String> aliases, ClaimArea... areas) {
        return new ClaimSnapshot(new ClaimKey(provider, world, "id"), "name", kind, actor, relation,
                Collections.singleton(owner), Collections.emptySet(), aliases, Arrays.asList(areas));
    }
}
