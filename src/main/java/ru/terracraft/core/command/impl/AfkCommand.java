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
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

/**
 * /afk — toggle себе /afk &lt;player&gt; — toggle другому (право {@value #PERM_OTHERS})
 *
 * <p>Кулдауна нет — переключение дёшево и часто используется.
 */
public class AfkCommand {

  public static final String PERM = "terracraft.core.afk";
  public static final String PERM_OTHERS = "terracraft.core.afk.others";

  private final TerraCorePlugin plugin;

  public AfkCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    // ==== /afk (self toggle) ====
    new Cmd("afk")
        .permission(PERM)
        .executesPlayer((player, args) -> {
          boolean nowAfk = !plugin.afk().isAfk(player.getUniqueId());
          plugin.afk().set(player, nowAfk);
          plugin.msg().actionBar(player, nowAfk ? LangKey.AFK_ENABLED : LangKey.AFK_DISABLED);
          plugin.msg().logAction(player, "/afk", "state", nowAfk ? "on" : "off");
        })
        .register();

    // ==== /afk <player> (other) ====
    new Cmd("afk")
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
                boolean nowAfk = !plugin.afk().isAfk(target.getUniqueId());
                plugin.afk().set(target, nowAfk);

                // Сообщение сендеру
                plugin
                    .msg()
                    .send(
                        sender,
                        nowAfk ? LangKey.AFK_OTHER_ENABLED : LangKey.AFK_OTHER_DISABLED,
                        "player",
                        target.getName());

                // Target'у — если это не тот же игрок
                if (!target.equals(sender)) {
                  plugin
                      .msg()
                      .actionBar(target, nowAfk ? LangKey.AFK_ENABLED : LangKey.AFK_DISABLED);
                }

                plugin
                    .msg()
                    .logAction(
                        sender, "/afk", "player", target.getName(), "state", nowAfk ? "on" : "off");
              });
        })
        .register();
  }
}
