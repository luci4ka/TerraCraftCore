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
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.config.AdminToolsConfig;
import ru.terracraft.core.config.CommandKey;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

public class HatCommand {

  public static final String PERM = "terracraft.core.hat";
  public static final String PERM_OTHERS = "terracraft.core.hat.others";

  private final TerraCorePlugin plugin;

  public HatCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("hat")
        .permission(PERM)
        .executesPlayer((player, args) -> {
          if (!plugin.cooldowns().check(player, CommandKey.HAT)) return;
          apply(player, player);
        })
        .register();

    new Cmd("hat")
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
                if (sender instanceof Player p && !plugin.cooldowns().check(p, CommandKey.HAT)) {
                  return;
                }
                apply(sender, target);
              });
        })
        .register();
  }

  private void apply(@NotNull CommandSender sender, @NotNull Player target) {
    ItemStack hand = target.getInventory().getItemInMainHand();
    if (hand.getType() == Material.AIR) {
      handleEmptyHand(sender, target);
    } else {
      handleWear(sender, target, hand);
    }
  }

  private void handleEmptyHand(@NotNull CommandSender sender, @NotNull Player target) {
    ItemStack helmet = target.getInventory().getHelmet();
    if (helmet == null || helmet.getType() == Material.AIR) {
      plugin.msg().send(sender, LangKey.HAT_NO_ITEM);
      return;
    }

    AdminToolsConfig.Hat cfg = plugin.config().get().hat();
    if (!cfg.allowEmptyHand()) {
      plugin.msg().send(sender, LangKey.HAT_CANNOT_REMOVE);
      return;
    }

    target.getInventory().setHelmet(null);
    giveOrDrop(target, helmet);

    plugin.msg().actionBar(target, LangKey.HAT_REMOVED);
    if (!target.equals(sender)) {
      plugin.msg().send(sender, LangKey.HAT_REMOVED);
    }

    plugin.msg().sound(target, Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.6f, 1.2f);
    plugin.msg().logAction(sender, "/hat", "target", target.getName(), "action", "remove");
  }

  private void handleWear(
      @NotNull CommandSender sender, @NotNull Player target, @NotNull ItemStack hand) {

    if (!hand.getType().isBlock()) {
      plugin.msg().send(sender, LangKey.HAT_NOT_BLOCK);
      return;
    }

    ItemStack newHelmet = hand.clone();
    newHelmet.setAmount(1);

    ItemStack oldHelmet = target.getInventory().getHelmet();

    int newAmount = hand.getAmount() - 1;
    target.getInventory().setItemInMainHand(newAmount <= 0 ? null : hand.asQuantity(newAmount));

    target.getInventory().setHelmet(newHelmet);

    if (oldHelmet != null && oldHelmet.getType() != Material.AIR) {
      AdminToolsConfig.Hat cfg = plugin.config().get().hat();
      if (cfg.returnOldHelmet()) {
        giveOrDrop(target, oldHelmet);
        plugin.msg().actionBar(target, LangKey.HAT_RETURNED);
        if (!target.equals(sender)) {
          plugin.msg().send(sender, LangKey.HAT_RETURNED);
        }
      }
      // returnOldHelmet = false → старый шлем просто исчезает (как в ванильном /item replace)
    }

    plugin.msg().actionBar(target, LangKey.HAT_SUCCESS);
    if (!target.equals(sender)) {
      plugin.msg().send(sender, LangKey.HAT_SUCCESS);
    }

    plugin.msg().sound(target, Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 0.6f, 1.2f);

    plugin.msg().logAction(sender, "/hat", "target", target.getName(), "action", "wear");
  }

  private void giveOrDrop(@NotNull Player player, @NotNull ItemStack item) {
    var leftover = player.getInventory().addItem(item);
    if (!leftover.isEmpty()) {
      leftover
          .values()
          .forEach(rest -> player.getWorld().dropItemNaturally(player.getLocation(), rest));
    }
  }
}
