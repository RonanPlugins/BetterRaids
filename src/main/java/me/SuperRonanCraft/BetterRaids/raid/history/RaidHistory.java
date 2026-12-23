package me.SuperRonanCraft.BetterRaids.raid.history;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Bounded on-disk outcome history. The file contains a versioned UTF-8 header and tab-delimited rows;
 * free-form strings are URL-safe Base64 UTF-8 so even tabs/newlines in claim names cannot inject rows.
 * Rows are newest persisted first (not sorted by wall clock, which can move backward).
 * The complete existing file is validated before any compaction or mutation.
 */
public final class RaidHistory {
    private static final String HEADER = "BetterRaidsHistory\t1";
    private static final int MAX_ENTRIES = 10000;
    private final Path file;
    private final int maxEntries;
    private List<RaidResult> entries;

    public RaidHistory(Path file, int maxEntries) throws IOException {
        if (maxEntries < 1 || maxEntries > MAX_ENTRIES)
            throw new IllegalArgumentException("History limit must be in [1, " + MAX_ENTRIES + "]");
        this.file = Objects.requireNonNull(file, "file").toAbsolutePath().normalize();
        this.maxEntries = maxEntries;
        List<RaidResult> loaded = load();
        if (loaded.size() > maxEntries) {
            // Trim only after every row (including the would-be pruned tail) has been validated.
            List<RaidResult> retained = new ArrayList<>(loaded.subList(0, maxEntries));
            persist(retained);
            entries = Collections.unmodifiableList(retained);
        } else entries = Collections.unmodifiableList(loaded);
    }

    /**
     * Append one new result. Existing retained raid IDs are a no-op (false); only return true
     * after atomic durable-file replacement succeeds. IDs pruned by the bounded history are
     * no longer tracked, so callers must never deliberately reuse a session ID.
     */
    public synchronized boolean append(RaidResult result) throws IOException {
        Objects.requireNonNull(result, "result");
        for (RaidResult existing : entries)
            if (existing.raidId.equals(result.raidId)) return false;
        List<RaidResult> next = new ArrayList<>(Math.min(maxEntries, entries.size() + 1));
        next.add(result);
        next.addAll(entries.subList(0, Math.min(maxEntries - 1, entries.size())));
        persist(next);
        entries = Collections.unmodifiableList(next);
        return true;
    }

    /** Immutable newest-first audit snapshot. Subsequent appends cannot mutate earlier results. */
    public synchronized List<RaidResult> recent() {
        return entries;
    }

    private List<RaidResult> load() throws IOException {
        List<RaidResult> loaded = new ArrayList<>();
        if (Files.notExists(file)) return loaded;
        Set<UUID> ids = new HashSet<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            if (!HEADER.equals(reader.readLine())) throw new IllegalArgumentException("Unknown history format");
            String line;
            while ((line = reader.readLine()) != null) {
                if (loaded.size() >= MAX_ENTRIES)
                    throw new IllegalArgumentException("History exceeds the hard entry limit");
                RaidResult result = decode(line);
                if (!ids.add(result.raidId)) throw new IllegalArgumentException("Duplicate raid ID");
                loaded.add(result);
            }
        } catch (IllegalArgumentException | IOException error) {
            throw new IOException("Invalid or unreadable raid history: " + file, error);
        }
        return loaded;
    }

    private void persist(List<RaidResult> next) throws IOException {
        Path directory = file.getParent();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "raid-history-", ".tmp");
        try {
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE);
                 BufferedWriter writer = new BufferedWriter(Channels.newWriter(channel, StandardCharsets.UTF_8.newEncoder(), -1))) {
                writer.write(HEADER);
                writer.newLine();
                for (RaidResult result : next) {
                    writer.write(encode(result));
                    writer.newLine();
                }
                writer.flush();
                channel.force(true);
            }
            // Do not fall back to a non-atomic replacement on filesystems that cannot guarantee it.
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String encode(RaidResult result) throws IOException {
        StringBuilder roster = new StringBuilder();
        for (UUID id : result.participants) {
            if (roster.length() > 0) roster.append(',');
            roster.append(id.toString());
        }
        return String.join("\t", result.raidId.toString(), result.leader.toString(), roster.toString(),
                text(result.claimName), text(result.provider), text(result.mode), text(result.phase),
                text(result.reason), text(result.winner), Long.toString(result.startedAt), Long.toString(result.endedAt));
    }

    private static RaidResult decode(String line) throws IOException {
        String[] fields = line.split("\t", -1);
        if (fields.length != 11) throw new IllegalArgumentException("Incorrect history field count");
        Set<UUID> roster = new LinkedHashSet<>();
        for (String id : fields[2].split(",", -1)) {
            if (!roster.add(uuid(id))) throw new IllegalArgumentException("Duplicate participant");
        }
        return new RaidResult(uuid(fields[0]), uuid(fields[1]), roster, untext(fields[3]),
                untext(fields[4]), untext(fields[5]), untext(fields[6]), untext(fields[7]),
                untext(fields[8]), timestamp(fields[9]), timestamp(fields[10]));
    }

    private static UUID uuid(String value) {
        UUID id = UUID.fromString(value);
        if (!id.toString().equals(value)) throw new IllegalArgumentException("Non-canonical UUID");
        return id;
    }

    private static long timestamp(String value) {
        long timestamp = Long.parseLong(value);
        if (!Long.toString(timestamp).equals(value)) throw new IllegalArgumentException("Non-canonical timestamp");
        return timestamp;
    }

    private static String text(String value) throws IOException {
        ByteBuffer bytes = StandardCharsets.UTF_8.newEncoder().encode(java.nio.CharBuffer.wrap(value));
        byte[] encoded = new byte[bytes.remaining()];
        bytes.get(encoded);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(encoded);
    }

    private static String untext(String value) throws IOException {
        byte[] decoded = Base64.getUrlDecoder().decode(value);
        if (!Base64.getUrlEncoder().withoutPadding().encodeToString(decoded).equals(value))
            throw new IllegalArgumentException("Non-canonical text field");
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(decoded)).toString();
    }
}
