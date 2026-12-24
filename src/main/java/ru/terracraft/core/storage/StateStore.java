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

import java.sql.Connection;
import java.sql.SQLException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;

/**
 * Хранилище состояний вида (uuid, key, value).
 *
 * <p>Чтение из игрового потока — только через {@link #getStringAsync}/{@link #getAsync}; запись
 * всегда асинхронная ({@link #setString}/{@link #clear}). Синхронное чтение ({@link #get}/{@link
 * #getString}) — для API и фоновых потоков.
 */
public class StateStore {

  private final TerraCorePlugin plugin;

  public StateStore(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  // ============ Sync (API / тесты) ============

  public boolean get(@NotNull UUID uuid, @NotNull String key) {
    String value = getString(uuid, key);
    return value != null && Boolean.parseBoolean(value);
  }

  /**
   * Синхронное чтение. Блокирует поток — вызывать только из асинхронного контекста или из
   * публичного API (не из игрового потока / команд).
   */
  public @Nullable String getString(@NotNull UUID uuid, @NotNull String key) {
    String table = table();
    String sql = "SELECT state_value FROM " + table + " WHERE uuid = ? AND state_key = ?";
    return plugin
        .storage()
        .querySync("StateStore.getString", null, c -> readValue(c, sql, uuid, key));
  }

  // ============ Async ============

  /** Асинхронно прочитать строковое состояние (null, если нет). */
  public @NotNull CompletableFuture<String> getStringAsync(
      @NotNull UUID uuid, @NotNull String key) {
    String table = table();
    String sql = "SELECT state_value FROM " + table + " WHERE uuid = ? AND state_key = ?";
    return plugin
        .storage()
        .queryAsync("StateStore.getString", null, c -> readValue(c, sql, uuid, key));
  }

  /** Асинхронно прочитать булево состояние. */
  public @NotNull CompletableFuture<Boolean> getAsync(@NotNull UUID uuid, @NotNull String key) {
    return getStringAsync(uuid, key).thenApply(v -> v != null && Boolean.parseBoolean(v));
  }

  // ============ Запись ============

  public void set(@NotNull UUID uuid, @NotNull String key, boolean value) {
    setString(uuid, key, String.valueOf(value));
  }

  public void setString(@NotNull UUID uuid, @NotNull String key, @NotNull String value) {
    String sql =
        "REPLACE INTO "
            + table()
            + " (uuid, state_key, state_value, updated_at) VALUES (?, ?, ?, ?)";
    plugin
        .storage()
        .updateAsync(
            "StateStore.setString",
            c -> Sql.update(c, sql, uuid.toString(), key, value, System.currentTimeMillis()));
  }

  public void clear(@NotNull UUID uuid, @NotNull String key) {
    String sql = "DELETE FROM " + table() + " WHERE uuid = ? AND state_key = ?";
    plugin.storage().updateAsync("StateStore.clear", c -> Sql.update(c, sql, uuid.toString(), key));
  }

  private @Nullable String readValue(
      @NotNull Connection c, @NotNull String sql, @NotNull UUID uuid, @NotNull String key)
      throws SQLException {
    return Sql.queryOne(c, sql, rs -> rs.getString(1), uuid.toString(), key);
  }

  private @NotNull String table() {
    return plugin.storage().prefix() + "states";
  }
}
