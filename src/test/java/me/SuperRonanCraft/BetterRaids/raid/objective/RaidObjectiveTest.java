package me.SuperRonanCraft.BetterRaids.raid.objective;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static me.SuperRonanCraft.BetterRaids.raid.objective.RaidObjective.Status.*;
import static org.junit.Assert.*;

public class RaidObjectiveTest {
    private final UUID world = UUID.randomUUID();

    private RaidObjective create() {
        return new CapturePointObjective(new ObjectivePoint(world, 10, 64, 20), 3, 5, 2);
    }

    @Test
    public void onlyFreshUncontestedPresenceAdvancesAndAllPausesPreserveProgress() {
        RaidObjective objective = create();
        assertEquals(WAITING, objective.status());
        objective.advance(5, 0, true);
        assertEquals(CAPTURING, objective.status());
        assertEquals(1, objective.progressSeconds());

        objective.advance(2, 1, true);
        assertEquals(CONTESTED, objective.status());
        objective.advance(0, 4, true);
        assertEquals(DEFENDED, objective.status());
        objective.advance(0, 0, true);
        assertEquals(WAITING, objective.status());
        objective.advance(1, 0, false); // Unavailable defender/entity sample; no credit.
        assertEquals(INCOMPLETE, objective.status());
        assertEquals(1, objective.progressSeconds());

        objective.advance(1, 0, true);
        assertEquals(2, objective.progressSeconds());
        assertFalse(objective.isComplete());
        assertEquals(RaidObjective.Outcome.IN_PROGRESS, objective.outcome());
        objective.advance(1, 0, true);
        assertTrue(objective.isComplete());
        assertEquals(RaidObjective.Outcome.ATTACKERS_WIN, objective.outcome());
        assertEquals(CAPTURED, objective.status());
        assertEquals(3, objective.progressSeconds());

        objective.advance(0, 1, true); // Captured is terminal.
        objective.advance(5, 0, true);
        assertEquals(CAPTURED, objective.status());
        assertEquals(3, objective.progressSeconds());
    }

    @Test
    public void spatialBoundsRequireMatchingWorldAndVerticalTolerance() {
        RaidObjective objective = create();
        assertTrue(objective.contains(world, 10, 64, 20));
        assertTrue(objective.contains(world, 13, 66, 24));
        ObjectiveZone zone = objective.zone();
        assertTrue(zone.contains(world, 13, 66, 24));
        assertFalse(zone.contains(world, 13, 66.1, 24));
        assertTrue(objective.contains(world, 10, 62, 20));
        assertFalse(objective.contains(world, 13.001, 64, 24));
        assertFalse(objective.contains(world, 10, 66.001, 20));
        assertFalse(objective.contains(world, 10, 61.999, 20));
        assertFalse(objective.contains(UUID.randomUUID(), 10, 64, 20));
        assertFalse(objective.contains(null, 10, 64, 20));
        assertFalse(objective.contains(world, Double.NaN, 64, 20));
        assertFalse(objective.contains(world, 10, Double.POSITIVE_INFINITY, 20));
    }

    @Test
    public void registryResolvesModesAndMakesSeparateStatePerRaid() {
        assertTrue(RaidObjectives.supported(" CAPTURE-POINT "));
        assertTrue(RaidObjectives.supported("CAPTURE_POINT"));
        assertFalse(RaidObjectives.supported("missing"));
        assertFalse(RaidObjectives.supported(null));

        RaidObjective first = create();
        Map<String, Object> config = new HashMap<>();
        config.put("Raids.Objective.Mode", "CAPTURE-POINT");
        config.put("Raids.Objective.CapturePoint.Duration", 3);
        config.put("Raids.Objective.CapturePoint.VerticalTolerance", 2);
        RaidObjective second = configure(config, 5).create(first.point());
        first.advance(1, 0, true);
        assertEquals("CAPTURE_POINT", second.mode());
        assertEquals(1, first.progressSeconds());
        assertEquals(0, second.progressSeconds());
        assertEquals(WAITING, second.status());
        assertEquals(3, second.requiredSeconds());
        assertEquals(5, second.radius());
        assertEquals(2, second.verticalTolerance());
    }

