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

package ru.terracraft.core.util;

import module java.base;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Единая точка работы с современными планировщиками Paper: {@code GlobalRegionScheduler}, {@code
 * AsyncScheduler} и {@code EntityScheduler}.
 *
 * <p>Заменяет устаревшие в Paper 26.2 перегрузки {@code BukkitScheduler} с {@code BukkitRunnable} и
 * даёт задачи, привязанные к сущности игрока (автоматически отменяются при выходе/смерти).
 */
public final class Tasks {

  private Tasks() {}

  /** Выполнить в главном (global region) потоке. Если уже в нём — немедленно. */
  public static void sync(@NotNull Plugin plugin, @NotNull Runnable task) {
    if (!plugin.isEnabled()) return;
    if (Bukkit.isPrimaryThread()) {
      task.run();
      return;
    }
    plugin.getServer().getGlobalRegionScheduler().execute(plugin, task);
  }

  /** Folia? Определяется по наличию класса регионализованного сервера. */
  private static final boolean FOLIA = detectFolia();

  private static boolean detectFolia() {
    try {
      Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
      return true;
    } catch (ClassNotFoundException | LinkageError _) {
      // не Folia — проверим по имени сервера (страховка на смену внутренних классов)
    }
    try {
      return Bukkit.getName().toLowerCase(Locale.ROOT).contains("folia");
    } catch (Throwable _) {
      return false;
    }
  }

  public static boolean isFolia() {
    return FOLIA;
  }

  /**
   * Выполнить действие над игроком в его региональном потоке. На Paper — сразу в главном потоке; на
   * Folia — через {@code EntityScheduler} (безопасно для действий с чужим игроком из другого
   * региона).
   */
  public static void forPlayer(
      @NotNull Plugin plugin, @NotNull Player player, @NotNull Runnable action) {
    if (!plugin.isEnabled()) return;
    if (!FOLIA) {
      sync(plugin, action);
      return;
    }
    if (!player.isOnline()) return;
    player.getScheduler().run(plugin, _ -> action.run(), null);
  }

  /**
   * Выполнить действие над игроком в его потоке: если мы уже в нём (или это Paper) — сразу, иначе
   * через {@code EntityScheduler}. Удобно для quit-обработчиков, где сущность вот-вот исчезнет и
   * откладывать нельзя.
   */
  public static void forPlayerOrNow(
      @NotNull Plugin plugin, @NotNull Player player, @NotNull Runnable action) {
    if (!plugin.isEnabled()) return;
    if (!FOLIA) {
      sync(plugin, action);
      return;
    }
    if (Bukkit.isOwnedByCurrentRegion(player)) {
      action.run();
      return;
    }
    forPlayer(plugin, player, action);
  }

  /** Выполнить действие над игроком, затем — колбэк в главном/региональном потоке. */
  public static void forPlayer(
      @NotNull Plugin plugin,
      @NotNull Player player,
      @NotNull Runnable action,
      @Nullable Runnable after) {
    if (!plugin.isEnabled()) return;
    Runnable wrapped =
        () -> {
          try {
            action.run();
          } finally {
            if (after != null) after.run();
          }
        };
    if (!FOLIA) {
      sync(plugin, wrapped);
      return;
    }
    if (!player.isOnline()) return;
    player.getScheduler().run(plugin, _ -> wrapped.run(), null);
  }

  /** Выполнить асинхронно (вне главного потока). */
  public static @Nullable ScheduledTask async(@NotNull Plugin plugin, @NotNull Runnable task) {
    if (!plugin.isEnabled()) return null;
    return plugin.getServer().getAsyncScheduler().runNow(plugin, _ -> task.run());
  }

  /** Однократно через {@code delayTicks} тиков в главном потоке. */
  public static @Nullable ScheduledTask later(
      @NotNull Plugin plugin, long delayTicks, @NotNull Runnable task) {
    if (!plugin.isEnabled()) return null;
    return plugin
        .getServer()
        .getGlobalRegionScheduler()
        .runDelayed(plugin, _ -> task.run(), Math.max(1L, delayTicks));
  }

  /** Периодическая задача в главном потоке (тики). */
  public static @Nullable ScheduledTask timer(
      @NotNull Plugin plugin, long delayTicks, long periodTicks, @NotNull Runnable task) {
    if (!plugin.isEnabled()) return null;
    return plugin
        .getServer()
        .getGlobalRegionScheduler()
        .runAtFixedRate(
            plugin, _ -> task.run(), Math.max(1L, delayTicks), Math.max(1L, periodTicks));
  }

  /** Периодическая асинхронная задача (миллисекунды). */
  public static @Nullable ScheduledTask asyncTimer(
      @NotNull Plugin plugin, long delayMs, long periodMs, @NotNull Runnable task) {
    if (!plugin.isEnabled()) return null;
    return plugin
        .getServer()
        .getAsyncScheduler()
        .runAtFixedRate(
            plugin,
            _ -> task.run(),
            Math.max(1L, delayMs),
            Math.max(1L, periodMs),
            TimeUnit.MILLISECONDS);
  }

  /**
   * Задача, привязанная к игроку (EntityScheduler). Отменяется автоматически, когда игрок выходит;
   * {@code retired} вызывается при этом.
   */
  public static @Nullable ScheduledTask playerTimer(
      @NotNull Plugin plugin,
      @NotNull Player player,
      long delayTicks,
      long periodTicks,
      @NotNull Consumer<ScheduledTask> action,
      @NotNull Runnable retired) {
    if (!plugin.isEnabled()) return null;
    return player
        .getScheduler()
        .runAtFixedRate(
            plugin, action, retired, Math.max(1L, delayTicks), Math.max(1L, periodTicks));
  }

  public static void cancel(@Nullable ScheduledTask task) {
    if (task == null) return;
    try {
      task.cancel();
    } catch (RuntimeException _) {
      // Например, MockBukkit не реализует отмену задач Paper-планировщика
    }
  }
}
