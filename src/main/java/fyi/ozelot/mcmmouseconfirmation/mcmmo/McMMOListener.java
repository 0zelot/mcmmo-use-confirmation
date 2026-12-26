package fyi.ozelot.mcmmouseconfirmation.mcmmo;

import java.util.function.Supplier;

import com.gmail.nossr50.events.skills.repair.McMMOPlayerRepairCheckEvent;
import com.gmail.nossr50.events.skills.salvage.McMMOPlayerSalvageCheckEvent;
import fyi.ozelot.mcmmouseconfirmation.config.Settings;
import fyi.ozelot.mcmmouseconfirmation.confirm.AnvilAction;
import fyi.ozelot.mcmmouseconfirmation.confirm.AnvilRequest;
import fyi.ozelot.mcmmouseconfirmation.confirm.ConfirmationService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.jetbrains.annotations.NotNull;

/** Hands mcMMO's anvil uses over to the {@link ConfirmationService}. */
public final class McMMOListener implements Listener {

    private final ConfirmationService confirmations;
    private final PromptFactory prompts;
    private final Supplier<Settings> settings;

    public McMMOListener(@NotNull ConfirmationService confirmations, @NotNull McMMOBridge mcMMO,
                         @NotNull Supplier<Settings> settings) {
        this.confirmations = confirmations;
        this.prompts = new PromptFactory(mcMMO);
        this.settings = settings;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRepair(@NotNull McMMOPlayerRepairCheckEvent event) {
        this.confirmations.intercept(event.getPlayer(), new AnvilRequest(
            AnvilAction.REPAIR, event.getRepairedObject(), event.getRepairMaterial(),
            () -> this.prompts.repair(event, this.settings.get().messages())), event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSalvage(@NotNull McMMOPlayerSalvageCheckEvent event) {
        this.confirmations.intercept(event.getPlayer(), new AnvilRequest(
            AnvilAction.SALVAGE, event.getSalvageItem(), null,
            () -> this.prompts.salvage(event, this.settings.get().messages())), event);
    }
}
