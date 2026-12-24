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

package ru.terracraft.core.command.util;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Резолвит аргумент «мир» в список миров.
 *
 * <p>null → мир отправителя (или мир по умолчанию для консоли) "all" → все миры "название" →
 * конкретный мир невалидное → null (сигнал «ошибка»)
 */
public final class WorldResolver {

  private WorldResolver() {}

  public static @Nullable List<World> resolve(
      @NotNull CommandSender sender, @Nullable String worldArg) {

    if (worldArg == null) {
      if (sender instanceof Player p) return List.of(p.getWorld());
      List<World> all = Bukkit.getWorlds();
      return all.isEmpty() ? null : List.of(all.getFirst());
    }

    if (worldArg.equalsIgnoreCase("all")) {
      List<World> all = Bukkit.getWorlds();
      return all.isEmpty() ? null : all;
    }

    World w = Bukkit.getWorld(worldArg);
    return w == null ? null : List.of(w);
  }
}
