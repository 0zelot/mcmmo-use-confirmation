package fyi.ozelot.mcmmouseconfirmation.mcmmo;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class EstimatesTest {

    @Test
    void repairOddsFollowArcaneForging() {
        // Rank 1: 10% to keep, 75% of those are lowered.
        assertOdds(2.5, 7.5, 90, EnchantmentOdds.forRepair(10, 75, true, 1));
        assertOdds(10, 0, 90, EnchantmentOdds.forRepair(10, 75, false, 1));
    }

    @Test
    void salvageOddsFollowArcaneSalvage() {
        assertOdds(20, 40, 40, EnchantmentOdds.forSalvage(20, 50, true, 1));
        assertOdds(20, 0, 80, EnchantmentOdds.forSalvage(20, 50, false, 1));
    }

    @Test
    void luckNeverExceedsCertainty() {
        assertOdds(100, 0, 0, EnchantmentOdds.forSalvage(90, 50, true, 1.333));
        assertOdds(100, 0, 0, EnchantmentOdds.forRepair(90, 10, true, 1.333));
    }

    @Test
    void repairEstimateIgnoresAnAlreadyRolledSuperRepair() {
        assertEquals(new RepairEstimate(750, 1000), RepairEstimate.of(750, 1000, 500, 50));
        assertEquals(new RepairEstimate(750, 1000), RepairEstimate.of(1000, 1000, 500, 50));
        assertEquals(new RepairEstimate(100, 100), RepairEstimate.of(100, 100, 500, 0));
    }

    @Test
    void repairEstimateTrustsTheEventWhenTheFormulaDoesNotMatch() {
        assertEquals(new RepairEstimate(123, 123), RepairEstimate.of(123, 1000, 500, 0));
    }

    private static void assertOdds(double kept, double lowered, double lost, EnchantmentOdds odds) {
        assertEquals(kept, odds.kept(), 1e-9);
        assertEquals(lowered, odds.lowered(), 1e-9);
        assertEquals(lost, odds.lost(), 1e-9);
    }
}
