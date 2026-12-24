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

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

/**
 * Серверные метрики для {@code /gc} и PAPI-плейсхолдеров {@code gc_*}.
 *
 * <p>TPS и память читаются мгновенно, а обход миров (чанки/сущности) — дорогой: он выполняется не
 * чаще раза в {@value #WORLD_CACHE_TTL_MS} мс и только в главном потоке (Bukkit API не
 * потокобезопасен). Вне главного потока возвращаются последние известные значения.
 */
public final class ServerMetrics {

  /** TTL кэша чанков/сущностей, мс. */
  private static final long WORLD_CACHE_TTL_MS = 5_000L;

  private static volatile long worldCachedAt;
  private static volatile int cachedChunks;
  private static volatile int cachedEntities;

  private ServerMetrics() {}

  /** Снимок метрик сервера. */
  public record Snapshot(
      double tps1, double tps5, double tps15, long usedMb, long maxMb, int chunks, int entities) {
    public int memoryPercent() {
      if (maxMb <= 0) return 0;
      return (int) Math.round(usedMb * 100.0 / maxMb);
    }
  }

  public static @NotNull Snapshot snapshot() {
    refreshWorldCounts();

    double[] tps = readTps();
    Runtime rt = Runtime.getRuntime();
    long used = (rt.totalMemory() - rt.freeMemory()) / 1024 / 1024;
    long max = rt.maxMemory() / 1024 / 1024;

    return new Snapshot(tps[0], tps[1], tps[2], used, max, cachedChunks, cachedEntities);
  }

  /** TPS сервера; при недоступности API (например, MockBukkit) — нейтральные 20.0. */
  private static double[] readTps() {
    try {
      double[] tps = Bukkit.getServer().getTPS();
      if (tps != null && tps.length >= 3) return tps;
    } catch (RuntimeException _) {
      // API недоступен (тестовое окружение) — возвращаем «идеальные» TPS
    }
    return new double[] {20.0, 20.0, 20.0};
  }

  private static void refreshWorldCounts() {
    long now = System.currentTimeMillis();
    if (now - worldCachedAt < WORLD_CACHE_TTL_MS) return;
    if (Tasks.isFolia()) return; // обход миров — только на Paper (main thread)
    if (!Bukkit.isPrimaryThread()) return;

    int chunks = 0;
    int entities = 0;
    for (World w : Bukkit.getWorlds()) {
      chunks += w.getLoadedChunks().length;
      entities += w.getEntities().size();
    }
    cachedChunks = chunks;
    cachedEntities = entities;
    worldCachedAt = now;
  }
}
