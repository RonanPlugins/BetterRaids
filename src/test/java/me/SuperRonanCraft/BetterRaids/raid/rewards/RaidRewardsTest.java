package me.SuperRonanCraft.BetterRaids.raid.rewards;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class RaidRewardsTest {
    private static final String ROOT = "Raids.Rewards";
    private static final UUID ID = UUID.fromString("12345678-1234-5678-1234-567812345678");

    private static RaidRewards configure(Map<String, Object> settings) {
        return RaidRewards.configure(settings::get, path -> settings.get(path) instanceof Map);
    }

    private static Map<String, Object> enabled() {
        Map<String, Object> settings = new HashMap<>();
        settings.put(ROOT + ".Enabled", true);
        return settings;
    }

    @Test
    public void defaultsAndDisabledRewardsNeverRenderCommands() {
        Map<String, Object> settings = new HashMap<>();
        RaidRewards defaults = configure(settings);
        assertFalse(defaults.enabled());
        assertTrue(defaults.commands(true, ID, "winner").isEmpty());
        settings.put(ROOT + ".Attackers", Collections.singletonList("give %player% diamond 1"));
        assertTrue(configure(settings).commands(true, ID, "winner").isEmpty());
        settings.put(ROOT + ".Enabled", true);
        assertTrue(configure(settings).enabled());
        assertEquals(Collections.singletonList("give winner diamond 1"), configure(settings).commands(true, ID, "winner"));
        assertTrue(configure(settings).commands(false, ID, "winner").isEmpty());
    }

    @Test
    public void expandsRepeatedPlaceholdersAndSeparatesSidesWithImmutableCopies() {
        Map<String, Object> settings = enabled();
        List<String> attackers = new ArrayList<>(Arrays.asList(
                " give %player% diamond 1 ", "reward %uuid% %player% %uuid%", "tell %player% 100% bonus"));
        settings.put(ROOT + ".Attackers", attackers);
        settings.put(ROOT + ".Defenders", Collections.singletonList("give %player% emerald 2"));
        RaidRewards rewards = configure(settings);
        attackers.clear();
        settings.put(ROOT + ".Enabled", false);
        List<String> actual = rewards.commands(true, ID, "Hero_42");
        assertEquals(Arrays.asList("give Hero_42 diamond 1",
                "reward " + ID + " Hero_42 " + ID, "tell Hero_42 100% bonus"), actual);
        assertEquals(Collections.singletonList("give Hero_42 emerald 2"), rewards.commands(false, ID, "Hero_42"));
        assertThrows(UnsupportedOperationException.class, () -> actual.add("say unexpected"));
        assertTrue(rewards.enabled());
    }

    @Test
    public void missingOrInvalidIdentitiesFailClosedEvenWithUuidOnlyTemplates() {
        Map<String, Object> settings = enabled();
        settings.put(ROOT + ".Attackers", Collections.singletonList("reward %uuid%"));
        RaidRewards rewards = configure(settings);
        for (String invalid : Arrays.asList(null, "", "some name", "a\nb", "abc;xyz", "abc@a",
                "12345678901234567", "\u00e9vil"))
            assertTrue(rewards.commands(true, ID, invalid).isEmpty());
        assertTrue(rewards.commands(true, null, "Hero_42").isEmpty());
        assertEquals(Collections.singletonList("reward " + ID), rewards.commands(true, ID, "1234567890123456"));
    }

    @Test
    public void configurationRequiresSectionsBooleansAndListsOfStrings() {
        Map<String, Object> settings = new HashMap<>();
        settings.put(ROOT, "invalid");
        assertThrows(IllegalArgumentException.class, () -> configure(settings));
        settings.put(ROOT, new HashMap<>());
        settings.put(ROOT + ".Enabled", "true");
        assertThrows(IllegalArgumentException.class, () -> configure(settings));
        settings.put(ROOT + ".Enabled", false);
        settings.put(ROOT + ".Attackers", "give %player% diamond 1");
        assertThrows(IllegalArgumentException.class, () -> configure(settings));
        settings.put(ROOT + ".Attackers", Arrays.asList("give %player% diamond 1", 2));
        assertThrows(IllegalArgumentException.class, () -> configure(settings));
        settings.put(ROOT + ".Attackers", Collections.singletonList(null));
        assertThrows(IllegalArgumentException.class, () -> configure(settings));
    }

    @Test
    public void rejectsUnsafeOrUnpersonalizedTemplatesEvenWhenDisabled() {
        Map<String, Object> settings = new HashMap<>();
        for (String invalid : Arrays.asList("", "  ", "/give %player% diamond 1",
                "  /give %player% diamond 1", "tell %player% hi\nstop", "tell %player% hi\rstop",
                "tell %player% hi\tstop", "tell %player% hi\u007f", "tell %player% hi\u2028stop",
                "say no recipient", "tell %player_name% hi", "tell %player% %target%")) {
            settings.put(ROOT + ".Attackers", Collections.singletonList(invalid));
            assertThrows(IllegalArgumentException.class, () -> configure(settings));
        }
        settings.remove(ROOT + ".Attackers");
        settings.put(ROOT + ".Defenders", Collections.singletonList("give everyone diamond 1"));
        assertThrows(IllegalArgumentException.class, () -> configure(settings));
    }

    @Test
    public void boundsCommandListsAndTemplateLengths() {
        Map<String, Object> settings = enabled();
        settings.put(ROOT + ".Attackers", Collections.nCopies(20, "tell %player% hi"));
        assertEquals(20, configure(settings).commands(true, ID, "Hero_42").size());
        settings.put(ROOT + ".Attackers", Collections.nCopies(21, "tell %player% hi"));
        assertThrows(IllegalArgumentException.class, () -> configure(settings));
        String prefix = "tell %player% ";
        StringBuilder bounded = new StringBuilder(prefix);
        while (bounded.length() < 1024) bounded.append('a');
        settings.put(ROOT + ".Attackers", Collections.singletonList(bounded.toString()));
        assertEquals(1, configure(settings).commands(true, ID, "Hero_42").size());
        bounded.append('a');
        settings.put(ROOT + ".Attackers", Collections.singletonList(bounded.toString()));
        assertThrows(IllegalArgumentException.class, () -> configure(settings));
    }
}
