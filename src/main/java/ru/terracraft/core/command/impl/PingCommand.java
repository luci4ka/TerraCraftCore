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
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.config.AdminToolsConfig;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

public class PingCommand {

  public static final String PERM_SELF = "terracraft.core.ping";
  public static final String PERM_OTHERS = "terracraft.core.ping.others";

  private final TerraCorePlugin plugin;

  public PingCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("ping")
        .permission(PERM_SELF)
        .executesPlayer((player, args) -> {
          send(player, player);
        })
        .register();

    new Cmd("ping")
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
                send(sender, target);
              });
        })
        .register();
  }

  private void send(@NotNull CommandSender sender, @NotNull Player target) {
    int ping = target.getPing();
    boolean self = target.equals(sender);

    LangKey key = self ? pickSelfKey(ping) : pickOtherKey(ping);

    if (self) {
      plugin.msg().send(sender, key, "value", ping);
    } else {
      plugin.msg().send(sender, key, "player", target.getName(), "value", ping);
    }
  }

  private @NotNull LangKey pickSelfKey(int ping) {
    AdminToolsConfig.Ping cfg = plugin.config().get().ping();
    if (ping < cfg.goodThreshold()) return LangKey.PING_SELF_GOOD;
    if (ping < cfg.badThreshold()) return LangKey.PING_SELF_MEDIUM;
    return LangKey.PING_SELF_BAD;
  }

  private @NotNull LangKey pickOtherKey(int ping) {
    AdminToolsConfig.Ping cfg = plugin.config().get().ping();
    if (ping < cfg.goodThreshold()) return LangKey.PING_OTHER_GOOD;
    if (ping < cfg.badThreshold()) return LangKey.PING_OTHER_MEDIUM;
    return LangKey.PING_OTHER_BAD;
  }
}
