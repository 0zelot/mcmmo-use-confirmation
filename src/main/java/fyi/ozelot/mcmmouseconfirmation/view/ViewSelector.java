package fyi.ozelot.mcmmouseconfirmation.view;

import java.util.UUID;
import java.util.function.ToIntFunction;

import fyi.ozelot.mcmmouseconfirmation.config.FallbackMode;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Picks the way of asking that the player's client supports. */
public final class ViewSelector {

    /** Minecraft 1.21.6, the first version with dialogs. */
    private static final int FIRST_DIALOG_PROTOCOL = 771;

    private final PromptView dialog;
    private final PromptView chest;
    private final @Nullable ToIntFunction<UUID> protocolVersions;

    /** @param protocolVersions the protocol version of a player, or null if every client matches the server */
    public ViewSelector(@NotNull PromptView dialog, @NotNull PromptView chest,
                        @Nullable ToIntFunction<UUID> protocolVersions) {
        this.dialog = dialog;
        this.chest = chest;
        this.protocolVersions = protocolVersions;
    }

    /** Returns the view to use, or null if the player should not be asked. */
    public @Nullable PromptView select(@NotNull Player player, @NotNull FallbackMode fallbackMode) {
        if (this.supportsDialogs(player)) return this.dialog;

        return switch (fallbackMode) {
            case CHEST_GUI -> this.chest;
            case VANILLA -> null;
        };
    }

    private boolean supportsDialogs(Player player) {
        if (this.protocolVersions == null) return true;

        // ViaVersion reports -1 for players it does not know, which then use the server's own version.
        int version = this.protocolVersions.applyAsInt(player.getUniqueId());
        return version < 0 || version >= FIRST_DIALOG_PROTOCOL;
    }
}
