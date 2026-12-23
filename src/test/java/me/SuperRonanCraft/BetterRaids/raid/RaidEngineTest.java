package me.SuperRonanCraft.BetterRaids.raid;

import me.SuperRonanCraft.BetterRaids.claims.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.*;
import static org.junit.Assert.*;
import static me.SuperRonanCraft.BetterRaids.raid.RaidRejected.Reason.*;

public class RaidEngineTest {
    private static final long NOW = 1000000L;
    private final UUID world = UUID.randomUUID(), owner = UUID.randomUUID();
    private final RaidActor leader = new RaidActor(UUID.randomUUID(), "leader");
    private final RaidActor guest = new RaidActor(UUID.randomUUID(), "guest");
    private final RaidAnchor anchor = new RaidAnchor(world, 0, 64, 0);

    private ClaimSnapshot claim(RaidActor actor, ClaimRelation relation, String id, UUID ownerId) {
        return new ClaimSnapshot(new ClaimKey(ClaimProvider.TOWNY, world, id), id,
                ClaimSnapshot.Kind.PLAYER_OWNED, actor.id, relation, Collections.singleton(ownerId),
                Collections.emptySet(), Collections.emptySet(),
                Collections.singleton(ClaimArea.blocks(10, 0, 20, 10)));
    }

