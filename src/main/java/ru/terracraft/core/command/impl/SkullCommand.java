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

import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.lang.LangKey;

public class SkullCommand {

  public static final String PERM = "terracraft.core.skull";
  public static final String PERM_OTHERS = "terracraft.core.skull.others";

  private final TerraCorePlugin plugin;

  public SkullCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("skull")
        .aliases("head")
        .permission(PERM)
        .optional(Args.playerArg("target"))
        .executesPlayer((player, args) -> {
          String rawName = (String) args.get("target");

          if (rawName == null || rawName.isBlank()) {
            giveSkull(player, player);
            return;
          }

          if (!player.hasPermission(PERM_OTHERS)) {
            plugin.msg().send(player, LangKey.NO_PERMISSION);
            return;
          }

          Player online = Bukkit.getPlayerExact(rawName);
          if (online != null) {
            giveSkull(player, online);
            return;
          }

          OfflinePlayer offline = Bukkit.getOfflinePlayer(rawName);
          if (!offline.hasPlayedBefore() && !offline.isOnline()) {
            plugin.msg().send(player, LangKey.PLAYER_NOT_FOUND, "player", rawName);
            return;
          }
          giveSkullOffline(player, offline, rawName);
        })
        .register();
  }

  private void giveSkull(@NotNull Player receiver, @NotNull Player target) {
    ItemStack skull = createSkull(target.getName(), target);
    if (skull == null) return;

    var leftover = receiver.getInventory().addItem(skull);
    leftover
        .values()
        .forEach(rest -> receiver.getWorld().dropItemNaturally(receiver.getLocation(), rest));

    plugin.msg().actionBar(receiver, LangKey.SKULL_SUCCESS, "player", target.getName());
    plugin.msg().sound(receiver, Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.2f);
    plugin.msg().logAction(receiver, "/skull", "player", target.getName());
  }

  private void giveSkullOffline(
      @NotNull Player receiver, @NotNull OfflinePlayer offline, @NotNull String fallbackName) {
    String name = offline.getName() != null ? offline.getName() : fallbackName;

    ItemStack skull = createSkull(name, offline);
    if (skull == null) return;

    var leftover = receiver.getInventory().addItem(skull);
    leftover
        .values()
        .forEach(rest -> receiver.getWorld().dropItemNaturally(receiver.getLocation(), rest));

    plugin.msg().send(receiver, LangKey.SKULL_SUCCESS, "player", name);
    plugin.msg().sound(receiver, Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.2f);
    plugin.msg().logAction(receiver, "/skull", "player", name, "offline", true);
  }

  /**
   * Создаёт голову через современные Data Components (Paper 1.20.5+ / 26.2): {@code CUSTOM_NAME} +
   * {@code PROFILE}. Без {@code SkullMeta#setOwningPlayer}, который мог блокировать поток на
   * резолве профиля.
   */
  private @Nullable ItemStack createSkull(
      @NotNull String displayName, @NotNull OfflinePlayer owner) {
    ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
    skull.setData(DataComponentTypes.CUSTOM_NAME, Component.text(displayName));
    skull.setData(DataComponentTypes.PROFILE, resolveProfile(owner, displayName));
    return skull;
  }

  private @NotNull ResolvableProfile resolveProfile(
      @NotNull OfflinePlayer owner, @NotNull String fallbackName) {
    if (owner instanceof Player online) {
      PlayerProfile profile = online.getPlayerProfile();
      if (profile != null && !profile.getProperties().isEmpty()) {
        return ResolvableProfile.resolvableProfile(profile);
      }
    }
    // Офлайн/без текстур: «динамический» профиль (uuid + имя) — клиент
    // дорисует скин сам, без сетевых запросов на сервере.
    String name = owner.getName() != null ? owner.getName() : fallbackName;
    return ResolvableProfile.resolvableProfile().uuid(owner.getUniqueId()).name(name).build();
  }
}
