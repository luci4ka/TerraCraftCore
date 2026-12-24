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

import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.config.CommandKey;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.storage.Sql;

/**
 * Кулдауны команд.
 *
 * <p>Чтение — всегда из памяти (без запросов в БД из игрового потока). Значения из БД подгружаются
 * один раз в фоне при входе игрока ({@link #preload(UUID)}) и при первом обращении. Запись —
 * асинхронная, на пуле виртуальных потоков хранилища.
 */
public class CooldownManager {

  private final TerraCorePlugin plugin;

  private final Map<UUID, Map<CommandKey, Long>> cooldowns = new ConcurrentHashMap<>();
  private final Map<UUID, Map<CommandKey, Long>> pending = new ConcurrentHashMap<>();

  /** Игроки, чьи кулдауны уже загружены из БД (или БД недоступна). */
  private final Set<UUID> preloaded = ConcurrentHashMap.newKeySet();

  /**
   * UUID → токен текущей фоновой загрузки. Токен защищает от двух гонок: дублирующих запросов
   * (putIfAbsent) и устаревшего результата, который завершился уже после сброса состояния
   * (clearMemoryOnly на quit).
   */
  private final Map<UUID, Object> preloadTokens = new ConcurrentHashMap<>();

  public CooldownManager(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public boolean check(@NotNull Player player, @NotNull CommandKey key) {
    if (!tryAcquire(player, key)) return false;
    commit(player, key);
    return true;
  }

  public boolean tryAcquire(@NotNull Player player, @NotNull CommandKey key) {
    int seconds = plugin.config().get().cooldowns().forCommand(key);
    if (seconds <= 0) return true;

    ensurePreloaded(player.getUniqueId());

    long now = System.currentTimeMillis();
    Map<CommandKey, Long> map =
        cooldowns.computeIfAbsent(player.getUniqueId(), _ -> new ConcurrentHashMap<>());

    Long until = map.get(key);
    if (until != null && until > now) {
      long left = (until - now) / 1000 + 1;
      plugin.msg().send(player, LangKey.COOLDOWN_ACTIVE, "value", left);
      return false;
    }

    pending
        .computeIfAbsent(player.getUniqueId(), _ -> new ConcurrentHashMap<>())
        .put(key, now + seconds * 1000L);
    return true;
  }

  public void commit(@NotNull Player player, @NotNull CommandKey key) {
    Map<CommandKey, Long> map = pending.get(player.getUniqueId());
    if (map == null) return;
    Long until = map.remove(key);
    if (until == null) return;

    cooldowns.computeIfAbsent(player.getUniqueId(), _ -> new ConcurrentHashMap<>()).put(key, until);

    saveAsync(player.getUniqueId(), key, until);
  }

  public void rollback(@NotNull Player player, @NotNull CommandKey key) {
    Map<CommandKey, Long> map = pending.get(player.getUniqueId());
    if (map != null) map.remove(key);
  }

  public void clear(@NotNull UUID uuid) {
    cooldowns.remove(uuid);
    pending.remove(uuid);
    preloaded.remove(uuid);
    preloadTokens.remove(uuid);
    deleteAsync(uuid);
  }

  /** Оставшееся время кулдауна (сек). Только память — без запросов в БД. */
  public int remaining(@NotNull Player player, @NotNull CommandKey key) {
    ensurePreloaded(player.getUniqueId());

    Map<CommandKey, Long> map = cooldowns.get(player.getUniqueId());
    if (map == null) return 0;

    Long until = map.get(key);
    if (until == null) return 0;

    long left = until - System.currentTimeMillis();
    if (left <= 0) {
      map.remove(key);
      return 0;
    }
    return (int) (left / 1000) + 1;
  }

  // ============ Загрузка из БД (фон) ============

  /** Однократная фоновая загрузка кулдаунов игрока из БД. Вызывать на входе. */
  public void preload(@NotNull UUID uuid) {
    if (!plugin.storage().isAvailable()) return;
    if (preloaded.contains(uuid)) return;

    Object token = new Object();
    if (preloadTokens.putIfAbsent(uuid, token) != null) return; // загрузка уже идёт

    String sql =
        "SELECT command_key, expires_at FROM "
            + plugin.storage().prefix()
            + "cooldowns WHERE uuid = ?";
    plugin
        .storage()
        .<Map<CommandKey, Long>>queryAsync(
            "Cooldown.preload",
            Map.of(),
            c -> {
              Map<CommandKey, Long> loaded = new EnumMap<>(CommandKey.class);
              long now = System.currentTimeMillis();
              for (var row :
                  Sql.queryList(
                      c,
                      sql,
                      rs -> new Object[] {rs.getString(1), rs.getLong(2)},
                      uuid.toString())) {
                CommandKey k = parseKey((String) row[0]);
                long expires = (Long) row[1];
                if (k != null && expires > now) loaded.put(k, expires);
              }
              return loaded;
            })
        .whenComplete((loaded, error) -> {
          // Состояние сброшено (quit) или загрузка перезапущена — результат устарел
          if (!preloadTokens.remove(uuid, token)) return;

          preloaded.add(uuid); // помечаем только после реальной загрузки
          if (loaded == null || loaded.isEmpty()) return;
          Map<CommandKey, Long> mem =
              cooldowns.computeIfAbsent(uuid, _ -> new ConcurrentHashMap<>());
          loaded.forEach(mem::putIfAbsent);
        });
  }

  private void ensurePreloaded(@NotNull UUID uuid) {
    if (!preloaded.contains(uuid)) {
      preload(uuid);
    }
  }

  private @Nullable CommandKey parseKey(@Nullable String raw) {
    if (raw == null) return null;
    try {
      return CommandKey.valueOf(raw);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  // ============ Запись (фон) ============

  private void saveAsync(@NotNull UUID uuid, @NotNull CommandKey key, long until) {
    String sql =
        "REPLACE INTO "
            + plugin.storage().prefix()
            + "cooldowns (uuid, command_key, expires_at) VALUES (?, ?, ?)";
    plugin
        .storage()
        .updateAsync("Cooldown.save", c -> Sql.update(c, sql, uuid.toString(), key.name(), until));
  }

  private void deleteAsync(@NotNull UUID uuid) {
    String sql = "DELETE FROM " + plugin.storage().prefix() + "cooldowns WHERE uuid = ?";
    plugin.storage().updateAsync("Cooldown.delete", c -> Sql.update(c, sql, uuid.toString()));
  }

  public void cleanupExpired() {
    String sql = "DELETE FROM " + plugin.storage().prefix() + "cooldowns WHERE expires_at < ?";
    plugin
        .storage()
        .<Integer>queryAsync(
            "Cooldown.cleanup", 0, c -> Sql.update(c, sql, System.currentTimeMillis()))
        .thenAccept(deleted -> {
          if (deleted != null && deleted > 0) {
            plugin.getLogger().info("Cooldown cleanup: removed " + deleted);
          }
        });
  }

  public void clearMemoryOnly(@NotNull UUID uuid) {
    cooldowns.remove(uuid);
    pending.remove(uuid);
    preloaded.remove(uuid);
    preloadTokens.remove(uuid);
  }
}
