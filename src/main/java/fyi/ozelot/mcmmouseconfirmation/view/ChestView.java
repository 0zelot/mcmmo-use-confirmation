package fyi.ozelot.mcmmouseconfirmation.view;

import java.util.ArrayList;
import java.util.List;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

/** Asks in a chest menu, for clients without dialogs. */
public final class ChestView implements PromptView, Listener {

    static final int SIZE = 27;
    static final int CONFIRM_SLOT = 11;
    static final int ITEM_SLOT = 13;
    static final int DECLINE_SLOT = 15;

    private final JavaPlugin plugin;

    public ChestView(@NotNull JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void open(@NotNull Player player, @NotNull Prompt prompt, @NotNull Answer answer) {
        Menu menu = new Menu(this.plugin, prompt, answer);

        // Prompts are opened while a click is being handled, which is no time to open an inventory.
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            if (menu.closed || !player.isOnline()) return;
            if (player.openInventory(menu.inventory) == null) menu.answer.decline();
        });
    }

    @Override
    public void close(@NotNull Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu) {
            menu.closed = true;
            player.closeInventory();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(@NotNull InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;

        event.setCancelled(true);

        // Right clicks do not count: players who hammer the anvil with them arrive here still clicking.
        if (menu.closed || event.getClick() != ClickType.LEFT) return;

        switch (event.getRawSlot()) {
            case CONFIRM_SLOT -> this.answer(menu, event, menu.answer::confirm);
            case DECLINE_SLOT -> this.answer(menu, event, menu.answer::decline);
            default -> {
            }
        }
    }

    private void answer(Menu menu, InventoryClickEvent event, Runnable answer) {
        menu.closed = true;

        // Inventories must not be closed from inside a click event.
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            event.getWhoClicked().closeInventory();
            answer.run();
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(@NotNull InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Menu) event.setCancelled(true);
    }

    @EventHandler
    public void onClose(@NotNull InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof Menu menu) || menu.closed) return;

        menu.closed = true;
        menu.answer.decline();
    }

    private static ItemStack icon(Material material, Component name, List<Component> lore) {
        ItemStack icon = ItemStack.of(material);
        icon.editMeta(meta -> {
            meta.displayName(plain(name));
            meta.lore(lore.stream().map(ChestView::plain).toList());
        });
        return icon;
    }

    /** Item names and lore are purple and italic unless told otherwise. */
    private static Component plain(Component text) {
        return Component.empty().color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false).append(text);
    }

    /** Lore does not support line breaks, so every line has to become its own entry. */
    static List<Component> splitLines(List<Component> texts) {
        List<Component> lines = new ArrayList<>();
        for (Component text : texts) {
            List<TextComponent.Builder> current = new ArrayList<>();
            current.add(Component.text());
            appendLines(text, Style.empty(), current);
            current.forEach(line -> lines.add(line.build()));
        }
        return lines;
    }

    private static void appendLines(Component node, Style inherited,
                                    List<TextComponent.Builder> lines) {
        var style = inherited.merge(node.style());

        if (node instanceof TextComponent text) {
            String[] parts = text.content().split("\n", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) lines.add(Component.text());
                if (!parts[i].isEmpty()) lines.getLast().append(Component.text(parts[i], style));
            }
        } else {
            lines.getLast().append(node.children(List.of()).style(style));
        }

        for (Component child : node.children()) appendLines(child, style, lines);
    }

    private static final class Menu implements InventoryHolder {

        private final Inventory inventory;
        private final Answer answer;
        private boolean closed;

        private Menu(JavaPlugin plugin, Prompt prompt, Answer answer) {
            this.answer = answer;
            this.inventory = plugin.getServer().createInventory(this, SIZE, prompt.title());

            List<Component> details = splitLines(prompt.details());
            this.inventory.setItem(CONFIRM_SLOT, icon(Material.LIME_CONCRETE, prompt.confirmLabel(), details));
            this.inventory.setItem(ITEM_SLOT, prompt.item().clone());
            this.inventory.setItem(DECLINE_SLOT, icon(Material.RED_CONCRETE, prompt.declineLabel(), List.of()));
        }

        @Override
        public @NotNull Inventory getInventory() {
            return this.inventory;
        }
    }
}
