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

package ru.terracraft.core.manager;

import module java.base;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.util.Tasks;

/**
 * Подтверждения действий: /repair all, /heal (с шансом) и т.п.
 *
 * <p>Игрок должен кликнуть [Да] в течение {@link #TIMEOUT_MS}. Периодическая очистка просроченных
 * записей запускается из {@link #start()}.
 */
public class ConfirmManager {

  private static final long TIMEOUT_MS = 30_000;

  /** Как часто чистить просроченные записи (мс). */
  private static final long CLEANUP_PERIOD_MS = 60_000L; // раз в минуту

  private final TerraCorePlugin plugin;

  /** UUID → (ключ действия → момент истечения). */
  private final Map<UUID, Map<String, Long>> pending = new ConcurrentHashMap<>();

  /** Задача периодической очистки — чтобы можно было остановить. */
  private ScheduledTask cleanupTask;

  public ConfirmManager(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  /**
   * Запустить периодическую очистку. Вызывать в onEnable. Повторный вызов безопасен — если задача
   * уже активна, ничего не делает.
   */
  public void start() {
    if (cleanupTask != null) return;
    cleanupTask =
        Tasks.asyncTimer(plugin, CLEANUP_PERIOD_MS, CLEANUP_PERIOD_MS, this::cleanupExpired);
  }

  /** Остановить периодическую очистку. Вызывать в onDisable. */
  public void stop() {
    Tasks.cancel(cleanupTask);
    cleanupTask = null;
  }

  /** Запомнить ожидающее подтверждение. */
  public void expect(@NotNull Player player, @NotNull String action) {
    pending
        .computeIfAbsent(player.getUniqueId(), _ -> new ConcurrentHashMap<>())
        .put(action, System.currentTimeMillis() + TIMEOUT_MS);
  }

  /** Проверить, что подтверждение есть и не истекло. */
  public boolean consume(@NotNull Player player, @NotNull String action) {
    Map<String, Long> map = pending.get(player.getUniqueId());
    if (map == null) return false;

    Long until = map.remove(action);
    if (until == null) return false;

    if (map.isEmpty()) pending.remove(player.getUniqueId(), map);

    return until >= System.currentTimeMillis();
  }

  /** Отменить подтверждение. */
  public void cancel(@NotNull Player player, @NotNull String action) {
    Map<String, Long> map = pending.get(player.getUniqueId());
    if (map == null) return;
    map.remove(action);
    if (map.isEmpty()) pending.remove(player.getUniqueId(), map);
  }

  public void clear(@NotNull UUID uuid) {
    pending.remove(uuid);
  }

  // ============ Внутреннее ============

  private void cleanupExpired() {
    long now = System.currentTimeMillis();
    pending
        .entrySet()
        .removeIf(entry -> {
          entry.getValue().entrySet().removeIf(e -> e.getValue() < now);
          return entry.getValue().isEmpty();
        });
  }
}
