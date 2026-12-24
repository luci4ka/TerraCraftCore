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
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.core.CmdArgs;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

public class GiveCommand {

  public static final String PERM = "terracraft.core.give";

  private final TerraCorePlugin plugin;

  public GiveCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  /** Абсолютный предел аргумента количества. */
  private static final int AMOUNT_HARD_LIMIT = 65_536;

  public void register() {
    new Cmd("give")
        .permission(PERM)
        .arguments(Args.playerArg("target"))
        .arguments(Arg.itemStack("item"))
        .optional(Arg.integer("amount", 1, AMOUNT_HARD_LIMIT))
        .executes((CommandSender sender, CmdArgs args) -> {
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
                ItemStack item = (ItemStack) args.get("item");
                int amount = (int) args.getOrDefault("amount", 1);
                // Лимит читаем на каждый вызов — /tc reload применяется сразу
                int maxAmount = Math.max(1, plugin.config().get().give().maxAmount());
                if (amount > maxAmount) {
                  plugin
                      .msg()
                      .send(
                          sender,
                          LangKey.INVALID_ARGUMENT,
                          "value",
                          amount + " (max " + maxAmount + ")");
                  return;
                }

                giveItems(target, item.getType(), amount);

                Component itemName = Component.translatable(item.getType().translationKey());

                plugin
                    .msg()
                    .send(
                        sender,
                        LangKey.GIVE_SUCCESS,
                        "player",
                        target.getName(),
                        "value",
                        itemName,
                        "amount",
                        amount);

                plugin
                    .msg()
                    .logAction(
                        sender,
                        "/give",
                        "player",
                        target.getName(),
                        "item",
                        item.getType().getKey().getKey(),
                        "amount",
                        amount);

                if (!target.equals(sender)) {
                  plugin
                      .msg()
                      .send(target, LangKey.GIVE_RECEIVED, "value", itemName, "amount", amount);
                  plugin.msg().sound(target, Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.2f);
                }
              });
        })
        .register();
  }

  private void giveItems(@NotNull Player player, @NotNull Material material, int amount) {
    int max = material.getMaxStackSize();
    while (amount > 0) {
      int stack = Math.min(amount, max);
      ItemStack item = new ItemStack(material, stack);
      var leftover = player.getInventory().addItem(item);
      leftover
          .values()
          .forEach(rest -> player.getWorld().dropItemNaturally(player.getLocation(), rest));
      amount -= stack;
    }
  }
}
