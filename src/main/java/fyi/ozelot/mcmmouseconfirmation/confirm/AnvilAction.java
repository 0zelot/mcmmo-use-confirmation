package fyi.ozelot.mcmmouseconfirmation.confirm;

import org.jetbrains.annotations.NotNull;

/** The mcMMO anvil uses that can ask for confirmation. */
public enum AnvilAction {
    REPAIR("Repair"),
    SALVAGE("Salvage");

    private final String mcMMOName;

    AnvilAction(String mcMMOName) {
        this.mcMMOName = mcMMOName;
    }

    /** The name of the skill in mcMMO's configuration. */
    public @NotNull String mcMMOName() {
        return this.mcMMOName;
    }
}
