package fyi.ozelot.mcmmouseconfirmation.config;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;

import fyi.ozelot.mcmmouseconfirmation.confirm.AnvilAction;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

/** An immutable snapshot of config.yml. */
public record Settings(
    boolean repairEnabled,
    boolean salvageEnabled,
    @NotNull Duration timeout,
    double maxAnvilDistance,
    @NotNull FallbackMode fallbackMode,
    boolean debug,
    @NotNull Messages messages
) {

    private static final int DEFAULT_TIMEOUT_SECONDS = 30;
    private static final int MAX_TIMEOUT_SECONDS = 3600;
    private static final double DEFAULT_DISTANCE = 6.0;

    public static @NotNull Settings load(@NotNull JavaPlugin plugin) throws IOException, InvalidConfigurationException {
        plugin.saveDefaultConfig();

        YamlConfiguration config = new YamlConfiguration();
        config.load(new File(plugin.getDataFolder(), "config.yml"));
        return parse(config, bundledConfig(plugin), plugin.getSLF4JLogger());
    }

    public static @NotNull Settings defaults(@NotNull JavaPlugin plugin) {
        return parse(new YamlConfiguration(), bundledConfig(plugin), plugin.getSLF4JLogger());
    }

    static @NotNull Settings parse(@NotNull YamlConfiguration config, @NotNull YamlConfiguration defaults,
                                   @NotNull Logger logger) {
        // Options missing from the file fall back to the bundled configuration.
        config.setDefaults(defaults);

        int timeoutSeconds = config.getInt("confirmation.timeout-seconds");
        if (timeoutSeconds < 1 || timeoutSeconds > MAX_TIMEOUT_SECONDS) {
            logger.warn("confirmation.timeout-seconds must be between 1 and {}, using {}.",
                MAX_TIMEOUT_SECONDS, DEFAULT_TIMEOUT_SECONDS);
            timeoutSeconds = DEFAULT_TIMEOUT_SECONDS;
        }

        double maxAnvilDistance = config.getDouble("confirmation.max-anvil-distance");
        if (!(maxAnvilDistance > 0)) {
            logger.warn("confirmation.max-anvil-distance must be greater than 0, using {}.", DEFAULT_DISTANCE);
            maxAnvilDistance = DEFAULT_DISTANCE;
        }

        return new Settings(
            config.getBoolean("repair.enabled"),
            config.getBoolean("salvage.enabled"),
            Duration.ofSeconds(timeoutSeconds),
            maxAnvilDistance,
            parseFallbackMode(config.getString("legacy-clients.fallback", ""), logger),
            config.getBoolean("debug"),
            new Messages(
                Objects.requireNonNullElseGet(config.getConfigurationSection("messages"), YamlConfiguration::new),
                Objects.requireNonNull(defaults.getConfigurationSection("messages")),
                logger));
    }

    private static FallbackMode parseFallbackMode(String value, Logger logger) {
        try {
            return FallbackMode.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            logger.warn("Unknown legacy-clients.fallback '{}', using {}.", value, FallbackMode.CHEST_GUI);
            return FallbackMode.CHEST_GUI;
        }
    }

    private static YamlConfiguration bundledConfig(JavaPlugin plugin) {
        try (Reader reader = new InputStreamReader(
            Objects.requireNonNull(plugin.getResource("config.yml")), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the bundled config.yml", e);
        }
    }

    public boolean isEnabled(@NotNull AnvilAction action) {
        return switch (action) {
            case REPAIR -> this.repairEnabled;
            case SALVAGE -> this.salvageEnabled;
        };
    }
}