    @Test
    public void invalidCaptureStateAndCoordinatesAreRejected() {
        ObjectivePoint point = new ObjectivePoint(world, 0, 64, 0);
        assertThrows(IllegalArgumentException.class, () -> new CapturePointObjective(point, 0, 5, 2));
        assertThrows(IllegalArgumentException.class, () -> new CapturePointObjective(point, 3, 0, 2));
        assertThrows(IllegalArgumentException.class, () -> new CapturePointObjective(point, 3, 5, -1));
        assertThrows(IllegalArgumentException.class, () -> new ObjectivePoint(world, Double.NaN, 64, 0));
    }

    @Test
    public void selectedModeOwnsConfigurationAndConfiguredFactoryKeepsImmutableValues() {
        Map<String, Object> config = new HashMap<>();
        config.put("Raids.Objective", new HashMap<>());
        config.put("Raids.Objective.Mode", "capture-point");
        config.put("Raids.Objective.CapturePoint", new HashMap<>());
        config.put("Raids.Objective.CapturePoint.Duration", 13);
        config.put("Raids.Objective.CapturePoint.Radius", 9);
        config.put("OtherMode", "invalid but ignored");

        RaidObjectives.Configured configured = configure(config, 20);
        config.put("Raids.Objective.CapturePoint.Duration", 19);
        config.put("Raids.Objective.CapturePoint.Radius", 3);
        RaidObjective first = configured.create(new ObjectivePoint(world, 0, 64, 0));
        RaidObjective second = configured.create(new ObjectivePoint(world, 0, 64, 0));
        first.advance(1, 0, true);
        assertEquals("CAPTURE_POINT", configured.mode());
        assertEquals(13, first.requiredSeconds());
        assertEquals(9, first.radius());
        assertEquals(4, first.verticalTolerance());
        assertEquals(0, second.progressSeconds());

        RaidObjective defaults = configure(new HashMap<>(), 900).create(first.point());
        assertEquals(30, defaults.requiredSeconds());
        assertEquals(5, defaults.radius());

        config.put("Raids.Objective.CapturePoint.Duration", 20);
        assertThrows(IllegalArgumentException.class, () -> configure(config, 20));
        config.put("Raids.Objective.CapturePoint.Duration", 1.0);
        assertThrows(IllegalArgumentException.class, () -> configure(config, 20));
        config.put("Raids.Objective.CapturePoint.Duration", 1);
        config.put("Raids.Objective.CapturePoint.Radius", 33);
        assertThrows(IllegalArgumentException.class, () -> configure(config, 20));
        config.put("Raids.Objective.CapturePoint.Radius", 1);
        config.put("Raids.Objective.CapturePoint.VerticalTolerance", 0);
        assertThrows(IllegalArgumentException.class, () -> configure(config, 20));
        config.put("Raids.Objective.CapturePoint.VerticalTolerance", 1);
        assertEquals(1, configure(config, 20).create(first.point()).verticalTolerance());

        config.put("Raids.Objective.CapturePoint", "not a section");
        assertThrows(IllegalArgumentException.class, () -> configure(config, 20));
        config.put("Raids.Objective.Mode", "unimplemented");
        assertThrows(IllegalArgumentException.class, () -> configure(config, 20));
        config.put("Raids.Objective.Mode", true);
        assertThrows(IllegalArgumentException.class, () -> configure(config, 20));
        config.put("Raids.Objective", "not a section");
        assertThrows(IllegalArgumentException.class, () -> configure(config, 20));
    }

    private static RaidObjectives.Configured configure(Map<String, Object> config, int duration) {
        return RaidObjectives.configure(config::get, path -> config.get(path) instanceof Map, duration);
    }
}
