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

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;

/**
 * /itemname <имя> — установить имя предмету в руке (MiniMessage) /itemname reset — сбросить имя
 *
 * <p>Право: terracraft.core.itemname
 */
public class ItemNameCommand {

  public static final String PERM = "terracraft.core.itemname";

  private final TerraCorePlugin plugin;

  public ItemNameCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("itemname")
        .aliases("rename", "itemrename")
        .permission(PERM)
        .subcommand(new Cmd("reset").executesPlayer((player, args) -> reset(player)))
        .arguments(Arg.greedy("name"))
        .executesPlayer((player, args) -> {
          String raw = (String) args.get("name");
          if (raw == null || raw.isBlank()) {
            reset(player);
            return;
          }
          rename(player, raw);
        })
        .register();
  }

  // ============ Действия ============

  private void reset(@NotNull Player player) {
    ItemStack item = handItem(player);
    if (item == null) return;

    ItemMeta meta = item.getItemMeta();
    if (meta == null) {
      plugin.msg().send(player, LangKey.ITEM_INVALID_HAND);
      return;
    }

    meta.displayName(null);
    item.setItemMeta(meta);

    plugin.msg().send(player, LangKey.ITEMNAME_REMOVED);
    plugin.msg().sound(player, Sound.BLOCK_ANVIL_USE, 0.5f, 1.5f);
  }

  private void rename(@NotNull Player player, @NotNull String raw) {
    ItemStack item = handItem(player);
    if (item == null) return;

    ItemMeta meta = item.getItemMeta();
    if (meta == null) {
      plugin.msg().send(player, LangKey.ITEM_INVALID_HAND);
      return;
    }

    Component name = plugin.msg().mini().deserialize(raw);
    meta.displayName(name);
    item.setItemMeta(meta);

    plugin.msg().send(player, LangKey.ITEMNAME_SUCCESS);
    plugin.msg().sound(player, Sound.BLOCK_ANVIL_USE, 0.5f, 1.2f);
  }

  // ============ Утилиты ============

  /** Возвращает предмет в руке или null (и шлёт сообщение). */
  private @Nullable ItemStack handItem(@NotNull Player player) {
    ItemStack item = player.getInventory().getItemInMainHand();
    if (item.getType() == Material.AIR) {
      plugin.msg().send(player, LangKey.ITEM_INVALID_HAND);
      return null;
    }
    return item;
  }
}
