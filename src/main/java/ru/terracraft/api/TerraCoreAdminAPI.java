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

import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.api.dto.PlayerSnapshot;

/**
 * Админский API TerraCore — доступ к чувствительным данным (IP, координаты, first/last join).
 *
 * <p>Каждый метод требует права {@value #PERM} у {@code viewer}. Если права нет — возвращает {@code
 * null} / {@code 0}.
 *
 * <p>Получить:
 *
 * <pre>{@code
 * TerraCoreAdminAPI admin = Bukkit.getServicesManager().load(TerraCoreAdminAPI.class);
 * String ip = admin.ip(sender, targetUuid);
 * }</pre>
 */
public interface TerraCoreAdminAPI {

  String PERM = "terracraft.core.api.sensitive";

  // ============ IP ============

  /** IP-адрес игрока или null (нет прав / офлайн). */
  @Nullable
  String ip(@NotNull CommandSender viewer, @NotNull UUID target);

  // ============ Координаты ============

  record Position(double x, double y, double z, @NotNull String world) {}

  /** Координаты игрока или null (нет прав / офлайн). */
  @Nullable
  Position position(@NotNull CommandSender viewer, @NotNull UUID target);

  // ============ Время ============

  /** Первый вход (epoch ms) или 0. */
  long firstJoin(@NotNull CommandSender viewer, @NotNull UUID target);

  /** Последний раз видели: для онлайн — сейчас, для офлайн — время выхода. 0 — если нет прав. */
  long lastSeen(@NotNull CommandSender viewer, @NotNull UUID target);

  // ============ Кэш игрока (from DB) ============

  /**
   * Данные офлайн-кэша (память → БД). null — если нет прав / записи нет. Может блокировать поток
   * при промахе кэша — для игрового потока используйте {@link #cacheAsync(CommandSender, UUID)}.
   */
  @Nullable
  PlayerSnapshot cache(@NotNull CommandSender viewer, @NotNull UUID target);

  /**
   * Асинхронная версия {@link #cache(CommandSender, UUID)} — читает БД на пуле EasySQL. Для
   * отсутствия прав возвращает {@code null}.
   */
  @NotNull
  CompletableFuture<PlayerSnapshot> cacheAsync(@NotNull CommandSender viewer, @NotNull UUID target);
}
