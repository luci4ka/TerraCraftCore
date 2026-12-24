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

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.lang.LangKey;

public class EnchantCommand {

  public static final String PERM = "terracraft.core.enchant";
  public static final String PERM_UNSAFE = "terracraft.core.enchant.unsafe";

  private final TerraCorePlugin plugin;

  public EnchantCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  /** Абсолютный предел уровня (ванильный максимум аргумента). */
  private static final int LEVEL_HARD_LIMIT = 255;

  public void register() {
    // Список ключей энчантов — для Tab-комплита
    List<String> names = new ArrayList<>();
    for (Enchantment e : enchantmentRegistry()) {
      names.add(e.getKey().getKey().toLowerCase(Locale.ROOT));
    }

    new Cmd("enchant")
        .aliases("ench")
        .permission(PERM)
        .arguments(Args.registryArg("enchant", names))
        .optional(Arg.integer("level", 1, LEVEL_HARD_LIMIT))
        .executesPlayer((player, args) -> {
          ItemStack hand = player.getInventory().getItemInMainHand();
          if (hand.getType().isAir()) {
            plugin.msg().send(player, LangKey.ENCHANT_EMPTY_HAND);
            return;
          }

          String raw = (String) args.get("enchant");
          Enchantment ench = findEnchant(raw);
          if (ench == null) {
            plugin.msg().send(player, LangKey.ENCHANT_INVALID, "value", raw);
            return;
          }

          int level = (int) args.getOrDefault("level", 1);
          // Лимит читаем на каждый вызов — /tc reload применяется сразу
          int maxLevel =
              Math.clamp(plugin.config().get().enchant().maxLevel(), 1, LEVEL_HARD_LIMIT);
          if (level > maxLevel) {
            plugin
                .msg()
                .send(player, LangKey.INVALID_ARGUMENT, "value", level + " (max " + maxLevel + ")");
            return;
          }
          boolean bypass = player.hasPermission(PERM_UNSAFE);

          if (!bypass && hand.getType() != Material.ENCHANTED_BOOK && !ench.canEnchantItem(hand)) {
            Component itemName = Component.translatable(hand.getType().translationKey());
            plugin
                .msg()
                .send(
                    player,
                    LangKey.ENCHANT_INVALID,
                    "value",
                    localizedEnchant(ench),
                    "item",
                    itemName);
            return;
          }

          boolean success = applyEnchant(hand, ench, level, bypass);
          if (!success) {
            plugin.msg().send(player, LangKey.ENCHANT_INVALID, "value", raw);
            return;
          }

          plugin
              .msg()
              .send(
                  player,
                  LangKey.ENCHANT_SUCCESS,
                  "value",
                  localizedEnchant(ench),
                  "amount",
                  level);
          plugin.msg().sound(player, Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.7f, 1.2f);

          plugin
              .msg()
              .logAction(
                  player,
                  "/enchant",
                  "ench",
                  ench.getKey().getKey(),
                  "level",
                  level,
                  "bypass",
                  bypass);
          plugin.stats().increment(player, "enchant");
        })
        .register();
  }

  private @NotNull Component localizedEnchant(@NotNull Enchantment ench) {
    return Component.translatable(
        "enchantment." + ench.getKey().getNamespace() + "." + ench.getKey().getKey());
  }

  private boolean applyEnchant(
      @NotNull ItemStack hand, @NotNull Enchantment ench, int level, boolean bypass) {
    if (hand.getType() == Material.ENCHANTED_BOOK) {
      if (hand.getItemMeta() instanceof EnchantmentStorageMeta meta) {
        boolean changed = meta.addStoredEnchant(ench, level, true);
        if (changed) hand.setItemMeta(meta);
        return changed;
      }
      return false;
    }

    hand.addUnsafeEnchantment(ench, level);
    return true;
  }

  private @NotNull Registry<Enchantment> enchantmentRegistry() {
    return RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
  }

  private @Nullable Enchantment findEnchant(@NotNull String input) {
    String key = input.toLowerCase(Locale.ROOT).replace('-', '_');
    NamespacedKey nk;
    try {
      nk = key.contains(":") ? NamespacedKey.fromString(key) : NamespacedKey.minecraft(key);
    } catch (IllegalArgumentException e) {
      nk = null;
    }
    if (nk != null) {
      Enchantment e = enchantmentRegistry().get(nk);
      if (e != null) return e;
    }
    for (Enchantment e : enchantmentRegistry()) {
      String name = e.getKey().getKey().toLowerCase(Locale.ROOT);
      if (name.equals(key)) return e;
    }
    return null;
  }
}
