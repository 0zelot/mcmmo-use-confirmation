package fyi.ozelot.mcmmouseconfirmation.mcmmo;

import com.gmail.nossr50.config.AdvancedConfig;
import com.gmail.nossr50.config.GeneralConfig;
import com.gmail.nossr50.config.experience.ExperienceConfig;
import com.gmail.nossr50.datatypes.player.McMMOPlayer;
import com.gmail.nossr50.datatypes.skills.PrimarySkillType;
import com.gmail.nossr50.datatypes.skills.SubSkillType;
import com.gmail.nossr50.mcMMO;
import com.gmail.nossr50.skills.repair.RepairManager;
import com.gmail.nossr50.skills.salvage.SalvageManager;
import com.gmail.nossr50.util.Permissions;
import com.gmail.nossr50.util.player.UserManager;
import com.gmail.nossr50.util.random.ProbabilityUtil;
import com.gmail.nossr50.util.skills.RankUtils;
import fyi.ozelot.mcmmouseconfirmation.confirm.AnvilAction;
import fyi.ozelot.mcmmouseconfirmation.confirm.AnvilGateway;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** All access to mcMMO's internals. */
public final class McMMOBridge implements AnvilGateway {

    /** What happens to the enchantments of an item. */
    enum EnchantmentFate { KEPT, AT_RISK, LOST }

    @Override
    public boolean isAnvil(@NotNull AnvilAction action, @NotNull Material material) {
        GeneralConfig config = mcMMO.p.getGeneralConfig();
        return material == switch (action) {
            case REPAIR -> config.getRepairAnvilMaterial();
            case SALVAGE -> config.getSalvageAnvilMaterial();
        };
    }

    @Override
    public boolean canUse(@NotNull Player player, @NotNull AnvilAction action) {
        return UserManager.getPlayer(player) != null
            && mcMMO.p.getSkillTools().doesPlayerHaveSkillPermission(player, skill(action));
    }

    @Override
    public void perform(@NotNull Player player, @NotNull AnvilAction action, @NotNull Location anvil) {
        McMMOPlayer mcMMOPlayer = UserManager.getPlayer(player);
        // mcMMO modifies the item it is given, so it has to be the live one.
        ItemStack item = player.getInventory().getItemInMainHand();
        switch (action) {
            case REPAIR -> mcMMOPlayer.getRepairManager().handleRepair(item);
            case SALVAGE -> mcMMOPlayer.getSalvageManager().handleSalvage(anvil, item);
        }
    }

    /** Whether mcMMO's own "click again to confirm" is turned on. */
    public boolean hasNativeConfirmation(@NotNull AnvilAction action) {
        GeneralConfig config = mcMMO.p.getGeneralConfig();
        return switch (action) {
            case REPAIR -> config.getRepairConfirmRequired();
            case SALVAGE -> config.getSalvageConfirmRequired();
        };
    }

    // Repair

    RepairEstimate estimateRepair(Player player, ItemStack item, int eventAmount, int damage) {
        int baseAmount = mcMMO.getRepairableManager().getRepairable(item.getType()).getBaseRepairDurability(item);

        double masteryPercent = 0;
        if (isUnlocked(player, SubSkillType.REPAIR_REPAIR_MASTERY)) {
            AdvancedConfig config = mcMMO.p.getAdvancedConfig();
            double maxBonus = config.getRepairMasteryMaxBonus();
            double maxLevel = config.getMaxBonusLevel(SubSkillType.REPAIR_REPAIR_MASTERY);
            masteryPercent = Math.min(maxBonus / maxLevel * repairManager(player).getSkillLevel(), maxBonus);
        }

        return RepairEstimate.of(eventAmount, damage, baseAmount, masteryPercent);
    }

    /** The chance of Super Repair, in percent. */
    double superRepairChance(Player player) {
        if (!isUnlocked(player, SubSkillType.REPAIR_SUPER_REPAIR)) return 0;

        return Math.clamp(100 * ProbabilityUtil.chanceOfSuccessPercentage(UserManager.getPlayer(player),
            SubSkillType.REPAIR_SUPER_REPAIR, Permissions.lucky(player, PrimarySkillType.REPAIR)), 0, 100);
    }

    EnchantmentFate repairFate(Player player) {
        if (!mcMMO.p.getAdvancedConfig().getArcaneForgingEnchantLossEnabled()
            || Permissions.hasRepairEnchantBypassPerk(player)
            || Permissions.arcaneBypass(player)) {
            return EnchantmentFate.KEPT;
        }
        return isUnlocked(player, SubSkillType.REPAIR_ARCANE_FORGING) ? EnchantmentFate.AT_RISK : EnchantmentFate.LOST;
    }

    int arcaneForgingRank(Player player) {
        return repairManager(player).getArcaneForgingRank();
    }

    EnchantmentOdds repairOdds(Player player, boolean canBeLowered) {
        RepairManager manager = repairManager(player);
        return EnchantmentOdds.forRepair(manager.getKeepEnchantChance(), manager.getDowngradeEnchantChance(),
            canBeLowered && mcMMO.p.getAdvancedConfig().getArcaneForgingDowngradeEnabled(),
            luck(player, PrimarySkillType.REPAIR));
    }

    // Salvage

    EnchantmentFate salvageFate(Player player) {
        if (!RankUtils.hasUnlockedSubskill(player, SubSkillType.SALVAGE_ARCANE_SALVAGE)
            || !Permissions.arcaneSalvage(player)) {
            return EnchantmentFate.LOST;
        }
        return !mcMMO.p.getAdvancedConfig().getArcaneSalvageEnchantLossEnabled()
            || Permissions.hasSalvageEnchantBypassPerk(player) ? EnchantmentFate.KEPT : EnchantmentFate.AT_RISK;
    }

    int arcaneSalvageRank(Player player) {
        return salvageManager(player).getArcaneSalvageRank();
    }

    EnchantmentOdds salvageOdds(Player player, boolean canBeLowered) {
        SalvageManager manager = salvageManager(player);
        return EnchantmentOdds.forSalvage(manager.getExtractFullEnchantChance(), manager.getExtractPartialEnchantChance(),
            canBeLowered && mcMMO.p.getAdvancedConfig().getArcaneSalvageEnchantDowngradeEnabled(),
            luck(player, PrimarySkillType.SALVAGE));
    }

    /** The highest level at which a salvaged enchantment can end up in the book. */
    int salvagedLevel(int level) {
        return ExperienceConfig.getInstance().allowUnsafeEnchantments()
            ? level
            : Math.min(level, mcMMO.p.getAdvancedConfig().getArcaneSalvageMaxEnchantLevel());
    }

    private static boolean isUnlocked(Player player, SubSkillType subSkill) {
        return Permissions.isSubSkillEnabled(player, subSkill) && RankUtils.hasUnlockedSubskill(player, subSkill);
    }

    private static double luck(Player player, PrimarySkillType skill) {
        return Permissions.lucky(player, skill) ? ProbabilityUtil.LUCKY_MODIFIER : 1;
    }

    private static RepairManager repairManager(Player player) {
        return UserManager.getPlayer(player).getRepairManager();
    }

    private static SalvageManager salvageManager(Player player) {
        return UserManager.getPlayer(player).getSalvageManager();
    }

    private static PrimarySkillType skill(AnvilAction action) {
        return switch (action) {
            case REPAIR -> PrimarySkillType.REPAIR;
            case SALVAGE -> PrimarySkillType.SALVAGE;
        };
    }
}
