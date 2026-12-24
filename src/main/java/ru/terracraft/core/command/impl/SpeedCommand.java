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
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.config.AdminToolsConfig;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

public class SpeedCommand {

  public static final String PERM_SELF = "terracraft.core.speed";
  public static final String PERM_OTHERS = "terracraft.core.speed.others";

  private final TerraCorePlugin plugin;

  public SpeedCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("speed")
        .permission(PERM_SELF)
        .arguments(Arg.integer("level", 0, 10))
        .optional(Arg.literals("mode", "walk", "fly"))
        .executesPlayer((player, args) -> {
          int level = (int) args.get("level");
          String mode = args.getOrDefault("mode", "walk");
          apply(player, player, level, mode);
        })
        .register();

    new Cmd("speed")
        .permission(PERM_OTHERS)
        .arguments(Arg.integer("level", 0, 10))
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
                int level = (int) args.get("level");
                apply(sender, target, level, "walk");
              });
        })
        .register();

    new Cmd("speed")
        .permission(PERM_OTHERS)
        .arguments(Arg.integer("level", 0, 10))
        .arguments(Arg.literals("mode", "walk", "fly"))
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
                int level = (int) args.get("level");
                String mode = (String) args.get("mode");
                apply(sender, target, level, mode);
              });
        })
        .register();
  }

  private void apply(
      @NotNull CommandSender sender, @NotNull Player target, int level, @NotNull String mode) {
    AdminToolsConfig.Speed cfg = plugin.config().get().speed();
    float value =
        level == 0
            ? (float) (mode.equals("fly") ? cfg.flyDefault() : cfg.walkDefault())
            : level / 10f;

    if (mode.equals("fly")) target.setFlySpeed(value);
    else target.setWalkSpeed(value);

    LangKey key =
        level == 0
            ? LangKey.SPEED_RESET
            : (mode.equals("fly") ? LangKey.SPEED_SET_FLY : LangKey.SPEED_SET_WALK);

    if (target.equals(sender)) {
      plugin.msg().actionBar(target, key, "value", level);
    } else {
      plugin.msg().send(sender, key, "player", target.getName(), "value", level);
    }

    plugin.msg().sound(target, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.5f);
  }
}
