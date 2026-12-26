package fyi.ozelot.mcmmouseconfirmation;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import fyi.ozelot.mcmmouseconfirmation.config.Settings;
import fyi.ozelot.mcmmouseconfirmation.confirm.AnvilAction;
import fyi.ozelot.mcmmouseconfirmation.confirm.ConfirmationService;
import fyi.ozelot.mcmmouseconfirmation.mcmmo.McMMOBridge;
import fyi.ozelot.mcmmouseconfirmation.mcmmo.McMMOListener;
import fyi.ozelot.mcmmouseconfirmation.view.ChestView;
import fyi.ozelot.mcmmouseconfirmation.view.DialogView;
import fyi.ozelot.mcmmouseconfirmation.view.ViaVersionHook;
import fyi.ozelot.mcmmouseconfirmation.view.ViewSelector;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public final class McmmoUseConfirmationPlugin extends JavaPlugin {

    private Settings settings;
    private ConfirmationService confirmations;

    @Override
    public void onEnable() {
        try {
            this.settings = Settings.load(this);
        } catch (IOException | InvalidConfigurationException e) {
            this.getSLF4JLogger().error("Could not load config.yml, using the default configuration.", e);
            this.settings = Settings.defaults(this);
        }

        PluginManager plugins = this.getServer().getPluginManager();

        McMMOBridge mcMMO = new McMMOBridge();
        ChestView chestView = new ChestView(this);
        ViewSelector views = new ViewSelector(
            new DialogView(), chestView, plugins.isPluginEnabled("ViaVersion") ? new ViaVersionHook() : null);

        this.confirmations = new ConfirmationService(this, () -> this.settings, mcMMO, views);

        plugins.registerEvents(chestView, this);
        plugins.registerEvents(this.confirmations, this);
        plugins.registerEvents(new McMMOListener(this.confirmations, mcMMO, () -> this.settings), this);

        this.warnAboutNativeConfirmation(mcMMO);
    }

    @Override
    public void onDisable() {
        if (this.confirmations != null) this.confirmations.closeAll();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) return false;

        try {
            this.settings = Settings.load(this);
            this.settings.messages().send(sender, "reloaded");
        } catch (IOException | InvalidConfigurationException e) {
            this.getSLF4JLogger().error("Could not reload config.yml, keeping the previous configuration.", e);
            this.settings.messages().send(sender, "reload-failed");
        }
        return true;
    }

    @Override
    public @NotNull List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                               @NotNull String alias, @NotNull String @NotNull [] args) {
        return args.length == 1 && "reload".startsWith(args[0].toLowerCase(Locale.ROOT)) ? List.of("reload") : List.of();
    }

    private void warnAboutNativeConfirmation(McMMOBridge mcMMO) {
        for (AnvilAction action : AnvilAction.values()) {
            if (!this.settings.isEnabled(action) || !mcMMO.hasNativeConfirmation(action)) continue;

            this.getSLF4JLogger().warn("mcMMO still asks players to click twice before this plugin asks them. "
                + "Set Skills.{}.Confirm_Required to false in mcMMO's config.yml.", action.mcMMOName());
        }
    }
}
