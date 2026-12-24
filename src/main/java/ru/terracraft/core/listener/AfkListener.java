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

package ru.terracraft.core.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.*;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.util.Tasks;

/**
 * Обновляет {@code lastActivity} при любом действии игрока.
 *
 * <p>Все вызовы {@link TerraCorePlugin#afk()}.touch() — в главном потоке, чтобы {@link
 * ru.terracraft.api.event.TerraAfkChangeEvent} можно было вызывать безопасно.
 */
public class AfkListener implements Listener {

  private final TerraCorePlugin plugin;

  public AfkListener(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onJoin(@NotNull PlayerJoinEvent e) {
    plugin.afk().touch(e.getPlayer());
  }

  /** Не чаще одного обновления активности в секунду на игрока. */
  private static final long MOVE_THROTTLE_MS = 1000L;

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onMove(@NotNull PlayerMoveEvent e) {
    // Только реальное движение (не поворот камеры)
    if (!e.hasChangedPosition()) return;
    // Смена мира — distance() кинет IllegalArgumentException
    if (e.getFrom().getWorld() != e.getTo().getWorld()) return;
    if (e.getFrom().distanceSquared(e.getTo()) <= 0.01) return;

    long now = System.currentTimeMillis();
    if (now - plugin.afk().lastActivity(e.getPlayer().getUniqueId()) < MOVE_THROTTLE_MS) {
      return;
    }
    plugin.afk().touch(e.getPlayer());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onChat(@NotNull AsyncChatEvent e) {
    // AsyncChatEvent — async. Переносим touch() в поток игрока
    // (Folia — его регион, Paper — главный поток), чтобы callEvent(TerraAfkChangeEvent) был
    // безопасен.
    var player = e.getPlayer();
    Tasks.forPlayer(
        plugin,
        player,
        () -> {
          if (player.isOnline()) plugin.afk().touch(player);
        });
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onCommand(@NotNull PlayerCommandPreprocessEvent e) {
    plugin.afk().touch(e.getPlayer());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onInteract(@NotNull PlayerInteractEvent e) {
    plugin.afk().touch(e.getPlayer());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onQuit(@NotNull PlayerQuitEvent e) {
    plugin.afk().clear(e.getPlayer().getUniqueId());
  }
}
