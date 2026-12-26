package fyi.ozelot.mcmmouseconfirmation.confirm;

import java.util.function.Supplier;

import fyi.ozelot.mcmmouseconfirmation.view.Prompt;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * An anvil use that mcMMO is about to perform.
 *
 * @param item   the item that is repaired or salvaged
 * @param cost   the material that is used up, or null if there is none
 * @param prompt describes the action to the player; only evaluated if they are going to be asked
 */
public record AnvilRequest(
    @NotNull AnvilAction action,
    @NotNull ItemStack item,
    @Nullable ItemStack cost,
    @NotNull Supplier<Prompt> prompt
) {

    public AnvilRequest {
        // mcMMO passes live views of the inventory.
        item = item.clone();
        cost = cost == null ? null : cost.clone();
    }
}
