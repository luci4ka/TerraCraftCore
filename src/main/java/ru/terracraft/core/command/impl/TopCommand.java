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

import org.bukkit.Location;
import org.bukkit.Sound;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;

/**
 * /top — телепорт на самый верхний блок над игроком.
 *
 * <p>Право: terracraft.core.top
 */
public class TopCommand {

  public static final String PERM = "terracraft.core.top";

  private final TerraCorePlugin plugin;

  public TopCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("top")
        .permission(PERM)
        .executesPlayer((player, args) -> {
          Location loc = player.getLocation();
          Location top = player.getWorld().getHighestBlockAt(loc).getLocation().add(0.5, 1, 0.5);

          top.setYaw(loc.getYaw());
          top.setPitch(loc.getPitch());

          if (top.getBlockY() <= loc.getBlockY()) {
            plugin.msg().send(player, LangKey.TOP_NO_BLOCK);
            return;
          }

          player.teleport(top);

          // Чат — «телепорт на Y=120» полезно видеть дольше 2 секунд
          plugin.msg().send(player, LangKey.TOP_SUCCESS, "y", top.getBlockY());
          plugin.msg().sound(player, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.5f);
        })
        .register();
  }
}
