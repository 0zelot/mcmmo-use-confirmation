package fyi.ozelot.mcmmouseconfirmation.view;

import java.util.List;

import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** The question to ask, independent of how it is displayed. */
public record Prompt(
    @NotNull Component title,
    @NotNull ItemStack item,
    @NotNull List<Component> details,
    @NotNull Component confirmLabel,
    @NotNull Component declineLabel
) {
}
