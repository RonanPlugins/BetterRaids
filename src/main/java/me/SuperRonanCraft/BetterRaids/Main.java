package me.SuperRonanCraft.BetterRaids;

import me.SuperRonanCraft.BetterRaids.claims.ClaimProvider;
import me.SuperRonanCraft.BetterRaids.claims.ClaimService;
import me.SuperRonanCraft.BetterRaids.raid.RaidRuntime;
import me.SuperRonanCraft.BetterRaids.raid.RaidSettings;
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
    private volatile ClaimService claims;
    private volatile RaidSettings raidSettings;
    private volatile RaidRuntime raids;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "lang/en.yml").isFile())
            saveResource("lang/en.yml", false);
        if (!load()) return;
        try {
            raids = new RaidRuntime(this, this::claims, this::load, this::text, raidSettings);
            raids.start();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            getLogger().log(Level.SEVERE, "Could not start standalone raid commands.", error);
            stopRaids();
        }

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
        stopRaids();
        replaceClaims(null);
        detach();
    }

    private void stopRaids() {
        RaidRuntime current = raids;
        raids = null;
        if (current != null) {
            try { current.stop(); }
            catch (RuntimeException | LinkageError error) {
                getLogger().log(Level.WARNING, "Could not completely stop raid runtime.", error);
            }
        }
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

    boolean load() {
        reloadConfig();
        ClaimProvider selected = null;
        for (ClaimProvider provider : ClaimProvider.values()) {
            String path = "ProtectionPlugins." + provider.settingName();
            if (!getConfig().isBoolean(path) && getConfig().get(path) != null)
                return invalidProvider(path + " must be true or false.");
            if (!getConfig().getBoolean(path, false)) continue;
            if (selected != null)
                return invalidProvider("Enable exactly one primary claim provider in ProtectionPlugins, not multiple.");
            selected = provider;
        }
        if (selected == null)
            return invalidProvider("No primary claim provider enabled. Enable exactly one in ProtectionPlugins.");
        if (!selected.available())
            return invalidProvider(selected.settingName() + " is selected but not installed or enabled.");
        try {
            replaceClaims(ClaimService.open(selected, getLogger()));
        } catch (RuntimeException | LinkageError error) {
            getLogger().log(Level.SEVERE, "Could not initialize " + selected.settingName(), error);
            return invalidProvider("Primary claim provider could not be initialized.");
        }
        getLogger().info("Primary claim provider: " + selected.settingName());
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
        raidSettings = new RaidSettings(getConfig());
        RaidRuntime raidRuntime = raids;
        if (raidRuntime != null) raidRuntime.reload(raidSettings);
        RaidIntegration current = integration;
        if (current != null) current.reload();
        return true;
    }

    private boolean invalidProvider(String reason) {
        replaceClaims(null);
        getLogger().severe(reason + " Disabling BetterRaids; correct config.yml and restart the server.");
        getServer().getPluginManager().disablePlugin(this);
        return false;
    }

    private void replaceClaims(ClaimService next) {
        ClaimService previous = claims;
        if (previous != null) previous.close();
        claims = next;
    }

    ClaimService claims() { return claims; }

    ClaimProvider primaryProvider() {
        ClaimService current = claims;
        return current == null ? null : current.provider();
    }

    /** Keep claim targeting independent of Core, but never dispatch Base if Core cannot protect the destination. */
    boolean canUseRtpBase(ClaimProvider provider) {
        RaidIntegration current = integration;
        ClaimService service = claims;
        return provider != null && service != null && provider == service.provider() && service.available()
                && current != null && current.respects(provider);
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
