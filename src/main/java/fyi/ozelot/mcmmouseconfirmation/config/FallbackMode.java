package fyi.ozelot.mcmmouseconfirmation.config;

/** What to do for clients that cannot display dialogs. */
public enum FallbackMode {
    /** Ask in a chest menu. */
    CHEST_GUI,
    /** Do not ask, leave the action to mcMMO. */
    VANILLA
}
