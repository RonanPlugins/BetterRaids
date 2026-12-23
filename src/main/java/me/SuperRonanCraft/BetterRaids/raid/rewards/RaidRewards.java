package me.SuperRonanCraft.BetterRaids.raid.rewards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Immutable, validated reward templates. Does not grant eligibility or dispatch commands. */
public final class RaidRewards {
    private static final String ROOT = "Raids.Rewards";
    private static final String PLAYER = "%player%", UUID_TOKEN = "%uuid%";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Pattern PLACEHOLDER = Pattern.compile("%[^%\\s]+%");
    private static final int MAX_COMMANDS = 20, MAX_LENGTH = 1024;

    private final boolean enabled;
    private final List<String> attackers, defenders;

    private RaidRewards(boolean enabled, List<String> attackers, List<String> defenders) {
        this.enabled = enabled;
        this.attackers = attackers;
        this.defenders = defenders;
    }

    /** Parse and copy settings without retaining any live server configuration. */
    public static RaidRewards configure(Function<String, Object> get, Predicate<String> isSection) {
        Objects.requireNonNull(get, "get");
        Objects.requireNonNull(isSection, "isSection");
        if (get.apply(ROOT) != null && !isSection.test(ROOT))
            throw new IllegalArgumentException("Expected configuration section: " + ROOT);
        Object enabled = get.apply(ROOT + ".Enabled");
        if (enabled != null && !(enabled instanceof Boolean))
            throw new IllegalArgumentException("Expected boolean: " + ROOT + ".Enabled");
        return new RaidRewards(Boolean.TRUE.equals(enabled), templates(get, ROOT + ".Attackers"),
                templates(get, ROOT + ".Defenders"));
    }

    public boolean enabled() {
        return enabled;
    }

    /**
     * Expand only the supported, validated placeholders. Invalid or unavailable player
     * identities receive no commands, even if a template uses only the UUID.
     */
    public List<String> commands(boolean attackersWon, UUID id, String playerName) {
        if (!enabled || id == null || playerName == null || !NAME.matcher(playerName).matches())
            return Collections.emptyList();
        List<String> results = new ArrayList<>();
        for (String template : attackersWon ? attackers : defenders)
            results.add(template.replace(PLAYER, playerName).replace(UUID_TOKEN, id.toString()));
        return Collections.unmodifiableList(results);
    }

    private static List<String> templates(Function<String, Object> get, String path) {
        Object raw = get.apply(path);
        if (raw == null) return Collections.emptyList();
        if (!(raw instanceof List))
            throw new IllegalArgumentException("Expected command list: " + path);
        List<?> items = (List<?>) raw;
        if (items.size() > MAX_COMMANDS)
            throw new IllegalArgumentException("Too many commands (max " + MAX_COMMANDS + "): " + path);
        List<String> result = new ArrayList<>();
        for (Object item : items) {
            if (!(item instanceof String))
                throw new IllegalArgumentException("Expected string command: " + path);
            String template = (String) item;
            if (template.length() > MAX_LENGTH || hasControlCharacters(template))
                throw new IllegalArgumentException("Command too long or contains control characters: " + path);
            template = template.trim();
            if (template.isEmpty() || template.startsWith("/"))
                throw new IllegalArgumentException("Expected nonempty console command without leading slash: " + path);
            Matcher matcher = PLACEHOLDER.matcher(template);
            boolean supported = false;
            while (matcher.find()) {
                String placeholder = matcher.group();
                if (!PLAYER.equals(placeholder) && !UUID_TOKEN.equals(placeholder))
                    throw new IllegalArgumentException("Unsupported reward placeholder " + placeholder + ": " + path);
                supported = true;
            }
            if (!supported)
                throw new IllegalArgumentException("Reward command must contain %player% or %uuid%: " + path);
            result.add(template);
        }
        return Collections.unmodifiableList(result);
    }

    private static boolean hasControlCharacters(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isISOControl(c) || c == '\u2028' || c == '\u2029') return true;
        }
        return false;
    }
}
