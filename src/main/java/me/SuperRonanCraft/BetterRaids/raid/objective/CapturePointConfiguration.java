package me.SuperRonanCraft.BetterRaids.raid.objective;

/** Capture-mode settings and validation are separate from the common raid configuration. */
final class CapturePointConfiguration implements RaidObjectives.Configured {
    private static final String PATH = "Raids.Objective.CapturePoint";
    private final int duration, radius, verticalTolerance;

    private CapturePointConfiguration(int duration, int radius, int verticalTolerance) {
        this.duration = duration;
        this.radius = radius;
        this.verticalTolerance = verticalTolerance;
    }

    static CapturePointConfiguration configure(RaidObjectives.Options options, int activeDuration) {
        options.requireSection(PATH);
        int duration = options.integer(PATH + ".Duration", 30);
        int radius = options.integer(PATH + ".Radius", 5);
        int verticalTolerance = options.integer(PATH + ".VerticalTolerance", 4);
        if (duration < 1 || duration >= activeDuration)
            throw new IllegalArgumentException(PATH + ".Duration must be at least 1 and less than Raids.Duration");
        if (radius < 1 || radius > 32 || verticalTolerance < 1 || verticalTolerance > 32)
            throw new IllegalArgumentException(PATH + " radius and vertical tolerance must be 1-32");
        return new CapturePointConfiguration(duration, radius, verticalTolerance);
    }

    @Override public String mode() { return CapturePointObjective.MODE; }

    @Override
    public RaidObjective create(ObjectivePoint point) {
        return new CapturePointObjective(point, duration, radius, verticalTolerance);
    }
}