    private RaidSettings settings() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("Raids.PreparationTime", 10);
        config.set("Raids.Duration", 20);
        config.set("Raids.Objective.CapturePoint.Duration", 5);
        config.set("Raids.MaxAttackers", 2);
        config.set("Raids.Cooldown", 60);
        config.set("Raids.ShieldDuration", 90);
        return new RaidSettings(config);
    }

    @Test public void phaseInvitationsAndRestrictionsSurviveReopening() throws Exception {
        Path file = Files.createTempDirectory("raid-test").resolve("state");
        RaidEngine engine = new RaidEngine(new RaidLedger(file, NOW));
        RaidSettings settings = settings();
        ClaimSnapshot target = claim(leader, ClaimRelation.OUTSIDER, "home", owner);
        RaidSession raid = engine.start(leader, anchor, target, settings, NOW);
        assertEquals(RaidSession.Phase.PREPARING, raid.phase);
        assertEquals(10, raid.remaining(NOW));
        engine.invite(leader.id, guest.id, NOW);
        RaidActor third = new RaidActor(UUID.randomUUID(), "third");
        assertEquals(TEAM_FULL, assertThrows(RaidRejected.class, () -> engine.invite(leader.id, third.id, NOW)).reason);
        assertEquals(CLAIM_BUSY, assertThrows(RaidRejected.class,
                () -> engine.start(third, anchor, claim(third, ClaimRelation.OUTSIDER, "home", owner), settings, NOW)).reason);
        assertEquals(INVALID_TARGET, assertThrows(RaidRejected.class, () -> engine.accept(guest,
                claim(guest, ClaimRelation.MEMBER, "home", owner), NOW)).reason);
        engine.accept(guest, claim(guest, ClaimRelation.OUTSIDER, "home", owner), NOW);
        assertEquals(2, raid.attackers.size());
        RaidActor defender = new RaidActor(owner, "owner");
        engine.defend(raid, defender, claim(defender, ClaimRelation.OWNER, "home", owner), NOW);
        assertEquals(1, raid.defenders.size());
        assertThrows(IllegalStateException.class, () -> engine.activate(raid, NOW));
        engine.activate(raid, raid.preparationEnds);
        assertEquals(RaidSession.Phase.ACTIVE, raid.phase);
        assertEquals(20, raid.remaining(raid.preparationEnds));
        RaidLedger crash = new RaidLedger(file, raid.preparationEnds);
        assertEquals(raid.ends + 60000, crash.cooldown(leader.id));
        assertEquals(raid.ends + 90000, crash.shield(target.key()));
        engine.end(raid, raid.preparationEnds + 1000);
        assertTrue(engine.all().isEmpty());
        RaidLedger recovered = new RaidLedger(file, raid.preparationEnds + 1000);
        assertEquals(raid.preparationEnds + 61000, recovered.cooldown(guest.id));
        assertEquals(raid.preparationEnds + 91000, recovered.shield(target.key()));
        RaidEngine afterRestart = new RaidEngine(recovered);
        assertEquals(COOLDOWN, assertThrows(RaidRejected.class,
                () -> afterRestart.start(leader, anchor, target, settings, raid.preparationEnds + 1000)).reason);
        assertEquals(SHIELDED, assertThrows(RaidRejected.class,
                () -> afterRestart.start(third, anchor, claim(third, ClaimRelation.OUTSIDER, "home", owner), settings, raid.preparationEnds + 1000)).reason);
    }

    @Test public void cancellationBeforeActivationDoesNotShieldAndExpiredInviteIsRejected() throws Exception {
        Path file = Files.createTempDirectory("raid-test").resolve("state");
        RaidEngine engine = new RaidEngine(new RaidLedger(file, NOW));
        ClaimSnapshot target = claim(leader, ClaimRelation.OUTSIDER, "home", owner);
        RaidSession raid = engine.start(leader, anchor, target, settings(), NOW);
        engine.invite(leader.id, guest.id, NOW);
        assertEquals(PREPARATION_ENDED, assertThrows(RaidRejected.class, () -> engine.accept(guest,
                claim(guest, ClaimRelation.OUTSIDER, "home", owner), raid.preparationEnds)).reason);
        assertFalse(engine.validAttacker(raid, claim(leader, ClaimRelation.OUTSIDER, "home", guest.id), leader.id));
        engine.end(raid, NOW + 1000);
        RaidLedger reopened = new RaidLedger(file, NOW + 1000);
        assertEquals(0, reopened.shield(target.key()));
        assertEquals(NOW + 61000, reopened.cooldown(leader.id));
        assertNull(engine.invitation(guest.id));
    }

    @Test public void nearestTargetFailsClosedOnMembershipBlacklistOverlapAndTie() {
        RaidSettings settings = settings();
        ClaimSnapshot eligible = claim(leader, ClaimRelation.OUTSIDER, "home", owner);
        assertEquals(eligible, RaidTargetPolicy.nearest(Collections.singletonList(eligible), anchor, settings));
        for (ClaimRelation relation : ClaimRelation.values())
            assertEquals(relation == ClaimRelation.OUTSIDER,
                    RaidTargetPolicy.eligible(claim(leader, relation, "home", owner), settings));
        assertNull(RaidTargetPolicy.nearest(Arrays.asList(eligible, claim(leader, ClaimRelation.OUTSIDER, "other", owner)), anchor, settings));
        assertNull(RaidTargetPolicy.nearest(Collections.singletonList(eligible), new RaidAnchor(world, 10, 64, 2), settings));
        YamlConfiguration config = new YamlConfiguration();
        config.set("Raids.Blacklist", Collections.singletonList("Towny:HOME"));
        assertFalse(RaidTargetPolicy.eligible(eligible, new RaidSettings(config)));
    }

    @Test public void corruptStorageOrFailedWriteDoesNotPublishSession() throws Exception {
        Path directory = Files.createTempDirectory("raid-test");
        Path file = directory.resolve("state");
        Files.write(file, Collections.singletonList("bad=value"));
        assertThrows(java.io.IOException.class, () -> new RaidLedger(file, NOW));
        Files.delete(file);
        RaidEngine engine = new RaidEngine(new RaidLedger(file, NOW));
        Files.delete(directory);
        Files.write(directory, new byte[]{1});
        assertThrows(java.io.IOException.class,
                () -> engine.start(leader, anchor, claim(leader, ClaimRelation.OUTSIDER, "home", owner), settings(), NOW));
        assertTrue(engine.all().isEmpty());
    }

    @Test public void objectivesCannotAdvanceInPreparationAndTimeoutBeatsCapture() throws Exception {
        Path file = Files.createTempDirectory("raid-objective-test").resolve("state");
        RaidEngine engine = new RaidEngine(new RaidLedger(file, NOW));
        RaidSession raid = engine.start(leader, anchor, claim(leader, ClaimRelation.OUTSIDER, "home", owner), settings(), NOW);
        assertEquals(RaidSession.Side.NONE, raid.timeout().winner);
        assertNull(engine.advanceObjective(raid, 1, 0, true, NOW));
        assertEquals(0, raid.objective.progressSeconds());
        engine.activate(raid, raid.preparationEnds);
        assertEquals(RaidSession.Side.DEFENDERS, raid.timeout().winner);
        for (int i = 0; i < 4; i++)
            assertNull(engine.advanceObjective(raid, 1, 0, true, raid.preparationEnds + 1000L * (i + 1)));
        assertEquals(4, raid.objective.progressSeconds());
        assertEquals(RaidSession.End.DEFENDED, engine.advanceObjective(raid, 1, 0, true, raid.ends));
        assertEquals(4, raid.objective.progressSeconds());
    }

    @Test public void captureWinsAndFinalizesExistingCooldownAndShield() throws Exception {
        Path file = Files.createTempDirectory("raid-objective-test").resolve("state");
        RaidEngine engine = new RaidEngine(new RaidLedger(file, NOW));
        RaidSession raid = engine.start(leader, anchor, claim(leader, ClaimRelation.OUTSIDER, "home", owner), settings(), NOW);
        engine.activate(raid, raid.preparationEnds);
        assertNull(engine.advanceObjective(raid, 1, 1, true, raid.preparationEnds + 1000));
        assertNull(engine.advanceObjective(raid, 1, 0, false, raid.preparationEnds + 2000));
        assertEquals(0, raid.objective.progressSeconds());
        for (int i = 0; i < 4; i++)
            assertNull(engine.advanceObjective(raid, 1, 0, true, raid.preparationEnds + 3000 + i * 1000L));
        long ended = raid.preparationEnds + 7000;
        RaidSession.End result = engine.advanceObjective(raid, 1, 0, true, ended);
        assertTrue(result != null);
        assertEquals(RaidSession.Side.ATTACKERS, result.winner);
        engine.end(raid, ended);
        assertNull(engine.advanceObjective(raid, 1, 0, true, ended + 1000));
        assertTrue(engine.all().isEmpty());
        RaidLedger reopened = new RaidLedger(file, ended);
        assertEquals(ended + 60000, reopened.cooldown(leader.id));
        assertEquals(ended + 90000, reopened.shield(raid.target.key()));
    }

    @Test public void observationsRejectMissingStaleAndChangedRoster() throws Exception {
        Path file = Files.createTempDirectory("raid-observation-test").resolve("state");
        RaidEngine engine = new RaidEngine(new RaidLedger(file, NOW));
        RaidSession raid = engine.start(leader, anchor, claim(leader, ClaimRelation.OUTSIDER, "home", owner), settings(), NOW);
        RaidActor defender = new RaidActor(owner, "owner");
        engine.defend(raid, defender, claim(defender, ClaimRelation.OWNER, "home", owner), NOW);
        RaidObservation observation = new RaidObservation(raid, 0L);
        Object leaderConnection = new Object();
        observation.record(leader.id, leaderConnection, true);
        observation.record(UUID.randomUUID(), null, false);
        assertNull(observation.complete(raid, 1000000000L));
        observation.record(defender.id, null, false);
        assertFalse(observation.ready(100000000L));
        assertNull(observation.complete(raid, 100000000L));
        assertTrue(observation.ready(1000000000L));
        assertTrue(observation.complete(raid, 1000000000L).get(leader.id).present);
        assertEquals(leaderConnection, observation.complete(raid, 1000000000L).get(leader.id).connection);
        assertFalse(observation.complete(raid, 1000000000L).get(defender.id).present);
        assertNull(observation.complete(raid, 3000000000L));
        engine.leave(raid, defender.id);
        assertNull(observation.complete(raid, 1000000000L));
    }

    @Test public void objectiveConfigurationEnablesDefaultsAndRejectsInvalidModeOrDuration() {
        YamlConfiguration config = new YamlConfiguration();
        RaidSettings defaults = new RaidSettings(config);
        assertTrue(defaults.valid());
        assertTrue(defaults.bossBar);
        assertEquals(30, defaults.objective(anchor).requiredSeconds());
        config.set("Raids.Objective.Mode", "unknown");
        assertFalse(new RaidSettings(config).valid());
        config.set("Raids.Objective.Mode", "CAPTURE_POINT");
        config.set("Raids.Duration", 30);
        assertFalse(new RaidSettings(config).valid());
        config.set("Raids.Objective.CapturePoint.Duration", 5);
        config.set("Raids.BossBar", false);
        RaidSettings custom = new RaidSettings(config);
        assertTrue(custom.valid());
        assertFalse(custom.bossBar);
        assertEquals(5, custom.objective(anchor).requiredSeconds());
    }
}
