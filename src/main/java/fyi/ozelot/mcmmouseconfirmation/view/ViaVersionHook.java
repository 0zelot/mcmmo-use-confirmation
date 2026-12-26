package fyi.ozelot.mcmmouseconfirmation.view;

import java.util.UUID;
import java.util.function.ToIntFunction;

import com.viaversion.viaversion.api.Via;
import org.jetbrains.annotations.NotNull;

/** Looks up protocol versions. Must only be loaded when ViaVersion is installed. */
public final class ViaVersionHook implements ToIntFunction<UUID> {

    @Override
    public int applyAsInt(@NotNull UUID playerId) {
        return Via.getAPI().getPlayerVersion(playerId);
    }
}
