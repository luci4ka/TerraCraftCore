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

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;

/**
 * /more — пополнить стак в руке до максимума.
 *
 * <p>Право: terracraft.core.more
 */
public class MoreCommand {

  public static final String PERM = "terracraft.core.more";

  private final TerraCorePlugin plugin;

  public MoreCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("more")
        .aliases("stack")
        .permission(PERM)
        .executesPlayer((player, args) -> {
          ItemStack item = player.getInventory().getItemInMainHand();

          if (item.getType() == Material.AIR) {
            plugin.msg().send(player, LangKey.MORE_NO_ITEM);
            return;
          }

          int max = item.getMaxStackSize();
          if (item.getAmount() >= max) {
            plugin.msg().send(player, LangKey.MORE_ALREADY_FULL);
            return;
          }

          item.setAmount(max);

          // Чат — информация важна дольше 2 секунд
          plugin.msg().send(player, LangKey.MORE_SUCCESS, "value", max);
          plugin.msg().sound(player, Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.2f);
          plugin.msg().logAction(player, "/more", "value", max);
        })
        .register();
  }
}
