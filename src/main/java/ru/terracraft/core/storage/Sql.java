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

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.NotNull;

/**
 * Маленькая обёртка над JDBC, чтобы не тащить ORM/query-builder.
 *
 * <p>Все методы используют {@link PreparedStatement} — SQL-инъекции через значения параметров
 * невозможны. Имена таблиц подставляются только из {@link StorageManager#prefix()} (валидируется по
 * regex).
 */
public final class Sql {

  /** Маппер строки результата в объект. */
  @FunctionalInterface
  public interface RowMapper<T> {
    T map(@NotNull ResultSet rs) throws SQLException;
  }

  private Sql() {}

  /** Выполнить INSERT/UPDATE/DELETE/DDL, вернуть число затронутых строк. */
  public static int update(@NotNull Connection connection, @NotNull String sql, Object... params)
      throws SQLException {
    try (PreparedStatement ps = connection.prepareStatement(sql)) {
      bind(ps, params);
      return ps.executeUpdate();
    }
  }

  /** Выполнить SELECT и вернуть первую строку или {@code null}. */
  public static <T> T queryOne(
      @NotNull Connection connection,
      @NotNull String sql,
      @NotNull RowMapper<T> mapper,
      Object... params)
      throws SQLException {
    try (PreparedStatement ps = connection.prepareStatement(sql)) {
      bind(ps, params);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next() ? mapper.map(rs) : null;
      }
    }
  }

  /** Выполнить SELECT и вернуть все строки. */
  public static <T> List<T> queryList(
      @NotNull Connection connection,
      @NotNull String sql,
      @NotNull RowMapper<T> mapper,
      Object... params)
      throws SQLException {
    try (PreparedStatement ps = connection.prepareStatement(sql)) {
      bind(ps, params);
      try (ResultSet rs = ps.executeQuery()) {
        List<T> out = new ArrayList<>(16);
        while (rs.next()) out.add(mapper.map(rs));
        return out;
      }
    }
  }

  private static void bind(@NotNull PreparedStatement ps, Object... params) throws SQLException {
    for (int i = 0; i < params.length; i++) {
      ps.setObject(i + 1, params[i]);
    }
  }
}
