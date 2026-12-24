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

import java.util.ArrayList;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.config.CommandKey;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.manager.VanishManager;

public class VanishCommand {

  public static final String PERM_SELF = "terracraft.core.vanish";
  public static final String PERM_OTHERS = "terracraft.core.vanish.others";

  private final TerraCorePlugin plugin;

  public VanishCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("vanish")
        .aliases("v")
        .permission(PERM_SELF)
        .executesPlayer((player, args) -> {
          if (isWorldDisabled(player)) {
            plugin.msg().send(player, LangKey.VANISH_DISABLED_WORLD);
            return;
          }
          if (!plugin.cooldowns().check(player, CommandKey.VANISH)) return;

          boolean nowHidden = plugin.vanish().toggle(player);
          plugin
              .msg()
              .actionBar(player, nowHidden ? LangKey.VANISH_ENABLED : LangKey.VANISH_DISABLED);
          plugin.msg().sound(player, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.2f);
          plugin
              .msg()
              .logAction(
                  player, "/vanish", "player", player.getName(), "state", nowHidden ? "on" : "off");
          plugin.stats().increment(player, "vanish");
        })
        .register();

    new Cmd("vanish")
        .subcommand(
            new Cmd("list")
                .permission(VanishManager.PERM_SEE)
                .executes((sender, args) -> {
                  var all = plugin.vanish().all();
                  if (all.isEmpty()) {
                    plugin.msg().send(sender, LangKey.VANISH_LIST_EMPTY);
                    return;
                  }

                  var online = new ArrayList<Player>();
                  for (var id : all) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) online.add(p);
                  }

                  if (online.isEmpty()) {
                    plugin.msg().send(sender, LangKey.VANISH_LIST_EMPTY);
                    plugin
                        .getLogger()
                        .warning(
                            "VanishManager содержит "
                                + all.size()
                                + " офлайн-игроков — почистите их при PlayerQuitEvent");
                    return;
                  }

                  plugin.msg().sendRaw(sender, LangKey.VANISH_LIST_HEADER, "value", online.size());

                  Component hoverText =
                      plugin.msg().componentAny(sender, LangKey.VANISH_LIST_HOVER);

                  for (Player p : online) {
                    Component entry =
                        plugin
                            .msg()
                            .mini()
                            .deserialize("<dark_gray>  • <white>" + p.getName())
                            .hoverEvent(HoverEvent.showText(hoverText))
                            .clickEvent(ClickEvent.runCommand("/tp " + p.getName()));

                    sender.sendMessage(entry);
                  }
                }))
        .register();

    new Cmd("vanish")
        .permission(PERM_OTHERS)
        .arguments(Args.playerArg("target"))
        .executes((sender, args) -> {
          String name = (String) args.get("target");
          Player target = Bukkit.getPlayerExact(name);
          if (target == null) {
            plugin.msg().send(sender, LangKey.PLAYER_NOT_FOUND, "player", name);
            return;
          }
          if (isWorldDisabled(target)) {
            plugin.msg().send(sender, LangKey.VANISH_DISABLED_WORLD);
            return;
          }
          if (!plugin.cooldowns().check(target, CommandKey.VANISH)) return;

          boolean nowHidden = plugin.vanish().toggle(target);
          plugin
              .msg()
              .send(
                  sender,
                  nowHidden ? LangKey.VANISH_OTHER_ENABLED : LangKey.VANISH_OTHER_DISABLED,
                  "player",
                  target.getName());

          if (!target.equals(sender)) {
            plugin
                .msg()
                .actionBar(target, nowHidden ? LangKey.VANISH_ENABLED : LangKey.VANISH_DISABLED);
            plugin.msg().sound(target, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.2f);
          }
          plugin
              .msg()
              .logAction(
                  sender, "/vanish", "player", target.getName(), "state", nowHidden ? "on" : "off");
          if (sender instanceof Player p) plugin.stats().increment(p, "vanish");
        })
        .register();
  }

  private boolean isWorldDisabled(@NotNull Player p) {
    return plugin.config().get().worlds().vanishDisabledWorlds().contains(p.getWorld().getName());
  }
}
