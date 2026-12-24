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

package ru.terracraft.api;

import module java.base;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.api.dto.PlayerSnapshot;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.storage.PlayerCacheService;

public final class TerraCoreAdminAPIImpl implements TerraCoreAdminAPI {

  private final TerraCorePlugin plugin;

  public TerraCoreAdminAPIImpl(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  private boolean hasAccess(@NotNull CommandSender viewer) {
    return viewer.hasPermission(PERM);
  }

  // ============ IP ============

  @Override
  public @Nullable String ip(@NotNull CommandSender viewer, @NotNull UUID target) {
    if (!hasAccess(viewer)) return null;
    Player p = Bukkit.getPlayer(target);
    if (p == null) return null;
    InetSocketAddress addr = p.getAddress();
    if (addr == null || addr.getAddress() == null) return null;
    return addr.getAddress().getHostAddress();
  }

  // ============ Координаты ============

  @Override
  public @Nullable Position position(@NotNull CommandSender viewer, @NotNull UUID target) {
    if (!hasAccess(viewer)) return null;
    Player p = Bukkit.getPlayer(target);
    if (p == null) return null;
    Location l = p.getLocation();
    return new Position(
        l.getX(), l.getY(), l.getZ(), l.getWorld() != null ? l.getWorld().getName() : "?");
  }

  // ============ Время ============

  @Override
  public long firstJoin(@NotNull CommandSender viewer, @NotNull UUID target) {
    if (!hasAccess(viewer)) return 0;
    OfflinePlayer op = Bukkit.getOfflinePlayer(target);
    return op.getFirstPlayed();
  }

  @Override
  public long lastSeen(@NotNull CommandSender viewer, @NotNull UUID target) {
    if (!hasAccess(viewer)) return 0;
    Player p = Bukkit.getPlayer(target);
    if (p != null) return System.currentTimeMillis(); // онлайн — сейчас
    OfflinePlayer op = Bukkit.getOfflinePlayer(target);
    return op.getLastSeen();
  }

  // ============ Кэш ============

  @Override
  public @Nullable PlayerSnapshot cache(@NotNull CommandSender viewer, @NotNull UUID target) {
    if (!hasAccess(viewer)) return null;
    return toSnapshot(plugin.playerCache().get(target));
  }

  @Override
  public @NotNull CompletableFuture<PlayerSnapshot> cacheAsync(
      @NotNull CommandSender viewer, @NotNull UUID target) {
    if (!hasAccess(viewer)) return CompletableFuture.completedFuture(null);
    return plugin.playerCache().getAsync(target).thenApply(TerraCoreAdminAPIImpl::toSnapshot);
  }

  private static @Nullable PlayerSnapshot toSnapshot(@Nullable PlayerCacheService.PlayerData d) {
    if (d == null) return null;
    return new PlayerSnapshot(
        d.uuid(),
        d.name(),
        d.firstJoin(),
        d.lastSeen(),
        d.lastIp(),
        d.lastWorld(),
        d.lastX(),
        d.lastY(),
        d.lastZ(),
        d.lastGamemode());
  }
}
