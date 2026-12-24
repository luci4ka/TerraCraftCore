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

public class ExtCommand {

  public static final String PERM_SELF = "terracraft.core.ext";
  public static final String PERM_OTHERS = "terracraft.core.ext.others";

  private final TerraCorePlugin plugin;

  public ExtCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("ext")
        .permission(PERM_SELF)
        .executesPlayer((player, args) -> {
          if (player.getFireTicks() <= 0) {
            plugin.msg().send(player, LangKey.EXT_NOT_BURNING);
            return;
          }
          player.setFireTicks(0);
          plugin.msg().actionBar(player, LangKey.EXT_SUCCESS);
          plugin.msg().sound(player, Sound.BLOCK_FIRE_EXTINGUISH, 0.6f, 1.0f);
          plugin.msg().logAction(player, "/ext", "player", player.getName());
          plugin.stats().increment(player, "ext");
        })
        .register();

    new Cmd("ext")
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
                if (target.getFireTicks() <= 0) {
                  plugin.msg().send(sender, LangKey.EXT_NOT_BURNING);
                  return;
                }

                target.setFireTicks(0);
                plugin.msg().send(sender, LangKey.EXT_OTHER, "player", target.getName());
                plugin.msg().actionBar(target, LangKey.EXT_SUCCESS);
                plugin.msg().sound(target, Sound.BLOCK_FIRE_EXTINGUISH, 0.6f, 1.0f);
                plugin.msg().logAction(sender, "/ext", "player", target.getName());
                if (sender instanceof Player p) plugin.stats().increment(p, "ext");
              });
        })
        .register();
  }
}
