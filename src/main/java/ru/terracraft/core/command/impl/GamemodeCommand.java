/*
 * TerraCraftCore
 * Copyright (c) 2026 luci4ka
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package ru.terracraft.core.command.impl;

import module java.base;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

public class GamemodeCommand {

  public static final String PERM_SELF = "terracraft.core.gamemode";
  public static final String PERM_OTHERS = "terracraft.core.gamemode.others";

  private static final Map<String, GameMode> MODES = new LinkedHashMap<>();

  static {
    MODES.put("survival", GameMode.SURVIVAL);
    MODES.put("s", GameMode.SURVIVAL);
    MODES.put("0", GameMode.SURVIVAL);
    MODES.put("creative", GameMode.CREATIVE);
    MODES.put("c", GameMode.CREATIVE);
    MODES.put("1", GameMode.CREATIVE);
    MODES.put("adventure", GameMode.ADVENTURE);
    MODES.put("a", GameMode.ADVENTURE);
    MODES.put("2", GameMode.ADVENTURE);
    MODES.put("spectator", GameMode.SPECTATOR);
    MODES.put("sp", GameMode.SPECTATOR);
    MODES.put("3", GameMode.SPECTATOR);
  }

  private static final String[] MODE_ARGS;

  static {
    MODE_ARGS = new String[MODES.size() + 1];
    int i = 0;
    for (String key : MODES.keySet()) MODE_ARGS[i++] = key;
    MODE_ARGS[i] = "back";
  }

  private final TerraCorePlugin plugin;

  public GamemodeCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("gamemode")
        .aliases("gm")
        .permission(PERM_SELF)
        .arguments(Arg.literals("mode", MODE_ARGS))
        .executesPlayer((player, args) -> {
          apply(player, player, (String) args.get("mode"));
        })
        .register();

    new Cmd("gamemode")
        .aliases("gm")
        .permission(PERM_OTHERS)
        .arguments(Arg.literals("mode", MODE_ARGS))
        .arguments(Args.playerArg("target"))
        .executes((sender, args) -> {
          String name = (String) args.get("target");
          Player target = Bukkit.getPlayerExact(name);
          if (target == null) {
            plugin.msg().send(sender, LangKey.PLAYER_NOT_FOUND, "player", name);
            return;
          }
          Tasks.forPlayer(
              plugin,
              target,
              () -> {
                apply(sender, target, (String) args.get("mode"));
              });
        })
        .register();
  }

  private void apply(@NotNull CommandSender sender, @NotNull Player target, @NotNull String raw) {
    String mode = raw.toLowerCase(Locale.ROOT);

    if (mode.equals("back")) {
      GameMode prev = plugin.gamemodes().popPrevious(target);
      if (prev == null) {
        plugin.msg().send(sender, LangKey.GAMEMODE_INVALID, "value", raw);
        return;
      }
      target.setGameMode(prev);
      plugin.gamemodes().setCurrent(target, prev);

      Component localizedName = localizedName(prev, target.locale());

      if (!target.equals(sender)) {
        Component senderName = localizedName(prev, senderLocale(sender));

        plugin
            .msg()
            .send(
                sender, LangKey.GAMEMODE_RESTORED, "player", target.getName(), "value", senderName);
        plugin.msg().send(target, LangKey.GAMEMODE_RECEIVED, "value", localizedName);
      } else {
        plugin
            .msg()
            .send(
                sender,
                LangKey.GAMEMODE_RESTORED,
                "player",
                target.getName(),
                "value",
                localizedName);
      }

      plugin.msg().sound(target, Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.5f);
      return;
    }

    GameMode parsed = MODES.get(mode);
    if (parsed == null) {
      plugin.msg().send(sender, LangKey.GAMEMODE_INVALID, "value", raw);
      return;
    }

    if (target.getGameMode() != parsed) {
      plugin.gamemodes().remember(target, target.getGameMode());
    }
    target.setGameMode(parsed);
    plugin.gamemodes().setCurrent(target, parsed);

    Component senderName = localizedName(parsed, senderLocale(sender));
    Component targetName = localizedName(parsed, target.locale());

    if (target.equals(sender)) {
      plugin.msg().send(sender, LangKey.GAMEMODE_SET_SELF, "value", senderName);
    } else {
      plugin
          .msg()
          .send(
              sender, LangKey.GAMEMODE_SET_OTHER, "player", target.getName(), "value", senderName);
      plugin.msg().send(target, LangKey.GAMEMODE_RECEIVED, "value", targetName);
    }

    plugin.msg().sound(target, Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.2f);

    if (sender instanceof Player p) {
      plugin.stats().increment(p, "gamemode");
    }
  }

  private @NotNull Locale senderLocale(@NotNull CommandSender sender) {
    return (sender instanceof Player p) ? p.locale() : Locale.US;
  }

  /** Локализованное имя режима как готовый Component (безопасная подстановка). */
  private @NotNull Component localizedName(@NotNull GameMode mode, @NotNull Locale locale) {
    LangKey key = langKeyOf(mode);
    if (plugin.lang().raw(locale, key) == null) {
      return Component.text(mode.name().toLowerCase(Locale.ROOT));
    }
    return plugin.lang().component(locale, key);
  }

  private @NotNull LangKey langKeyOf(@NotNull GameMode mode) {
    return switch (mode) {
      case SURVIVAL -> LangKey.GAMEMODE_NAME_SURVIVAL;
      case CREATIVE -> LangKey.GAMEMODE_NAME_CREATIVE;
      case ADVENTURE -> LangKey.GAMEMODE_NAME_ADVENTURE;
      case SPECTATOR -> LangKey.GAMEMODE_NAME_SPECTATOR;
    };
  }
}
