package me.SuperRonanCraft.BetterRaids.raid;

import me.SuperRonanCraft.BetterRaids.claims.ClaimKey;
import me.SuperRonanCraft.BetterRaids.claims.ClaimProvider;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

/**
 * Local deadline ledger. Commit a replacement before publishing state; never loosen a restriction
 * if saving fails. Active raid sessions are deliberately not resumed after a restart.
 */
final class RaidLedger {
    private final Path file;
    private Map<String, Long> deadlines;

    RaidLedger(Path file, long now) throws IOException {
        this.file = file;
        deadlines = new HashMap<>();
        if (Files.notExists(file)) return;
        Properties data = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            data.load(reader);
            if (!"1".equals(data.getProperty("format")))
                throw new IllegalArgumentException("Missing or unsupported ledger format");
            data.remove("format");
            for (String key : data.stringPropertyNames()) {
                validateKey(key);
                long value = Long.parseLong(data.getProperty(key));
                if (value < 0) throw new IllegalArgumentException("Negative deadline");
                if (value > now) deadlines.put(key, value);
            }
        } catch (IllegalArgumentException error) {
            throw new IOException("Invalid raid deadline ledger: " + file, error);
        }
    }

    long cooldown(UUID actor) { return deadlines.getOrDefault(cooldownKey(actor), 0L); }
    long shield(ClaimKey claim) { return deadlines.getOrDefault(shieldKey(claim), 0L); }

    void reserveAttacker(UUID actor, long deadline, long now) throws IOException {
        Map<String, Long> next = new HashMap<>(deadlines);
        next.put(cooldownKey(actor), deadline);
        commit(next, now);
    }

    void reserveShield(ClaimKey claim, long deadline, long now) throws IOException {
        Map<String, Long> next = new HashMap<>(deadlines);
        next.put(shieldKey(claim), deadline);
        commit(next, now);
    }

    void finish(RaidSession raid, long now) throws IOException {
        Map<String, Long> next = new HashMap<>(deadlines);
        for (UUID actor : raid.attackers.keySet())
            next.put(cooldownKey(actor), now + raid.settings.cooldown * 1000L);
        if (raid.phase == RaidSession.Phase.ACTIVE)
            next.put(shieldKey(raid.target.key()), now + raid.settings.shield * 1000L);
        commit(next, now);
    }

    private void commit(Map<String, Long> next, long now) throws IOException {
        next.values().removeIf(deadline -> deadline <= now);
        if (next.equals(deadlines)) return;
        Path directory = file.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "raid-state-", ".tmp");
        try {
            Properties data = new Properties();
            data.setProperty("format", "1");
            next.forEach((key, value) -> data.setProperty(key, value.toString()));
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE);
                 Writer writer = Channels.newWriter(channel, StandardCharsets.UTF_8.newEncoder(), -1)) {
                data.store(writer, "BetterRaids internal deadline ledger (epoch milliseconds)");
                writer.flush();
                channel.force(true);
            }
            // A filesystem without atomic replacement cannot safely publish this ledger.
            Files.move(temporary, file.toAbsolutePath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            deadlines = next;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String cooldownKey(UUID actor) { return "cooldown." + actor; }

    private static String shieldKey(ClaimKey claim) {
        return "shield." + claim.provider().name() + "." + claim.worldId() + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(claim.id().getBytes(StandardCharsets.UTF_8));
    }

    private static void validateKey(String key) {
        String[] parts = key.split("\\.", -1);
        if (parts.length == 2 && "cooldown".equals(parts[0])) {
            UUID.fromString(parts[1]);
        } else if (parts.length == 4 && "shield".equals(parts[0])) {
            ClaimProvider.valueOf(parts[1]);
            UUID.fromString(parts[2]);
            if (Base64.getUrlDecoder().decode(parts[3]).length == 0)
                throw new IllegalArgumentException("Empty claim ID");
        } else throw new IllegalArgumentException("Unknown deadline key");
    }
}
