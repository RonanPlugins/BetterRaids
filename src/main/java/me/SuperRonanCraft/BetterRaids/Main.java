package me.SuperRonanCraft.BetterRaids;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;

/** Standalone lifecycle: no hard dependency on BetterRTP or any claim API. */
public final class Main extends JavaPlugin {
    private volatile NearSettings settings;
    private volatile BaseSettings baseSettings;
    private volatile YamlConfiguration lang;
    private volatile RaidIntegration integration;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "lang/en.yml").isFile())
            saveResource("lang/en.yml", false);
        load();

        Plugin core = getServer().getPluginManager().getPlugin("BetterRTP");
        if (core == null || !core.isEnabled()) {
            getLogger().info("Standalone mode: BetterRTP is not enabled; optional RTP commands are unavailable.");
            return;
        }

        try {
            // The implementation, its listeners and command types are loaded only here.
            integration = BetterRTPIntegration.create(this);
            integration.start();
            getLogger().info("BetterRTP integration enabled.");
        } catch (RuntimeException | LinkageError error) {
            getLogger().log(Level.WARNING, "Could not enable BetterRTP integration; running in standalone mode.", error);
            detach();
        }
    }

    @Override
    public void onDisable() {
        detach();
    }

    private void detach() {
        RaidIntegration current = integration;
        integration = null;
        if (current != null) {
            try { current.stop(); }
            catch (RuntimeException | LinkageError error) {
                getLogger().log(Level.WARNING, "Could not completely stop BetterRTP integration.", error);
            }
        }
    }

    void load() {
        reloadConfig();
        lang = loadLanguage();
        NearSettings next = new NearSettings(getConfig());
        settings = next;
        if (next.inventoryEnabled && !next.inventoryValid())
            getLogger().warning("Invalid Near.InventoryView.Duration; inventory viewing disabled (require 1-3600 seconds).");
        if (!next.valid())
            getLogger().warning("Invalid Near radii; /rtp near disabled. Require 1 <= MinRadius < MaxRadius <= 30000000.");
        BaseSettings nextBase = new BaseSettings(getConfig());
        baseSettings = nextBase;
        if (!nextBase.valid())
            getLogger().warning("Invalid Base distances; /rtp base disabled. Require 3 <= SearchRadius <= 30000000, MinDistance >= 0, and MaxDistance at least 5 greater than MinDistance (max 30000000).");
        RaidIntegration current = integration;
        if (current != null) current.reload();
    }

    /** Without RTP, installed providers remain available for future standalone raid mechanics. */
    boolean respects(ClaimProvider provider) {
        RaidIntegration current = integration;
        return current == null || current.respects(provider);
    }

    private YamlConfiguration loadLanguage() {
        YamlConfiguration defaults;
        try (InputStream stream = getResource("lang/en.yml")) {
            defaults = stream == null ? new YamlConfiguration()
                    : YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            getLogger().warning("Could not read bundled language: " + e.getMessage());
            defaults = new YamlConfiguration();
        }
        String name = getConfig().getString("Language-File", "en.yml");
        // Language selections are filenames, not arbitrary filesystem paths.
        if (!name.matches("[A-Za-z0-9_-]+\\.yml")) name = "en.yml";
        File file = new File(getDataFolder(), "lang/" + name);
        if (!file.isFile()) {
            getLogger().warning("Language file " + name + " not found; using en.yml.");
            file = new File(getDataFolder(), "lang/en.yml");
        }
        YamlConfiguration selected = YamlConfiguration.loadConfiguration(file);
        selected.setDefaults(defaults);
        return selected;
    }

    NearSettings settings() { return settings; }
    BaseSettings baseSettings() { return baseSettings; }

    String text(String key) {
        YamlConfiguration current = lang;
        return current == null ? "" : current.getString(key, "");
    }

    void send(CommandSender sender, String key, String label) {
        send(sender, key, label, new String[0]);
    }

    void send(CommandSender sender, String key, String label, String... replacements) {
        String raw = text(key);
        for (int i = 0; i + 1 < replacements.length; i += 2)
            raw = raw.replace(replacements[i], replacements[i + 1]);
        final String message = raw;
        if (message.isEmpty()) return;
        RaidIntegration current = integration;
        if (current != null) current.send(sender, message, label);
    }
}
