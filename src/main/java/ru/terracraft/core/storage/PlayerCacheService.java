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

package ru.terracraft.core.storage;

import module java.base;

import java.sql.ResultSet;
import java.sql.SQLException;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;

/**
 * Кэш офлайн-игроков (seen / whois).
 *
 * <p>Записывается при входе/выходе, читается для офлайн-игроков. Снимок данных игрока формируется
 * <b>на главном потоке</b>, запись в БД — асинхронно на пуле хранилища.
 *
 * <p>Если хранилище недоступно — методы тихо возвращают {@code null} (graceful skip в тестах / без
 * БД).
 */
public class PlayerCacheService {

  /** Размер in-memory кэша последних снимков (LRU). */
  private static final int RECENT_CAPACITY = 256;

  private static final String SELECT_DATA =
      "SELECT uuid, name, first_join, last_seen, last_ip, last_world, "
          + "last_x, last_y, last_z, last_gamemode FROM ";

  private final TerraCorePlugin plugin;

  /** Последние известные снимки игроков — чтобы API/команды не ждали БД. */
  private final Map<UUID, PlayerData> recent =
      Collections.synchronizedMap(
          new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<UUID, PlayerData> eldest) {
              return size() > RECENT_CAPACITY;
            }
          });

  public PlayerCacheService(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  /**
   * Зафиксировать данные игрока. Вызывать из главного потока — снимок состояния снимается сразу,
   * запись в БД идёт в фоне.
   */
  public void record(@NotNull Player player) {
    Location loc = player.getLocation();
    String ip =
        player.getAddress() != null && player.getAddress().getAddress() != null
            ? player.getAddress().getAddress().getHostAddress()
            : null;

    long now = System.currentTimeMillis();
    long firstJoin = player.getFirstPlayed() > 0 ? player.getFirstPlayed() : now;

    PlayerData snapshot =
        new PlayerData(
            player.getUniqueId(),
            player.getName(),
            firstJoin,
            now,
            ip,
            loc.getWorld() != null ? loc.getWorld().getName() : null,
            loc.getX(),
            loc.getY(),
            loc.getZ(),
            player.getGameMode().name());

    recent.put(snapshot.uuid(), snapshot);

    String q =
        "REPLACE INTO "
            + table()
            + " (uuid, name, first_join, last_seen, last_ip, last_world, "
            + "last_x, last_y, last_z, last_gamemode) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    plugin
        .storage()
        .updateAsync(
            "PlayerCache.record",
            c ->
                Sql.update(
                    c,
                    q,
                    snapshot.uuid().toString(),
                    snapshot.name(),
                    snapshot.firstJoin(),
                    snapshot.lastSeen(),
                    snapshot.lastIp(),
                    snapshot.lastWorld(),
                    snapshot.lastX(),
                    snapshot.lastY(),
                    snapshot.lastZ(),
                    snapshot.lastGamemode()));
  }

  /**
   * Синхронное чтение (память → БД). Не вызывать из игрового потока; для команд/слушателей
   * используйте {@link #getAsync(UUID)}.
   */
  public @Nullable PlayerData get(@NotNull UUID uuid) {
    PlayerData cached = recent.get(uuid);
    if (cached != null) return cached;

    String q = SELECT_DATA + table() + " WHERE uuid = ?";
    PlayerData data =
        plugin
            .storage()
            .querySync(
                "PlayerCache.get", null, c -> Sql.queryOne(c, q, this::readData, uuid.toString()));
    if (data != null) recent.put(uuid, data);
    return data;
  }

  /** Асинхронное чтение: память → пул хранилища. */
  public @NotNull CompletableFuture<PlayerData> getAsync(@NotNull UUID uuid) {
    PlayerData cached = recent.get(uuid);
    if (cached != null) return CompletableFuture.completedFuture(cached);

    String q = SELECT_DATA + table() + " WHERE uuid = ?";
    return plugin
        .storage()
        .queryAsync(
            "PlayerCache.get", null, c -> Sql.queryOne(c, q, this::readData, uuid.toString()))
        .thenApply(data -> {
          if (data != null) recent.put(data.uuid(), data);
          return data;
        });
  }

  /** Синхронный поиск UUID по имени (не из игрового потока). */
  public @Nullable UUID findUuidByName(@NotNull String name) {
    String q =
        "SELECT uuid FROM "
            + table()
            + " WHERE LOWER(name) = LOWER(?) ORDER BY last_seen DESC LIMIT 1";
    String raw =
        plugin
            .storage()
            .querySync(
                "PlayerCache.find", null, c -> Sql.queryOne(c, q, rs -> rs.getString(1), name));
    return parseUuid(raw);
  }

  /** Асинхронный поиск UUID по имени. */
  public @NotNull CompletableFuture<UUID> findUuidByNameAsync(@NotNull String name) {
    String q =
        "SELECT uuid FROM "
            + table()
            + " WHERE LOWER(name) = LOWER(?) ORDER BY last_seen DESC LIMIT 1";
    return plugin
        .storage()
        .<String>queryAsync(
            "PlayerCache.find", null, c -> Sql.queryOne(c, q, rs -> rs.getString(1), name))
        .thenApply(PlayerCacheService::parseUuid);
  }

  /** Асинхронный поиск: имя → последний снимок из кэша/БД. */
  public @NotNull CompletableFuture<PlayerData> findByNameAsync(@NotNull String name) {
    return findUuidByNameAsync(name)
        .thenCompose(
            uuid -> uuid == null ? CompletableFuture.completedFuture(null) : getAsync(uuid));
  }

  private static @Nullable UUID parseUuid(@Nullable String raw) {
    if (raw == null) return null;
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private @NotNull PlayerData readData(@NotNull ResultSet rs) throws SQLException {
    return new PlayerData(
        UUID.fromString(rs.getString("uuid")),
        rs.getString("name"),
        rs.getLong("first_join"),
        rs.getLong("last_seen"),
        rs.getString("last_ip"),
        rs.getString("last_world"),
        rs.getDouble("last_x"),
        rs.getDouble("last_y"),
        rs.getDouble("last_z"),
        rs.getString("last_gamemode"));
  }

  private @NotNull String table() {
    return plugin.storage().prefix() + "players";
  }

  public record PlayerData(
      @NotNull UUID uuid,
      @NotNull String name,
      long firstJoin,
      long lastSeen,
      @Nullable String lastIp,
      @Nullable String lastWorld,
      double lastX,
      double lastY,
      double lastZ,
      @Nullable String lastGamemode) {}
}
