package me.SuperRonanCraft.BetterRaids.raid.objective;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

/** Built-in mode registry. Each configured factory creates an independent state machine for every raid. */
public final class RaidObjectives {
    /** Immutable, validated settings for a mode. Holds no live server configuration. */
    public interface Configured {
        String mode();
        RaidObjective create(ObjectivePoint point);
    }

    @FunctionalInterface
    private interface Configurator {
        Configured configure(Options options, int activeDuration);
    }

    private static final Map<String, Configurator> MODES;
    static {
        Map<String, Configurator> modes = new LinkedHashMap<>();
        modes.put(CapturePointObjective.MODE, CapturePointConfiguration::configure);
        MODES = Collections.unmodifiableMap(modes);
    }

    private RaidObjectives() { }

    public static boolean supported(String mode) {
        return MODES.containsKey(normalize(mode));
    }

    /**
     * Resolve and validate only the selected mode. The caller supplies read access
     * (for example Bukkit's config::get and config::isConfigurationSection); settings
     * returned by this method have no dependency on Bukkit or the reader.
     */
    public static Configured configure(Function<String, Object> get, Predicate<String> isSection,
                                       int activeDuration) {
        Options options = new Options(get, isSection);
        options.requireSection("Raids.Objective");
        String mode = options.string("Raids.Objective.Mode", CapturePointObjective.MODE);
        Configurator factory = MODES.get(normalize(mode));
        if (factory == null) throw new IllegalArgumentException("Unsupported raid objective: " + mode);
        return factory.configure(options, activeDuration);
    }

    private static String normalize(String mode) {
        return mode == null ? "" : mode.trim().toUpperCase(Locale.ROOT).replace('-', '_');
    }

    /** Strict, dependency-free reader used only while constructing a configured mode. */
    static final class Options {
        private final Function<String, Object> get;
        private final Predicate<String> isSection;

        Options(Function<String, Object> get, Predicate<String> isSection) {
            this.get = Objects.requireNonNull(get, "get");
            this.isSection = Objects.requireNonNull(isSection, "isSection");
        }

        void requireSection(String path) {
            if (get.apply(path) != null && !isSection.test(path))
                throw new IllegalArgumentException("Expected configuration section: " + path);
        }

        String string(String path, String fallback) {
            Object value = get.apply(path);
            if (value == null) return fallback;
            if (!(value instanceof String)) throw new IllegalArgumentException("Expected string: " + path);
            return (String) value;
        }

        int integer(String path, int fallback) {
            Object value = get.apply(path);
            if (value == null) return fallback;
            if (!(value instanceof Integer)) throw new IllegalArgumentException("Expected integer: " + path);
            return (Integer) value;
        }
    }
}
