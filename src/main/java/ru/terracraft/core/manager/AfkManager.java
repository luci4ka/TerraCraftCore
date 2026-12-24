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

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.api.event.TerraAfkChangeEvent;
import ru.terracraft.core.TerraCorePlugin;

/**
 * AFK-статус игроков.
 *
 * <p>Не хранится в БД — AFK сбрасывается при выходе (это сессионное состояние).
 *
 * <p>Детект:
 *
 * <ul>
 *   <li>Автоматически — по таймауту без движения/чата (см. {@code config.afk})
 *   <li>Вручную — {@code /afk} или {@link #set(Player, boolean)}
 * </ul>
 */
public class AfkManager {

  private final TerraCorePlugin plugin;

  /** UUID → AFK? */
  private final Set<UUID> afk = ConcurrentHashMap.newKeySet();

  /** UUID → последняя активность (ms). */
  private final Map<UUID, Long> lastActivity = new ConcurrentHashMap<>();

  /** UUID → момент, когда игрок стал AFK (ms) — для afk.kickAfterSeconds. */
  private final Map<UUID, Long> afkSince = new ConcurrentHashMap<>();

  public AfkManager(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  // ============ API ============

  public boolean isAfk(@NotNull UUID uuid) {
    return afk.contains(uuid);
  }

  public @NotNull Set<UUID> all() {
    return Collections.unmodifiableSet(afk);
  }

  /** Установить AFK-статус. Генерирует {@link TerraAfkChangeEvent}, если состояние изменилось. */
  public void set(@NotNull Player player, boolean value) {
    UUID id = player.getUniqueId();

    if (value) {
      if (!afk.add(id)) return;
      afkSince.put(id, System.currentTimeMillis());
    } else {
      if (!afk.remove(id)) return;
      afkSince.remove(id);
      // Возврат из AFK — сбрасываем таймер активности
      lastActivity.put(id, System.currentTimeMillis());
    }

    Bukkit.getPluginManager().callEvent(new TerraAfkChangeEvent(player, value));
  }

  public void toggle(@NotNull Player player) {
    set(player, !isAfk(player.getUniqueId()));
  }

  /** Отметить активность (сбрасывает AFK + таймер). */
  public void touch(@NotNull Player player) {
    UUID id = player.getUniqueId();
    lastActivity.put(id, System.currentTimeMillis());
    if (afk.remove(id)) {
      afkSince.remove(id);
      Bukkit.getPluginManager().callEvent(new TerraAfkChangeEvent(player, false));
    }
  }

  public long lastActivity(@NotNull UUID uuid) {
    return lastActivity.getOrDefault(uuid, 0L);
  }

  /** Момент перехода в AFK (ms) или 0, если игрок не AFK. */
  public long afkSince(@NotNull UUID uuid) {
    return afkSince.getOrDefault(uuid, 0L);
  }

  // ============ Очистка ============

  /** Полная очистка (при выходе). */
  public void clear(@NotNull UUID uuid) {
    afk.remove(uuid);
    lastActivity.remove(uuid);
    afkSince.remove(uuid);
  }
}
