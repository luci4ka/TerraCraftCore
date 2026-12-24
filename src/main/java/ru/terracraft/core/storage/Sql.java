package ru.terracraft.core.storage;

import org.jetbrains.annotations.NotNull;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Маленькая обёртка над JDBC, чтобы не тащить ORM/query-builder.
 *
 * <p>Все методы используют {@link PreparedStatement} — SQL-инъекции через
 * значения параметров невозможны. Имена таблиц подставляются только из
 * {@link StorageManager#prefix()} (валидируется по regex).
 */
public final class Sql {

    /** Маппер строки результата в объект. */
    @FunctionalInterface
    public interface RowMapper<T> {
        T map(@NotNull ResultSet rs) throws SQLException;
    }

    private Sql() {}

    /** Выполнить INSERT/UPDATE/DELETE/DDL, вернуть число затронутых строк. */
    public static int update(@NotNull Connection connection,
                             @NotNull String sql,
                             Object... params) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        }
    }

    /** Выполнить SELECT и вернуть первую строку или {@code null}. */
    public static <T> T queryOne(@NotNull Connection connection,
                                 @NotNull String sql,
                                 @NotNull RowMapper<T> mapper,
                                 Object... params) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapper.map(rs) : null;
            }
        }
    }

    /** Выполнить SELECT и вернуть все строки. */
    public static <T> List<T> queryList(@NotNull Connection connection,
                                        @NotNull String sql,
                                        @NotNull RowMapper<T> mapper,
                                        Object... params) throws SQLException {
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
