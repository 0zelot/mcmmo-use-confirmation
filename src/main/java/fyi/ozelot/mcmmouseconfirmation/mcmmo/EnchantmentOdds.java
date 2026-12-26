package fyi.ozelot.mcmmouseconfirmation.mcmmo;

/**
 * What happens to each enchantment, in percent. The three values add up to 100.
 *
 * @param kept    stays as it is
 * @param lowered loses one level
 * @param lost    disappears
 */
record EnchantmentOdds(double kept, double lowered, double lost) {

    /** Arcane Forging first decides whether an enchantment stays at all, and then whether it is lowered. */
    static EnchantmentOdds forRepair(double keepChance, double downgradeChance, boolean canBeLowered, double luck) {
        double stays = boosted(keepChance, luck);
        // mcMMO rolls for avoiding the downgrade, so that is the roll which luck improves.
        double lowered = canBeLowered ? stays * (100 - boosted(100 - downgradeChance, luck)) / 100 : 0;
        return new EnchantmentOdds(stays - lowered, lowered, 100 - stays);
    }

    /** Arcane Salvage first tries to extract the full enchantment, and only then a lowered one. */
    static EnchantmentOdds forSalvage(double fullChance, double partialChance, boolean canBeLowered, double luck) {
        double kept = boosted(fullChance, luck);
        double lowered = canBeLowered ? (100 - kept) * boosted(partialChance, luck) / 100 : 0;
        return new EnchantmentOdds(kept, lowered, 100 - kept - lowered);
    }

    private static double boosted(double chance, double luck) {
        return Math.clamp(chance * luck, 0, 100);
    }
}
