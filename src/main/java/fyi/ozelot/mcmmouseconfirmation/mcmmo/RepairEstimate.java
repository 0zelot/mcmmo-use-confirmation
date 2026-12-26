package fyi.ozelot.mcmmouseconfirmation.mcmmo;

/**
 * How much durability a repair restores.
 *
 * <p>The amount in mcMMO's check event may already include Super Repair, which is rolled again once the player
 * confirms. Promising that amount could be wrong, so the regular one is worked out separately.</p>
 *
 * @param regular     the amount without Super Repair
 * @param superRepair the amount if Super Repair triggers
 */
record RepairEstimate(int regular, int superRepair) {

    /**
     * @param eventAmount    the amount from the check event
     * @param damage         how much durability the item is missing
     * @param baseAmount     what the material restores before any bonus
     * @param masteryPercent the bonus of Repair Mastery
     */
    static RepairEstimate of(int eventAmount, int damage, int baseAmount, double masteryPercent) {
        int amount = (int) (baseAmount + baseAmount * masteryPercent / 100);
        int regular = Math.min(amount, damage);
        int superRepair = Math.min(amount * 2, damage);

        // If neither matches, mcMMO calculates differently than expected and the event is the best source there is.
        return eventAmount == regular || eventAmount == superRepair
            ? new RepairEstimate(regular, superRepair)
            : new RepairEstimate(eventAmount, eventAmount);
    }
}
