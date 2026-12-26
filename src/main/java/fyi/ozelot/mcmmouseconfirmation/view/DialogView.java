package fyi.ozelot.mcmmouseconfirmation.view;

import java.time.Duration;
import java.util.List;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Asks in a server dialog, available since Minecraft 1.21.6. */
public final class DialogView implements PromptView {

    private static final int TEXT_WIDTH = 300;
    private static final int BUTTON_WIDTH = 150;

    // Only lets Paper forget unanswered callbacks. The longest timeout allowed by the configuration is one hour.
    private static final ClickCallback.Options CALLBACK_OPTIONS = ClickCallback.Options.builder()
        .uses(1)
        .lifetime(Duration.ofHours(2))
        .build();

    @Override
    public void open(@NotNull Player player, @NotNull Prompt prompt, @NotNull Answer answer) {
        DialogBase base = DialogBase.builder(prompt.title())
            // Escape triggers the "no" button.
            .canCloseWithEscape(true)
            .pause(false)
            .afterAction(DialogBase.DialogAfterAction.CLOSE)
            .body(List.of(
                DialogBody.item(prompt.item())
                    .description(DialogBody.plainMessage(prompt.item().effectiveName()))
                    .build(),
                DialogBody.plainMessage(Component.join(JoinConfiguration.newlines(), prompt.details()), TEXT_WIDTH)))
            .build();

        DialogType type = DialogType.confirmation(
            button(prompt.confirmLabel(), answer::confirm),
            button(prompt.declineLabel(), answer::decline));

        player.showDialog(Dialog.create(factory -> factory.empty().base(base).type(type)));
    }

    @Override
    public void close(@NotNull Player player) {
        player.closeDialog();
    }

    private static ActionButton button(Component label, Runnable onClick) {
        // Paper runs dialog callbacks on the main thread.
        return ActionButton.builder(label)
            .width(BUTTON_WIDTH)
            .action(DialogAction.customClick((response, audience) -> onClick.run(), CALLBACK_OPTIONS))
            .build();
    }
}
