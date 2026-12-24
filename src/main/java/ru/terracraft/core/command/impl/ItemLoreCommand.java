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

import module java.base;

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
 * /itemlore add|set|remove|clear|list
 *
 * <p>Право: terracraft.core.itemlore
 */
public class ItemLoreCommand {

  public static final String PERM = "terracraft.core.itemlore";

  private final TerraCorePlugin plugin;

  public ItemLoreCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("itemlore")
        .permission(PERM)
        .subcommand(
            new Cmd("add")
                .arguments(Arg.greedy("line"))
                .executesPlayer((player, args) -> {
                  ItemStack item = handItem(player);
                  if (item == null) return;

                  ItemMeta meta = item.getItemMeta();
                  if (meta == null) return;

                  List<Component> lore = loreOf(meta);
                  Component line = plugin.msg().mini().deserialize((String) args.get("line"));
                  lore.add(line);
                  meta.lore(lore);
                  item.setItemMeta(meta);

                  plugin.msg().send(player, LangKey.ITEMLORE_ADDED);
                  plugin.msg().sound(player, Sound.BLOCK_ANVIL_USE, 0.5f, 1.2f);
                }))
        .subcommand(
            new Cmd("set")
                .arguments(Arg.integer("line", 1, 100))
                .arguments(Arg.greedy("text"))
                .executesPlayer((player, args) -> {
                  ItemStack item = handItem(player);
                  if (item == null) return;

                  int index = (int) args.get("line") - 1;
                  String raw = (String) args.get("text");

                  ItemMeta meta = item.getItemMeta();
                  if (meta == null) return;

                  List<Component> lore = loreOf(meta);
                  if (index < 0 || index >= lore.size()) {
                    plugin
                        .msg()
                        .send(player, LangKey.INVALID_ARGUMENT, "value", String.valueOf(index + 1));
                    return;
                  }

                  lore.set(index, plugin.msg().mini().deserialize(raw));
                  meta.lore(lore);
                  item.setItemMeta(meta);

                  plugin.msg().send(player, LangKey.ITEMLORE_ADDED);
                  plugin.msg().sound(player, Sound.BLOCK_ANVIL_USE, 0.5f, 1.2f);
                }))
        .subcommand(
            new Cmd("remove")
                .arguments(Arg.integer("line", 1, 100))
                .executesPlayer((player, args) -> {
                  ItemStack item = handItem(player);
                  if (item == null) return;

                  int index = (int) args.get("line") - 1;

                  ItemMeta meta = item.getItemMeta();
                  if (meta == null) return;

                  List<Component> lore = loreOf(meta);
                  if (index < 0 || index >= lore.size()) {
                    plugin
                        .msg()
                        .send(player, LangKey.INVALID_ARGUMENT, "value", String.valueOf(index + 1));
                    return;
                  }

                  lore.remove(index);
                  meta.lore(lore.isEmpty() ? null : lore);
                  item.setItemMeta(meta);

                  plugin.msg().send(player, LangKey.ITEMLORE_CLEARED);
                  plugin.msg().sound(player, Sound.BLOCK_ANVIL_USE, 0.5f, 1.0f);
                }))
        .subcommand(
            new Cmd("clear")
                .executesPlayer((player, args) -> {
                  ItemStack item = handItem(player);
                  if (item == null) return;

                  ItemMeta meta = item.getItemMeta();
                  if (meta == null) return;

                  meta.lore(null);
                  item.setItemMeta(meta);

                  plugin.msg().send(player, LangKey.ITEMLORE_CLEARED);
                  plugin.msg().sound(player, Sound.BLOCK_ANVIL_USE, 0.5f, 1.0f);
                }))
        .subcommand(
            new Cmd("list")
                .executesPlayer((player, args) -> {
                  ItemStack item = handItem(player);
                  if (item == null) return;

                  ItemMeta meta = item.getItemMeta();
                  if (meta == null) return;

                  List<Component> lore = meta.lore();
                  if (lore == null || lore.isEmpty()) {
                    plugin.msg().send(player, LangKey.ITEMLORE_CLEARED);
                    return;
                  }

                  for (int i = 0; i < lore.size(); i++) {
                    // Готовый Component (а не сериализованная MiniMessage-строка),
                    // иначе sendRaw покажет игроку сырые теги
                    Component line = Component.text((i + 1) + ". ").append(lore.get(i));
                    plugin.msg().sendRaw(player, LangKey.ITEMLORE_LINE, "value", line);
                  }
                }))
        .register();
  }

  // ============ Утилиты ============

  /**
   * Возвращает мутабельную копию lore.
   *
   * <p>{@link ItemMeta#lore()} может вернуть иммутабельный список — {@code new ArrayList<>(...)}
   * решает проблему.
   */
  private @NotNull List<Component> loreOf(@NotNull ItemMeta meta) {
    List<Component> lore = meta.lore();
    return lore == null ? new ArrayList<>() : new ArrayList<>(lore);
  }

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
