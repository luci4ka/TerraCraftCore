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
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

public class ClearCommand {

  public static final String PERM_SELF = "terracraft.core.clear";
  public static final String PERM_OTHERS = "terracraft.core.clear.others";

  private final TerraCorePlugin plugin;

  public ClearCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("clear")
        .aliases("clearinventory", "ci")
        .permission(PERM_SELF)
        .executesPlayer((player, args) -> {
          player.getInventory().clear();
          plugin.msg().actionBar(player, LangKey.CLEAR_SUCCESS);
          plugin.msg().sound(player, Sound.ENTITY_ITEM_BREAK, 0.6f, 1.2f);
          plugin.msg().logAction(player, "/clear", "target", "self");
        })
        .register();

    new Cmd("clear")
        .permission(PERM_OTHERS)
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
                target.getInventory().clear();
                plugin.msg().actionBar(target, LangKey.CLEAR_SUCCESS);
                plugin.msg().sound(target, Sound.ENTITY_ITEM_BREAK, 0.6f, 1.2f);

                if (!target.equals(sender)) {
                  plugin.msg().send(sender, LangKey.CLEAR_SUCCESS);
                }

                plugin.msg().logAction(sender, "/clear", "target", target.getName());
              });
        })
        .register();
  }
}
