package fyi.ozelot.mcmmouseconfirmation.config;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import org.bukkit.configuration.file.YamlConfiguration;
import org.slf4j.LoggerFactory;

public final class TestSettings {

    private TestSettings() {
    }

    /** Parses the given YAML on top of the bundled config.yml. */
    public static Settings of(String yaml) {
        YamlConfiguration defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(
            TestSettings.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        return Settings.parse(YamlConfiguration.loadConfiguration(new StringReader(yaml)), defaults,
            LoggerFactory.getLogger(TestSettings.class));
    }
}
