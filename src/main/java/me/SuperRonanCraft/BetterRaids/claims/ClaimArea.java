package me.SuperRonanCraft.BetterRaids.claims;

/** Immutable horizontal polygon. Rectangles use continuous block edges. Distance treats the boundary as closed. */
public final class ClaimArea {
    private final double[] x, z;
    private final double minX, maxX, minZ, maxZ;

    public ClaimArea(double[] x, double[] z) {
        if (x.length != z.length || x.length < 3)
            throw new IllegalArgumentException("A polygon must have at least three vertices");
        this.x = x.clone();
        this.z = z.clone();
        double xl = Double.POSITIVE_INFINITY, xh = Double.NEGATIVE_INFINITY;
        double zl = Double.POSITIVE_INFINITY, zh = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < x.length; i++) {
            if (!Double.isFinite(this.x[i]) || !Double.isFinite(this.z[i]))
                throw new IllegalArgumentException("Non-finite claim vertex");
            xl = Math.min(xl, this.x[i]); xh = Math.max(xh, this.x[i]);
            zl = Math.min(zl, this.z[i]); zh = Math.max(zh, this.z[i]);
        }
        minX = xl; maxX = xh; minZ = zl; maxZ = zh;
    }

    public static ClaimArea rectangle(double x1, double z1, double x2, double z2) {
        return new ClaimArea(new double[]{x1, x2, x2, x1}, new double[]{z1, z1, z2, z2});
    }

    public double boxDistance(double px, double pz) {
        return Math.hypot(Math.max(0, Math.max(minX - px, px - maxX)),
                Math.max(0, Math.max(minZ - pz, pz - maxZ)));
    }

    public double distance(double px, double pz) {
        boolean inside = false;
        double nearest = Double.POSITIVE_INFINITY;
        for (int i = 0, j = x.length - 1; i < x.length; j = i++) {
            if ((z[i] > pz) != (z[j] > pz)
                    && px < (x[j] - x[i]) * (pz - z[i]) / (z[j] - z[i]) + x[i]) inside = !inside;
            nearest = Math.min(nearest, segmentDistance(px, pz, x[j], z[j], x[i], z[i]));
        }
        return inside ? 0 : nearest;
    }

    public int vertices() { return x.length; }
    public double x(int index) { return x[index]; }
    public double z(int index) { return z[index]; }

    /** Inclusive block corners, converted to a continuous footprint. */
    public static ClaimArea blocks(double x1, double z1, double x2, double z2) {
        return rectangle(Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2) + 1, Math.max(z1, z2) + 1);
    }

    private static double segmentDistance(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, len2 = dx * dx + dz * dz;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / len2));
        return Math.hypot(px - ax - t * dx, pz - az - t * dz);
    }
}
