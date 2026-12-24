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

import java.util.Collection;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;

/**
 * /list
 *
 * <p>Показывает список игроков онлайн. Наведение на имя — мир и пинг.
 *
 * <p>Право: terracraft.core.list
 */
public class ListCommand {

  public static final String PERM = "terracraft.core.list";

  private final TerraCorePlugin plugin;

  public ListCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("list")
        .aliases("online", "who")
        .permission(PERM)
        .executes((sender, args) -> {
          Collection<? extends Player> players = Bukkit.getOnlinePlayers();

          if (players.isEmpty()) {
            plugin.msg().send(sender, LangKey.LIST_EMPTY);
            return;
          }

          plugin.msg().send(sender, LangKey.LIST_HEADER, "value", players.size());

          for (Player p : players) {
            Component hover =
                plugin
                    .msg()
                    .componentAny(
                        sender,
                        LangKey.LIST_HOVER,
                        "world",
                        p.getWorld().getName(),
                        "ping",
                        p.getPing());
            Component name =
                Component.text(p.getName(), NamedTextColor.AQUA)
                    .hoverEvent(HoverEvent.showText(hover));
            plugin.msg().sendRaw(sender, LangKey.LIST_ENTRY, "player", name);
          }
        })
        .register();
  }
}
