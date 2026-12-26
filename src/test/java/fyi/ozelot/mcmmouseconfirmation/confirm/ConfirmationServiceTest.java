package fyi.ozelot.mcmmouseconfirmation.confirm;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import fyi.ozelot.mcmmouseconfirmation.config.Settings;
import fyi.ozelot.mcmmouseconfirmation.config.TestSettings;
import fyi.ozelot.mcmmouseconfirmation.view.ChestView;
import fyi.ozelot.mcmmouseconfirmation.view.Prompt;
import fyi.ozelot.mcmmouseconfirmation.view.PromptView;
import fyi.ozelot.mcmmouseconfirmation.view.ViewSelector;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

class ConfirmationServiceTest {

    private ServerMock server;
    private JavaPlugin plugin;
    private PlayerMock player;
    private Block anvil;
    private Settings settings;
    private FakeMcMMO mcMMO;
    private RecordingView dialog;
    private ChestView chest;
    private int protocol;

    @BeforeEach
    void setUp() {
        this.server = MockBukkit.mock();
        this.plugin = MockBukkit.createMockPlugin();
        WorldMock world = this.server.addSimpleWorld("test");
        this.anvil = world.getBlockAt(0, 10, 0);
        this.anvil.setType(Material.GOLD_BLOCK);

        this.player = this.server.addPlayer();
        this.player.setGameMode(GameMode.SURVIVAL);
        this.player.teleport(new Location(world, 2, 10, 0));
        this.hold(Material.DIAMOND_SWORD);

        this.settings = TestSettings.of("");
        this.protocol = 1000;
        this.mcMMO = new FakeMcMMO();
        this.dialog = new RecordingView();
        this.chest = new ChestView(this.plugin);

        ConfirmationService service = new ConfirmationService(this.plugin, () -> this.settings, this.mcMMO,
            new ViewSelector(this.dialog, this.chest, id -> this.protocol));
        this.mcMMO.service = service;

        // mcMMO is enabled first, so its listener also comes first within the same priority.
        this.server.getPluginManager().registerEvents(this.mcMMO, this.plugin);
        this.server.getPluginManager().registerEvents(service, this.plugin);
        this.server.getPluginManager().registerEvents(this.chest, this.plugin);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void clickingOnlyAsks() {
        this.click();

        assertEquals(1, this.dialog.opened.size());
        this.assertUntouched();
    }

    @Test
    void confirmingPerformsTheActionExactlyOnce() {
        this.click();
        this.dialog.last().confirm();
        this.dialog.last().confirm();
        this.server.getScheduler().performTicks(100);

        assertEquals(1, this.mcMMO.performed);
        assertEquals(1, this.dialog.opened.size(), "confirming must not ask again");
        assertEquals(this.anvil.getLocation(), this.mcMMO.lastAnvil);
        assertTrue(this.player.getInventory().getItemInMainHand().isEmpty());
    }

    @Test
    void aConfirmationIsNotReusedForTheNextClick() {
        this.click();
        this.dialog.last().confirm();
        this.hold(Material.NETHERITE_SWORD);
        this.server.getScheduler().performTicks(20);
        this.click();

        assertEquals(1, this.mcMMO.performed);
        assertEquals(2, this.dialog.opened.size());
    }

    @Test
    void theTokenIsClearedWhenMcMMOFails() {
        this.click();
        this.mcMMO.failure = new IllegalStateException("test");
        assertThrows(IllegalStateException.class, () -> this.dialog.last().confirm());

        this.mcMMO.failure = null;
        this.server.getScheduler().performTicks(20);
        this.click();

        assertEquals(2, this.dialog.opened.size());
        this.assertUntouched();
    }

    @Test
    void recursiveUseIsBlocked() {
        this.click();
        this.mcMMO.recursive = true;
        this.dialog.last().confirm();

        assertEquals(1, this.mcMMO.performed);
        assertEquals(1, this.dialog.opened.size());
    }

    @Test
    void decliningKeepsTheItem() {
        this.click();
        this.dialog.last().decline();
        this.dialog.last().confirm();

        this.assertUntouched();
        this.assertTold("Cancelled. Your item was not changed.");
    }

    @Test
    void swappingTheItemAborts() {
        this.click();
        this.hold(Material.NETHERITE_SWORD);
        this.dialog.last().confirm();

        this.assertUntouched();
        this.assertTold("Cancelled: you are no longer holding the same item.");
    }

    @Test
    void walkingAwayAborts() {
        this.click();
        this.player.teleport(new Location(this.anvil.getWorld(), 20, 10, 0));
        this.dialog.last().confirm();

        this.assertUntouched();
        this.assertTold("Cancelled: you are too far from the anvil.");
    }

    @Test
    void changingTheWorldAborts() {
        this.click();
        this.player.teleport(new Location(this.server.addSimpleWorld("other"), 2, 10, 0));
        this.dialog.last().confirm();

        this.assertUntouched();
        this.assertTold("Cancelled: you are too far from the anvil.");
    }

    @Test
    void breakingTheAnvilAborts() {
        this.click();
        this.anvil.setType(Material.AIR);
        this.dialog.last().confirm();

        this.assertUntouched();
        this.assertTold("Cancelled: the anvil is no longer there.");
    }

    @Test
    void theWindowClosesAfterTheTimeout() {
        this.click();
        this.server.getScheduler().performTicks(30 * 20 + 1);

        assertEquals(1, this.dialog.closed);
        this.assertTold("Cancelled: you did not confirm in time.");

        this.dialog.last().confirm();
        this.assertUntouched();
    }

    @Test
    void aBurstOfClicksAsksOnce() {
        for (int i = 0; i < 5; i++) {
            this.click();
            this.server.getScheduler().performTicks(1);
        }

        assertEquals(1, this.dialog.opened.size());
        this.assertUntouched();
    }

    @Test
    void onlyTheNewestWindowCounts() {
        this.click();
        this.server.getScheduler().performTicks(20);
        this.click();

        this.dialog.opened.getFirst().confirm();
        this.assertUntouched();

        this.dialog.last().confirm();
        assertEquals(1, this.mcMMO.performed);
    }

    @Test
    void theItemUseFollowingTheClickIsDenied() {
        this.click();

        PlayerInteractEvent use = new PlayerInteractEvent(this.player, Action.RIGHT_CLICK_AIR,
            this.player.getInventory().getItemInMainHand(), null, BlockFace.SELF, EquipmentSlot.HAND);
        this.server.getPluginManager().callEvent(use);
        assertEquals(Event.Result.DENY, use.useItemInHand());

        this.server.getScheduler().performTicks(20);
        PlayerInteractEvent later = new PlayerInteractEvent(this.player, Action.RIGHT_CLICK_AIR,
            this.player.getInventory().getItemInMainHand(), null, BlockFace.SELF, EquipmentSlot.HAND);
        this.server.getPluginManager().callEvent(later);
        assertNotEquals(Event.Result.DENY, later.useItemInHand());
    }

    @Test
    void aDifferentRepairMaterialAborts() {
        this.mcMMO.cost = ItemStack.of(Material.DIAMOND);
        this.click();
        this.mcMMO.cost = ItemStack.of(Material.EMERALD);
        this.dialog.last().confirm();

        this.assertUntouched();
        this.assertTold("Cancelled: the repair material in your inventory has changed.");
    }

    @Test
    void usesWithoutAClickAreBlocked() {
        this.mcMMO.perform(this.player, AnvilAction.SALVAGE, this.anvil.getLocation());
        this.server.getScheduler().performTicks(1);

        this.assertUntouched();
        assertTrue(this.dialog.opened.isEmpty());
    }

    @Test
    void bypassAndDisabledActionsAreNotAsked() {
        this.settings = TestSettings.of("salvage: {enabled: false}");
        this.click();
        assertEquals(1, this.mcMMO.performed);

        this.settings = TestSettings.of("");
        this.player.addAttachment(this.plugin, ConfirmationService.BYPASS_PERMISSION, true);
        this.hold(Material.DIAMOND_SWORD);
        this.click();
        assertEquals(2, this.mcMMO.performed);
        assertTrue(this.dialog.opened.isEmpty());
    }

    @Test
    void oldClientsInVanillaModeAreNotAsked() {
        this.protocol = 770;
        this.settings = TestSettings.of("legacy-clients: {fallback: VANILLA}");
        this.click();

        assertEquals(1, this.mcMMO.performed);
    }

    @Test
    void oldClientsConfirmInAChest() {
        this.protocol = 770;
        this.click();
        this.server.getScheduler().performTicks(1);
        assertTrue(this.dialog.opened.isEmpty());

        this.clickMenu(11, ClickType.RIGHT);
        this.assertUntouched();
        this.clickMenu(13, ClickType.LEFT);
        this.assertUntouched();
        this.clickMenu(11, ClickType.LEFT);
        assertEquals(1, this.mcMMO.performed);
    }

    @Test
    void oldClientsDeclineByClosingTheChest() {
        this.protocol = 770;
        this.click();
        this.server.getScheduler().performTicks(1);
        this.player.closeInventory();

        this.assertUntouched();
        this.assertTold("Cancelled. Your item was not changed.");
    }

    private void click() {
        this.server.getPluginManager().callEvent(new PlayerInteractEvent(this.player, Action.RIGHT_CLICK_BLOCK,
            this.player.getInventory().getItemInMainHand(), this.anvil, BlockFace.UP, EquipmentSlot.HAND));
    }

    private void clickMenu(int slot, ClickType type) {
        InventoryClickEvent event = new InventoryClickEvent(this.player.getOpenInventory(),
            InventoryType.SlotType.CONTAINER, slot, type, InventoryAction.PICKUP_ALL);
        this.server.getPluginManager().callEvent(event);
        assertTrue(event.isCancelled());
        this.server.getScheduler().performTicks(1);
    }

    private void hold(Material material) {
        this.player.getInventory().setItemInMainHand(ItemStack.of(material));
    }

    private void assertUntouched() {
        assertEquals(0, this.mcMMO.performed);
        assertFalse(this.player.getInventory().getItemInMainHand().isEmpty());
    }

    private void assertTold(String expected) {
        Component message = this.player.nextComponentMessage();
        assertNotNull(message);
        assertEquals(expected, PlainTextComponentSerializer.plainText().serialize(message));
    }

    /** Reproduces how mcMMO handles anvil clicks: at LOWEST, cancelling the click and acting inside of it. */
    private static final class FakeMcMMO implements AnvilGateway, Listener {

        private ConfirmationService service;
        private ItemStack cost;
        private RuntimeException failure;
        private boolean recursive;
        private int performed;
        private Location lastAnvil;

        @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
        public void onInteract(PlayerInteractEvent event) {
            if (event.getClickedBlock() == null || event.getClickedBlock().getType() != Material.GOLD_BLOCK) return;

            event.setUseItemInHand(Event.Result.ALLOW);
            event.setCancelled(true);
            this.perform(event.getPlayer(), AnvilAction.SALVAGE, event.getClickedBlock().getLocation());
        }

        @Override
        public boolean isAnvil(AnvilAction action, Material material) {
            return material == Material.GOLD_BLOCK;
        }

        @Override
        public boolean canUse(Player player, AnvilAction action) {
            return true;
        }

        @Override
        public void perform(Player player, AnvilAction action, Location location) {
            if (this.failure != null) throw this.failure;

            ItemStack item = player.getInventory().getItemInMainHand();
            Check check = new Check();
            this.service.intercept(player, new AnvilRequest(action, item, this.cost, () -> new Prompt(
                Component.text("title"), item, List.of(Component.text("details")),
                Component.text("yes"), Component.text("no"))), check);
            if (check.isCancelled()) return;

            if (this.recursive) this.perform(player, action, location);

            this.performed++;
            this.lastAnvil = location.clone();
            player.getInventory().setItemInMainHand(ItemStack.empty());
        }
    }

    private static final class Check implements Cancellable {

        private boolean cancelled;

        @Override
        public boolean isCancelled() {
            return this.cancelled;
        }

        @Override
        public void setCancelled(boolean cancel) {
            this.cancelled = cancel;
        }
    }

    private static final class RecordingView implements PromptView {

        private final List<Answer> opened = new ArrayList<>();
        private int closed;

        @Override
        public void open(Player player, Prompt prompt, Answer answer) {
            this.opened.add(answer);
        }

        @Override
        public void close(Player player) {
            this.closed++;
        }

        private Answer last() {
            return this.opened.getLast();
        }
    }
}
