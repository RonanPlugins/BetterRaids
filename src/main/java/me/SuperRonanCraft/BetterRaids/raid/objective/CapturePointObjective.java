package me.SuperRonanCraft.BetterRaids.raid.objective;

import java.util.Objects;

/** Attackers accumulate uncontested presence; other states pause rather than erase progress. */
final class CapturePointObjective implements RaidObjective {
    static final String MODE = "CAPTURE_POINT";

    private final ObjectivePoint point;
    private final int duration, radius, verticalTolerance;
    private int progress;
    private Status status = Status.WAITING;

    CapturePointObjective(ObjectivePoint point, int duration, int radius, int verticalTolerance) {
        this.point = Objects.requireNonNull(point, "point");
        if (duration < 1 || radius < 1 || verticalTolerance < 0)
            throw new IllegalArgumentException("Invalid capture-point settings");
        this.duration = duration;
        this.radius = radius;
        this.verticalTolerance = verticalTolerance;
    }

    @Override public String mode() { return MODE; }
    @Override public ObjectivePoint point() { return point; }
    @Override public int radius() { return radius; }
    @Override public int verticalTolerance() { return verticalTolerance; }
    @Override public int progressSeconds() { return progress; }
    @Override public int requiredSeconds() { return duration; }
    @Override public Status status() { return status; }
    @Override public Outcome outcome() { return status == Status.CAPTURED ? Outcome.ATTACKERS_WIN : Outcome.IN_PROGRESS; }

    @Override
    public void advance(int attackers, int defenders, boolean complete) {
        if (attackers < 0 || defenders < 0) throw new IllegalArgumentException("Negative presence count");
        if (isComplete()) return;
        if (!complete) {
            status = Status.INCOMPLETE;
        } else if (attackers == 0) {
            status = defenders == 0 ? Status.WAITING : Status.DEFENDED;
        } else if (defenders > 0) {
            status = Status.CONTESTED;
        } else {
            // Even if several attackers are present, one complete second yields one point.
            progress++;
            status = progress >= duration ? Status.CAPTURED : Status.CAPTURING;
        }
    }
}
