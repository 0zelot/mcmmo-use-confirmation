# mcmmo-use-confirmation

A Paper plugin that asks players to confirm [mcMMO](https://github.com/mcMMO-Dev/mcMMO) **Repair** and **Salvage** in a
dialog that shows what is about to happen.

mcMMO has its own confirmation, but it only means "click again within 3 seconds". Players who right-click quickly go
straight through it and lose their item before they can read the message. This plugin opens a real window instead, and
nothing happens until the player presses the button.

## What players see

**Salvage**: the item, the materials they get back, what happens to its enchantments, and a warning that the item will
be destroyed.

**Repair**: the item, its durability before and after, the chance of Super Repair, the material that is used up, and
the odds that Arcane Forging keeps, lowers or removes each enchantment at the player's current rank.

Before a confirmed action is performed, everything is checked again. It is cancelled, and the item left untouched, if
the player is holding a different item, is too far away or in another world, if the anvil is gone, or if the time ran
out.

## Requirements

- Paper or Purpur 26.3
- Java 25
- mcMMO 2.3.x (built against commit `9a03017`)
- Optional: ViaVersion, to detect clients that are too old for dialogs

## Installation

1. Put the jar in `plugins/`.
2. Turn off mcMMO's own confirmation in `plugins/mcMMO/config.yml`:

   ```yaml
   Skills:
       Repair:
           Confirm_Required: false
       Salvage:
           Confirm_Required: false
   ```

   Otherwise players are first told to click again, and only then see the dialog. The plugin logs a warning on startup
   if this is still turned on.
3. Restart the server.

## Commands and permissions

| Command | Permission | Default |
| --- | --- | --- |
| `/mcmmoconfirm reload` | `mcmmoconfirm.reload` | op |

| Permission | Description | Default |
| --- | --- | --- |
| `mcmmoconfirm.bypass` | Repairs and salvages without the confirmation window. | nobody |

Permission plugins that grant `*` also grant the bypass.

## Configuration

| Key | Description |
| --- | --- |
| `repair.enabled`, `salvage.enabled` | Which anvils ask for confirmation. |
| `confirmation.timeout-seconds` | How long the player has to decide (1 to 3600). |
| `confirmation.max-anvil-distance` | How far from the anvil the player may be when confirming, in blocks. |
| `legacy-clients.fallback` | `CHEST_GUI` or `VANILLA`, see below. |
| `debug` | Logs every prompt and its outcome: player, action, item and result. |
| `messages` | Every text shown to players, in [MiniMessage](https://docs.papermc.io/adventure/minimessage/format/). |

To translate the plugin, edit `messages` and run `/mcmmoconfirm reload`. The available placeholders are listed above
each message. An empty message is left out. Item and enchantment names are translated by the client.

Debug lines are logged at INFO level with a `[DEBUG]` prefix, so no logging configuration changes are needed.

## Older clients

Dialogs exist since Minecraft 1.21.6. When ViaVersion is installed on the same server, players on older clients get the
configured fallback:

- `CHEST_GUI` asks in a chest menu. Only left clicks count, so that a player who is still right-clicking cannot confirm
  by accident.
- `VANILLA` does not ask and leaves the click to mcMMO. mcMMO's own confirmation is a global option, so with
  `Confirm_Required: false` these players get no confirmation at all.

If ViaVersion only runs on a proxy, this server cannot see client versions and sends dialogs to everyone.

## Good to know

- **Chances instead of results.** mcMMO rolls Arcane Salvage and Super Repair before other plugins can step in, and
  rolls them again when the action is performed. The dialog therefore shows the odds, not the discarded roll.
- **Early chat messages.** For the same reason mcMMO may announce such a roll (for example "That felt easy." or a
  failed Arcane Salvage) in chat when the dialog opens. That message is about the discarded roll.
- **Anvil uses triggered by other plugins.** An mcMMO repair or salvage that was not caused by a click on an anvil is
  blocked and logged, because there is no anvil to confirm it at.

## Building

Requires JDK 25 and Maven:

```
mvn package
```

The jar is written to `target/`. Tests run as part of the build.

## Author

Ozelot, [ozelot.fyi](https://ozelot.fyi), contact@ozelot.fyi

## License

[MIT](LICENSE)
