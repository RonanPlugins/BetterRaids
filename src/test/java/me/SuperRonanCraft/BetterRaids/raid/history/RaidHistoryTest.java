package me.SuperRonanCraft.BetterRaids.raid.history;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.*;

public class RaidHistoryTest {
    private final UUID leader = UUID.randomUUID(), guest = UUID.randomUUID();

    private RaidResult result(String name, long start, long end) {
        return new RaidResult(UUID.randomUUID(), leader, new HashSet<>(Arrays.asList(leader, guest)),
                name, "BetterClaims", "CAPTURE_POINT", "ACTIVE", "DEFENDED", "DEFENDERS", start, end);
    }

    @Test
    public void persistsAndReloadsExactImmutableAuditData() throws Exception {
        Path file = Files.createTempDirectory("raid-history-test").resolve("results");
        RaidHistory history = new RaidHistory(file, 10);
        assertTrue(history.recent().isEmpty());
        assertFalse(Files.exists(file));
        Set<UUID> roster = new HashSet<>(Arrays.asList(leader, guest));
        RaidResult recorded = new RaidResult(UUID.randomUUID(), leader, roster,
                "Caf\u00e9\t\u6c34\n=claim\\", "Towny", "CAPTURE_POINT", "ACTIVE", "SURRENDERED",
                "DEFENDERS", 1, 1234);
        roster.clear();
        assertTrue(recorded.participants.contains(leader));
        assertThrows(UnsupportedOperationException.class, () -> recorded.participants.clear());
        assertTrue(history.append(recorded));
        List<RaidResult> originalView = history.recent();
        assertThrows(UnsupportedOperationException.class, () -> originalView.clear());
        assertTrue(history.append(result("other claim", 1234, 2000)));
        assertEquals(1, originalView.size()); // The earlier audit view cannot be mutated by appends.

        List<RaidResult> reopened = new RaidHistory(file, 10).recent();
        assertEquals(2, reopened.size());
        RaidResult loaded = reopened.get(1);
        assertEquals(recorded.raidId, loaded.raidId);
        assertEquals(recorded.leader, loaded.leader);
        assertEquals(recorded.participants, loaded.participants);
        assertEquals(recorded.claimName, loaded.claimName);
        assertEquals(recorded.provider, loaded.provider);
        assertEquals(recorded.mode, loaded.mode);
        assertEquals(recorded.phase, loaded.phase);
        assertEquals(recorded.reason, loaded.reason);
        assertEquals(recorded.winner, loaded.winner);
        assertEquals(recorded.startedAt, loaded.startedAt);
        assertEquals(recorded.endedAt, loaded.endedAt);
    }

    @Test
    public void retainsNewestWritesRejectsDuplicateWithoutRewriteAndCompactsOnLowerLimit() throws Exception {
        Path file = Files.createTempDirectory("raid-history-test").resolve("results");
        RaidHistory history = new RaidHistory(file, 2);
        RaidResult first = result("first", 10, 20);
        RaidResult second = result("second", 20, 30);
        RaidResult third = result("clock moved back", 5, 6);
        assertTrue(history.append(first));
        assertTrue(history.append(second));
        assertTrue(history.append(third));
        assertEquals(third.raidId, history.recent().get(0).raidId);
        assertEquals(second.raidId, history.recent().get(1).raidId);
        Files.setLastModifiedTime(file, FileTime.fromMillis(1000));
        FileTime prior = Files.getLastModifiedTime(file);
        assertFalse(history.append(second));
        assertEquals(prior, Files.getLastModifiedTime(file));
        assertEquals(third.raidId, history.recent().get(0).raidId);
        RaidHistory lowered = new RaidHistory(file, 1);
        assertEquals(1, lowered.recent().size());
        assertEquals(third.raidId, lowered.recent().get(0).raidId);
        assertEquals(1, new RaidHistory(file, 10).recent().size());
    }

    @Test
    public void malformedFileIsRejectedWithoutCompactionOrOverwrite() throws Exception {
        Path file = Files.createTempDirectory("raid-history-test").resolve("results");
        RaidHistory history = new RaidHistory(file, 2);
        assertTrue(history.append(result("first", 1, 2)));
        assertTrue(history.append(result("second", 2, 3)));
        List<String> rows = Files.readAllLines(file, StandardCharsets.UTF_8);
        List<String> corrupt = new ArrayList<>(rows);
        corrupt.add(rows.get(1)); // Duplicate ID in the tail; lower limit must not hide corruption.
        Files.write(file, corrupt, StandardCharsets.UTF_8);
        byte[] before = Files.readAllBytes(file);
        assertThrows(IOException.class, () -> new RaidHistory(file, 1));
        assertTrue(Arrays.equals(before, Files.readAllBytes(file)));

        Files.write(file, Arrays.asList(rows.get(0), "not a result row"), StandardCharsets.UTF_8);
        before = Files.readAllBytes(file);
        assertThrows(IOException.class, () -> new RaidHistory(file, 2));
        assertTrue(Arrays.equals(before, Files.readAllBytes(file)));

        Files.write(file, "unsupported header\n".getBytes(StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> new RaidHistory(file, 2));
    }

    @Test
    public void failureToReplaceHistoryDoesNotPublishNewEntries() throws Exception {
        Path file = Files.createTempDirectory("raid-history-test").resolve("results");
        RaidHistory history = new RaidHistory(file, 2);
        RaidResult first = result("first", 1, 2);
        assertTrue(history.append(first));
        // A non-empty directory cannot be atomically replaced by the temporary regular file.
        Files.delete(file);
        Files.createDirectory(file);
        Files.write(file.resolve("keep"), new byte[]{1});
        assertThrows(IOException.class, () -> history.append(result("not saved", 2, 3)));
        assertEquals(1, history.recent().size());
        assertEquals(first.raidId, history.recent().get(0).raidId);
        assertTrue(Files.exists(file.resolve("keep")));
    }

    @Test
    public void validatesBoundsAndRejectsInvalidResultData() throws Exception {
        Path file = Files.createTempDirectory("raid-history-test").resolve("results");
        assertThrows(IllegalArgumentException.class, () -> new RaidHistory(file, 0));
        assertThrows(IllegalArgumentException.class, () -> new RaidHistory(file, 10001));
        assertThrows(IllegalArgumentException.class, () -> result(" ", 1, 2));
        assertThrows(IllegalArgumentException.class, () -> result("name", 2, 1));
        assertThrows(IllegalArgumentException.class, () -> result("name", -1, 1));
        assertThrows(IllegalArgumentException.class, () -> new RaidResult(UUID.randomUUID(), leader,
                Collections.singleton(guest), "name", "Towny", "CAPTURE_POINT", "ACTIVE",
                "DEFENDED", "DEFENDERS", 0, 1));
        assertTrue(new RaidHistory(file, 10000).recent().isEmpty());
    }
}
