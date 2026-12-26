package fyi.ozelot.mcmmouseconfirmation.config;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;

import fyi.ozelot.mcmmouseconfirmation.confirm.AnvilAction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class SettingsTest {

    @Test
    void missingOptionsUseTheBundledDefaults() {
        Settings settings = TestSettings.of("salvage: {enabled: false}");

        assertTrue(settings.isEnabled(AnvilAction.REPAIR));
        assertFalse(settings.isEnabled(AnvilAction.SALVAGE));
        assertEquals(Duration.ofSeconds(30), settings.timeout());
        assertEquals(6.0, settings.maxAnvilDistance());
        assertEquals(FallbackMode.CHEST_GUI, settings.fallbackMode());
    }

    @Test
    void invalidOptionsUseTheDefaults() {
        Settings settings = TestSettings.of("""
            confirmation: {timeout-seconds: 0, max-anvil-distance: -1}
            legacy-clients: {fallback: nonsense}
            """);

        assertEquals(Duration.ofSeconds(30), settings.timeout());
        assertEquals(6.0, settings.maxAnvilDistance());
        assertEquals(FallbackMode.CHEST_GUI, settings.fallbackMode());
    }

    @Test
    void messagesCanBeTranslatedDisabledAndBroken() {
        Messages messages = TestSettings.of("""
            messages:
              salvage: {title: "<red>Übersetzt"}
              declined: ""
              too-far: "\u00a7cLegacy colors are not MiniMessage"
            """).messages();

        assertEquals("Übersetzt", plain(messages.get("salvage.title")));
        assertNull(messages.get("declined"));
        assertEquals("Cancelled: you are too far from the anvil.", plain(messages.get("too-far")));
        assertEquals("Repair this item?", plain(messages.get("repair.title")));
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }
}
