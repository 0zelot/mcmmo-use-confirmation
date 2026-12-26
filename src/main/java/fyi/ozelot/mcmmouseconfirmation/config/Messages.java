package fyi.ozelot.mcmmouseconfirmation.config;

import java.util.HashMap;
import java.util.Map;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.ParsingException;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/** The configurable texts. Every template is parsed once on load, so a broken one can never fail mid-action. */
public final class Messages {

    private final Map<String, String> templates = new HashMap<>();

    Messages(@NotNull ConfigurationSection config, @NotNull ConfigurationSection defaults, @NotNull Logger logger) {
        for (String key : defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(key)) continue;

            String fallback = defaults.getString(key, "");
            String template = config.getString(key, fallback);
            try {
                MiniMessage.miniMessage().deserialize(template);
            } catch (ParsingException e) {
                logger.warn("Message '{}' is not valid MiniMessage, using the default: {}", key, e.getMessage());
                template = fallback;
            }
            this.templates.put(key, template);
        }
    }

    /** Returns the message, or null if it was left empty in the configuration. */
    public @Nullable Component get(@NotNull String key, @NotNull TagResolver... placeholders) {
        String template = this.templates.get(key);
        if (template == null) throw new IllegalArgumentException("Unknown message: " + key);

        return template.isEmpty() ? null : MiniMessage.miniMessage().deserialize(template, placeholders);
    }

    /** Like {@link #get}, for places that always need some text. */
    public @NotNull Component getOrEmpty(@NotNull String key, @NotNull TagResolver... placeholders) {
        Component message = this.get(key, placeholders);
        return message == null ? Component.empty() : message;
    }

    public void send(@NotNull Audience recipient, @NotNull String key, @NotNull TagResolver... placeholders) {
        Component message = this.get(key, placeholders);
        if (message != null) recipient.sendMessage(message);
    }
}
