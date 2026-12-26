package fyi.ozelot.mcmmouseconfirmation.confirm;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** What the confirmation flow needs from mcMMO. */
public interface AnvilGateway {

    boolean isAnvil(@NotNull AnvilAction action, @NotNull Material material);

    /** Whether mcMMO would currently let the player use this kind of anvil at all. */
    boolean canUse(@NotNull Player player, @NotNull AnvilAction action);

    /** Performs the action on the item in the player's main hand. Fires mcMMO's check event again. */
    void perform(@NotNull Player player, @NotNull AnvilAction action, @NotNull Location anvil);
}
