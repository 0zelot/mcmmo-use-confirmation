package fyi.ozelot.mcmmouseconfirmation.confirm;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import fyi.ozelot.mcmmouseconfirmation.config.Settings;
import fyi.ozelot.mcmmouseconfirmation.view.Prompt;
import fyi.ozelot.mcmmouseconfirmation.view.PromptView;
import fyi.ozelot.mcmmouseconfirmation.view.ViewSelector;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Holds mcMMO anvil uses back until the player confirms them.
 *
 * <p>mcMMO performs the whole action while it handles the {@link PlayerInteractEvent} of the click:</p>
 * <ol>
 *     <li>mcMMO's check event is cancelled in {@link #intercept}, and the request is kept as a draft, because the
 *     check event does not say which block was clicked.</li>
 *     <li>The same click then reaches {@link #onInteract}, which adds the block and asks the player.</li>
 *     <li>{@link #confirm} validates everything again and performs the action with a one-time {@link Token}, which
 *     lets exactly one check event through.</li>
 * </ol>
 *
 * <p>Everything here runs on the main thread.</p>
 */
public final class ConfirmationService implements Listener {

    public static final String BYPASS_PERMISSION = "mcmmoconfirm.bypass";

    /** How long clicks that were already on their way when the prompt opened are ignored, in ticks. */
    private static final int CLICK_GRACE_TICKS = 10;

    private final JavaPlugin plugin;
    private final Supplier<Settings> settings;
    private final AnvilGateway gateway;
    private final ViewSelector views;

    private final Map<UUID, Draft> drafts = new HashMap<>();
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Map<UUID, Token> tokens = new HashMap<>();

    public ConfirmationService(@NotNull JavaPlugin plugin, @NotNull Supplier<Settings> settings,
                               @NotNull AnvilGateway gateway, @NotNull ViewSelector views) {
        this.plugin = plugin;
        this.settings = settings;
        this.gateway = gateway;
        this.views = views;
    }

    /** Decides about an action that mcMMO is about to perform. Cancels the event unless the action may proceed. */
    public void intercept(@NotNull Player player, @NotNull AnvilRequest request, @NotNull Cancellable event) {
        Token token = this.tokens.get(player.getUniqueId());
        if (token != null) {
            this.redeem(player, token, request, event);
            return;
        }

        Settings settings = this.settings.get();
        if (!settings.isEnabled(request.action()) || player.hasPermission(BYPASS_PERMISSION)) return;

        PromptView view = this.views.select(player, settings.fallbackMode());
        if (view == null) return;

        // Cancel first: whatever goes wrong from here on, the item is safe.
        event.setCancelled(true);

        Draft draft = new Draft(request, view);
        this.drafts.put(player.getUniqueId(), draft);
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            if (!this.drafts.remove(player.getUniqueId(), draft)) return;

            this.plugin.getSLF4JLogger().warn("Blocked mcMMO {} for {}: it was not caused by clicking an anvil.",
                request.action(), player.getName());
        });
    }

    private void redeem(Player player, Token token, AnvilRequest request, Cancellable event) {
        if (token.redeemed || token.action != request.action()) {
            event.setCancelled(true);
            this.plugin.getSLF4JLogger().error("Blocked a recursive mcMMO {} for {} while performing a confirmed {}. "
                    + "Another plugin probably triggers mcMMO anvils from inside mcMMO's own events.",
                request.action(), player.getName(), token.action, new IllegalStateException("Recursive anvil use"));
            return;
        }

        token.redeemed = true;

        // mcMMO picks the material on its own, so it may differ from the one the player agreed to.
        if (token.cost != null && !token.cost.isSimilar(request.cost())) {
            event.setCancelled(true);
            token.costChanged = true;
        }
    }

    // mcMMO cancels the clicks it handles, so cancelled events must not be ignored here.
    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(@NotNull PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Draft draft = this.drafts.remove(player.getUniqueId());
        if (draft == null) return;

        Block anvil = event.getClickedBlock();
        if (anvil == null || !this.gateway.isAnvil(draft.request.action(), anvil.getType())) {
            this.plugin.getSLF4JLogger().warn("Blocked mcMMO {} for {}: the clicked block is not an anvil.",
                draft.request.action(), player.getName());
            return;
        }

        this.ask(player, draft, anvil);
    }

    /**
     * Clients follow a click on a block with a use of the held item, which would put on the very armor the player is
     * being asked about. mcMMO only prevents that for its own confirmation.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onItemUse(@NotNull PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;

        Pending current = this.pending.get(event.getPlayer().getUniqueId());
        if (current == null || !this.isFresh(current)) return;

        if (isSame(event.getItem(), current.request.item())) event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler
    public void onQuit(@NotNull PlayerQuitEvent event) {
        this.drafts.remove(event.getPlayer().getUniqueId());

        Pending current = this.pending.get(event.getPlayer().getUniqueId());
        if (current == null) return;

        this.forget(event.getPlayer(), current);
        this.debug(event.getPlayer(), current, "cancelled (quit)");
    }

    private void ask(Player player, Draft draft, Block anvil) {
        AnvilRequest request = draft.request;

        Pending previous = this.pending.get(player.getUniqueId());
        if (previous != null) {
            // The rest of a burst of clicks must not reopen the window over and over.
            if (this.isFresh(previous) && previous.isFor(request, anvil)) return;

            this.forget(player, previous);
            this.debug(player, previous, "cancelled (replaced)");
        }

        Settings settings = this.settings.get();
        Pending current = new Pending(UUID.randomUUID(), request, anvil.getLocation(), draft.view,
            this.plugin.getServer().getCurrentTick(), System.nanoTime() + settings.timeout().toNanos());
        this.pending.put(player.getUniqueId(), current);

        try {
            Prompt prompt = request.prompt().get();
            draft.view.open(player, prompt, new Answer(player, current.id));
        } catch (RuntimeException e) {
            this.pending.remove(player.getUniqueId(), current);
            this.plugin.getSLF4JLogger().error("Could not ask {} to confirm mcMMO {}, the action was cancelled.",
                player.getName(), request.action(), e);
            settings.messages().send(player, "unavailable");
            return;
        }

        current.timeoutTask = this.plugin.getServer().getScheduler().runTaskLater(this.plugin,
            () -> this.expire(player, current), settings.timeout().toSeconds() * 20L);
        this.debug(player, current, "asked");
    }

    private void expire(Player player, Pending current) {
        if (this.pending.get(player.getUniqueId()) != current) return;

        this.forget(player, current);
        current.view.close(player);
        this.abort(player, current, "timed-out");
    }

    private void confirm(Player player, UUID id) {
        Pending current = this.pending.get(player.getUniqueId());
        if (current == null || !current.id.equals(id)) return;

        this.forget(player, current);

        String problem = this.validate(player, current);
        if (problem != null) {
            this.abort(player, current, problem);
            return;
        }

        Token token = new Token(current.request.action(), current.request.cost());
        this.tokens.put(player.getUniqueId(), token);
        try {
            this.gateway.perform(player, current.request.action(), current.anvil.clone());
        } finally {
            this.tokens.remove(player.getUniqueId());
        }

        if (token.costChanged) {
            this.abort(player, current, "cost-changed");
        } else {
            // Without a check event mcMMO refused on its own, and has already told the player why.
            this.debug(player, current, token.redeemed ? "confirmed" : "confirmed, but refused by mcMMO");
        }
    }

    private void decline(Player player, UUID id) {
        Pending current = this.pending.get(player.getUniqueId());
        if (current == null || !current.id.equals(id)) return;

        this.forget(player, current);
        this.abort(player, current, "declined");
    }

    /** Returns the key of the message explaining why the action can no longer be performed, or null if it can. */
    private @Nullable String validate(Player player, Pending current) {
        if (System.nanoTime() - current.deadline > 0) return "timed-out";

        if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.CREATIVE
            || player.getGameMode() == GameMode.SPECTATOR
            || !this.gateway.canUse(player, current.request.action())) {
            return "unavailable";
        }

        // The distance is checked before the block, so the block is never looked up in an unloaded chunk.
        Location location = player.getLocation();
        double maxDistance = this.settings.get().maxAnvilDistance();
        if (!player.getWorld().equals(current.anvil.getWorld())
            || location.distanceSquared(current.anvil.toCenterLocation()) > maxDistance * maxDistance) {
            return "too-far";
        }

        if (!this.gateway.isAnvil(current.request.action(), current.anvil.getBlock().getType())) return "anvil-gone";

        if (!isSame(player.getInventory().getItemInMainHand(), current.request.item())) return "item-changed";

        return null;
    }

    private void abort(Player player, Pending current, String messageKey) {
        this.settings.get().messages().send(player, messageKey);
        this.debug(player, current, "cancelled (" + messageKey + ")");
    }

    private void forget(Player player, Pending current) {
        this.pending.remove(player.getUniqueId(), current);
        if (current.timeoutTask != null) current.timeoutTask.cancel();
    }

    /** Closes every open prompt. Nothing is performed. */
    public void closeAll() {
        for (Map.Entry<UUID, Pending> entry : List.copyOf(this.pending.entrySet())) {
            Player player = this.plugin.getServer().getPlayer(entry.getKey());
            if (player == null) continue;

            this.forget(player, entry.getValue());
            entry.getValue().view.close(player);
        }
        this.pending.clear();
        this.drafts.clear();
    }

    private boolean isFresh(Pending current) {
        return this.plugin.getServer().getCurrentTick() - current.openedAt < CLICK_GRACE_TICKS;
    }

    private void debug(Player player, Pending current, String outcome) {
        if (!this.settings.get().debug()) return;

        this.plugin.getSLF4JLogger().info("[DEBUG] {} {} {}: {}",
            player.getName(), current.request.action(), current.request.item(), outcome);
    }

    private static boolean isSame(@Nullable ItemStack item, ItemStack expected) {
        // The amount matters too: salvaging clears the whole hand.
        return item != null && item.isSimilar(expected) && item.getAmount() == expected.getAmount();
    }

    /** A request that was held back, but whose anvil is not known yet. Never outlives the click that caused it. */
    private record Draft(AnvilRequest request, PromptView view) {
    }

    /** Lets a single check event through while a confirmed action is being performed. */
    private static final class Token {

        private final AnvilAction action;
        private final @Nullable ItemStack cost;
        private boolean redeemed;
        private boolean costChanged;

        private Token(AnvilAction action, @Nullable ItemStack cost) {
            this.action = action;
            this.cost = cost;
        }
    }

    private static final class Pending {

        private final UUID id;
        private final AnvilRequest request;
        private final Location anvil;
        private final PromptView view;
        private final int openedAt;
        private final long deadline;
        private @Nullable BukkitTask timeoutTask;

        private Pending(UUID id, AnvilRequest request, Location anvil, PromptView view, int openedAt, long deadline) {
            this.id = id;
            this.request = request;
            this.anvil = anvil;
            this.view = view;
            this.openedAt = openedAt;
            this.deadline = deadline;
        }

        private boolean isFor(AnvilRequest request, Block anvil) {
            return this.request.action() == request.action()
                && this.anvil.equals(anvil.getLocation())
                && isSame(request.item(), this.request.item());
        }
    }

    /** The answer to one particular prompt. Only the first one counts, and only while that prompt is pending. */
    private final class Answer implements PromptView.Answer {

        private final Player player;
        private final UUID id;

        private Answer(Player player, UUID id) {
            this.player = player;
            this.id = id;
        }

        @Override
        public void confirm() {
            ConfirmationService.this.confirm(this.player, this.id);
        }

        @Override
        public void decline() {
            ConfirmationService.this.decline(this.player, this.id);
        }
    }
}
