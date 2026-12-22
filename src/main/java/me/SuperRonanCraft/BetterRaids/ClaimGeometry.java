package me.SuperRonanCraft.BetterRaids;


import me.SuperRonanCraft.BetterRaids.claims.ClaimArea;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import me.SuperRonanCraft.BetterRaids.claims.ClaimKey;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Immutable horizontal claim shapes. The pure geometry search never accesses Bukkit or provider state. */
final class ClaimGeometry {
    private static final int LIMIT = 30_000_000, MAX_PATCH = 8, MAX_DRAWS = 256, DRAWS_PER_CLAIM = 24;
    // A block center is at x+.5,z+.5. Core's bound validation accepts any position in that block.
    private static final double EDGE_MARGIN = 1.5;

    static final class Patch {
        final ClaimKey claim;
        final int x, z, radius;

        Patch(ClaimKey claim, int x, int z, int radius) {
            this.claim = claim; this.x = x; this.z = z; this.radius = radius;
        }
    }

    private static final class Edge {
        final double x, z, dx, dz, low, high;

        Edge(double x, double z, double dx, double dz, double low, double high) {
            this.x = x; this.z = z; this.dx = dx; this.dz = dz; this.low = low; this.high = high;
        }
    }

    /** Choose a claim uniformly, then a bounded one-off landing circle near its edge. */
    static Patch find(List<ClaimSnapshot> claims, BaseSettings settings, double ox, double oz,
                      double borderMinX, double borderMinZ, double borderMaxX, double borderMaxZ, Random random) {
        List<ClaimSnapshot> eligible = new ArrayList<>(claims);
        eligible.removeIf(c -> c.distance(ox, oz) > settings.searchRadius);
        Collections.shuffle(eligible, random);
        int attempts = 0;
        for (ClaimSnapshot claim : eligible) {
            if (attempts >= MAX_DRAWS) break;
            List<Edge> edges = new ArrayList<>();
            // A usable edge must lie no farther than SearchRadius + MaxDistance from the origin.
            double reach = (double) settings.searchRadius + settings.maxDistance;
            for (ClaimArea a : claim.areas()) {
                if (a.boxDistance(ox, oz) > reach) continue;
                for (int i = 0, j = a.vertices() - 1; i < a.vertices(); j = i++) {
                    Edge e = clip(a.x(j), a.z(j), a.x(i), a.z(i), ox, oz, reach);
                    if (e != null) edges.add(e);
                }
            }
            if (edges.isEmpty()) continue;
            for (int i = 0; i < DRAWS_PER_CLAIM && attempts++ < MAX_DRAWS; i++) {
                Edge edge = edges.get(random.nextInt(edges.size()));
                double t = edge.low + random.nextDouble() * (edge.high - edge.low);
                double angle = random.nextDouble() * Math.PI * 2;
                double offset = settings.minDistance + random.nextDouble() * (settings.maxDistance - settings.minDistance);
                int x = (int) Math.floor(edge.x + t * edge.dx + Math.cos(angle) * offset);
                int z = (int) Math.floor(edge.z + t * edge.dz + Math.sin(angle) * offset);
                if (x < -LIMIT || x >= LIMIT || z < -LIMIT || z >= LIMIT) continue;
                double cx = x + 0.5, cz = z + 0.5;
                if (cx < borderMinX || cx >= borderMaxX || cz < borderMinZ || cz >= borderMaxZ) continue;
                double distance = claim.distance(cx, cz);
                // Distance to any closed footprint is 1-Lipschitz. Every point in the landing
                // circle, including the block-center offset or an in-bounds event adjustment,
                // therefore stays outside the footprint, inside the configured distance band
                // and inside the original player-centered radius. Core clips to the border.
                double room = Math.min(settings.searchRadius - Math.hypot(cx - ox, cz - oz),
                        Math.min(distance - settings.minDistance, settings.maxDistance - distance));
                int radius = (int) Math.min(MAX_PATCH, Math.floor(room - EDGE_MARGIN));
                if (radius >= 1) return new Patch(claim.key(), x, z, radius);
            }
        }
        return null;
    }

    private static Edge clip(double ax, double az, double bx, double bz, double ox, double oz, double radius) {
        double dx = bx - ax, dz = bz - az, len2 = dx * dx + dz * dz;
        if (len2 == 0) return null;
        double projection = ((ox - ax) * dx + (oz - az) * dz) / len2;
        double perpendicular = Math.hypot(ax + projection * dx - ox, az + projection * dz - oz);
        if (perpendicular > radius) return null;
        double span = Math.sqrt(Math.max(0, (radius - perpendicular) * (radius + perpendicular) / len2));
        double low = Math.max(0, projection - span), high = Math.min(1, projection + span);
        return low <= high ? new Edge(ax, az, dx, dz, low, high) : null;
    }

}
