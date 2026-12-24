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

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.config.CommandKey;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

public class EnderchestCommand {

  public static final String PERM_SELF = "terracraft.core.enderchest";
  public static final String PERM_OTHERS = "terracraft.core.enderchest.others";

  private final TerraCorePlugin plugin;

  public EnderchestCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("enderchest")
        .aliases("ec", "echest")
        .permission(PERM_SELF)
        .executesPlayer((player, args) -> {
          if (isWorldDisabled(player)) {
            plugin.msg().send(player, LangKey.ENDERCHEST_DISABLED_WORLD);
            return;
          }
          if (!plugin.cooldowns().check(player, CommandKey.ENDERCHEST)) return;

          player.openInventory(player.getEnderChest());
          plugin.msg().actionBar(player, LangKey.ENDERCHEST_OPENED_SELF);
          plugin.msg().sound(player, Sound.BLOCK_ENDER_CHEST_OPEN, 0.7f, 1.0f);
        })
        .register();

    new Cmd("enderchest")
        .aliases("ec", "echest")
        .permission(PERM_OTHERS)
        .arguments(Args.playerArg("target"))
        .executesPlayer((player, args) -> {
          String name = (String) args.get("target");
          Player target = Bukkit.getPlayerExact(name);
          if (target == null) {
            plugin.msg().send(player, LangKey.PLAYER_NOT_FOUND, "player", name);
            return;
          }
          Tasks.forPlayer(
              plugin,
              target,
              () -> {
                if (isWorldDisabled(target)) {
                  plugin.msg().send(player, LangKey.ENDERCHEST_DISABLED_WORLD);
                  return;
                }
                if (!plugin.cooldowns().check(player, CommandKey.ENDERCHEST)) return;

                // Ссылку на эндер-сундук берём в потоке цели,
                // а открываем — в потоке того, кто смотрит (Folia-safe).
                Inventory enderChest = target.getEnderChest();
                Tasks.forPlayer(
                    plugin,
                    player,
                    () -> {
                      if (!player.isOnline()) return;

                      player.openInventory(enderChest);

                      plugin
                          .msg()
                          .actionBar(
                              player, LangKey.ENDERCHEST_OPENED_OTHER, "player", target.getName());

                      if (!target.equals(player)) {
                        Tasks.forPlayer(
                            plugin,
                            target,
                            () -> {
                              plugin
                                  .msg()
                                  .actionBar(
                                      target,
                                      LangKey.ENDERCHEST_OPENED_FOR_TARGET,
                                      "player",
                                      player.getName());
                              plugin.msg().sound(target, Sound.BLOCK_ENDER_CHEST_OPEN, 0.5f, 1.2f);
                            });
                      }

                      plugin.msg().logAction(player, "/enderchest", "target", target.getName());
                    });
              });
        })
        .register();
  }

  private boolean isWorldDisabled(@NotNull Player p) {
    return plugin
        .config()
        .get()
        .worlds()
        .workbenchDisabledWorlds()
        .contains(p.getWorld().getName());
  }
}
