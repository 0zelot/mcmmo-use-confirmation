package fyi.ozelot.mcmmouseconfirmation.view;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** A way of asking the player. */
public interface PromptView {

    /** Shows the prompt. The answer must be given on the main thread. */
    void open(@NotNull Player player, @NotNull Prompt prompt, @NotNull Answer answer);

    /** Closes the prompt, if it is still open. */
    void close(@NotNull Player player);

    interface Answer {

        void confirm();

        void decline();
    }
}
