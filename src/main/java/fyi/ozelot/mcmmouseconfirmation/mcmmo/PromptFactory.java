package fyi.ozelot.mcmmouseconfirmation.mcmmo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import com.gmail.nossr50.events.skills.repair.McMMOPlayerRepairCheckEvent;
import com.gmail.nossr50.events.skills.salvage.McMMOPlayerSalvageCheckEvent;
import fyi.ozelot.mcmmouseconfirmation.config.Messages;
import fyi.ozelot.mcmmouseconfirmation.view.Prompt;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.jetbrains.annotations.Nullable;

/** Describes what mcMMO is about to do. */
final class PromptFactory {

    private final McMMOBridge mcMMO;

    PromptFactory(McMMOBridge mcMMO) {
        this.mcMMO = mcMMO;
    }

    Prompt repair(McMMOPlayerRepairCheckEvent event, Messages messages) {
        Player player = event.getPlayer();
        ItemStack item = event.getRepairedObject();

        int max = maxDurability(item);
        int damage = item.getItemMeta() instanceof Damageable meta ? meta.getDamage() : 0;
        RepairEstimate estimate = this.mcMMO.estimateRepair(player, item, event.getRepairAmount(), damage);

        Component durability = messages.get("repair.durability",
            number("current", max - damage),
            number("after", max - damage + estimate.regular()),
            number("max", max),
            number("amount", estimate.regular()));

        return prompt("repair", item, messages,
            durability,
            this.superRepair(player, estimate, max - damage, max, messages),
            messages.get("repair.cost", number("count", 1), material(event.getRepairMaterial())),
            this.repairEnchantments(player, item.getEnchantments(), messages));
    }

    private @Nullable Component superRepair(Player player, RepairEstimate estimate, int current, int max,
                                            Messages messages) {
        double chance = this.mcMMO.superRepairChance(player);
        if (chance <= 0 || estimate.superRepair() <= estimate.regular()) return null;

        return messages.get("repair.super-repair",
            percent("chance", chance),
            number("after", current + estimate.superRepair()),
            number("max", max),
            number("amount", estimate.superRepair()));
    }

    private @Nullable Component repairEnchantments(Player player, Map<Enchantment, Integer> enchantments,
                                                   Messages messages) {
        if (enchantments.isEmpty()) return null;

        return switch (this.mcMMO.repairFate(player)) {
            case KEPT -> null;
            case LOST -> messages.get("repair.enchantments-lost", list(enchantments));
            case AT_RISK -> messages.get("repair.enchantments-at-risk", list(enchantments),
                number("rank", this.mcMMO.arcaneForgingRank(player)),
                odds(this.mcMMO.repairOdds(player, canBeLowered(enchantments))));
        };
    }

    Prompt salvage(McMMOPlayerSalvageCheckEvent event, Messages messages) {
        ItemStack results = event.getSalvageResults();

        return prompt("salvage", event.getSalvageItem(), messages,
            messages.get("salvage.returns", number("count", results.getAmount()), material(results)),
            this.salvageEnchantments(event, messages),
            messages.get("salvage.warning"));
    }

    /**
     * The book in the event is only shown if it is certain. Otherwise mcMMO rolls a new one once the player confirms,
     * so showing it would be a false promise.
     */
    private @Nullable Component salvageEnchantments(McMMOPlayerSalvageCheckEvent event, Messages messages) {
        Player player = event.getPlayer();
        Map<Enchantment, Integer> enchantments = event.getSalvageItem().getEnchantments();
        if (enchantments.isEmpty()) return null;

        return switch (this.mcMMO.salvageFate(player)) {
            case LOST -> messages.get("salvage.enchantments-lost", list(enchantments));
            case KEPT -> event.getEnchantedBook() != null
                && event.getEnchantedBook().getItemMeta() instanceof EnchantmentStorageMeta book
                ? messages.get("salvage.enchantments-kept", list(book.getStoredEnchants()))
                : null;
            case AT_RISK -> {
                Map<Enchantment, Integer> recoverable = new LinkedHashMap<>(enchantments);
                recoverable.replaceAll((enchantment, level) -> this.mcMMO.salvagedLevel(level));
                yield messages.get("salvage.enchantments-at-risk", list(recoverable),
                    number("rank", this.mcMMO.arcaneSalvageRank(player)),
                    odds(this.mcMMO.salvageOdds(player, canBeLowered(recoverable))));
            }
        };
    }

    private static Prompt prompt(String section, ItemStack item, Messages messages, @Nullable Component... details) {
        return new Prompt(
            messages.getOrEmpty(section + ".title"),
            item.clone(),
            Stream.of(details).filter(Objects::nonNull).toList(),
            messages.getOrEmpty(section + ".confirm"),
            messages.getOrEmpty(section + ".cancel"));
    }

    private static int maxDurability(ItemStack item) {
        return item.getItemMeta() instanceof Damageable meta && meta.hasMaxDamage()
            ? meta.getMaxDamage()
            : item.getType().getMaxDurability();
    }

    /** Enchantments at level 1 are lost instead of being lowered. */
    private static boolean canBeLowered(Map<Enchantment, Integer> enchantments) {
        return enchantments.values().stream().anyMatch(level -> level > 1);
    }

    private static TagResolver list(Map<Enchantment, Integer> enchantments) {
        List<Component> names = enchantments.entrySet().stream()
            .map(entry -> entry.getKey().displayName(entry.getValue()))
            .toList();
        return Placeholder.component("enchantments", Component.join(JoinConfiguration.commas(true), names));
    }

    private static TagResolver odds(EnchantmentOdds odds) {
        return TagResolver.resolver(
            percent("kept", odds.kept()), percent("lowered", odds.lowered()), percent("lost", odds.lost()));
    }

    private static TagResolver material(ItemStack item) {
        return Placeholder.component("material", item.effectiveName());
    }

    private static TagResolver number(String key, int value) {
        return Placeholder.unparsed(key, Integer.toString(value));
    }

    private static TagResolver percent(String key, double value) {
        return Placeholder.unparsed(key, BigDecimal.valueOf(value)
            .setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString());
    }
}
