package ru.terracraft.core.storage;

import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.api.SQLQuery;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;

import java.sql.ResultSet;

import module java.base;

/**
 * Хранилище состояний вида (uuid, key, value).
 *
 * <p>Чтение из игрового потока — только через {@link #getStringAsync}/{@link #getAsync};
 * запись всегда асинхронная ({@link #setString}/{@link #clear}).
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
     * Синхронное чтение. Блокирует поток — вызывать только из асинхронного
     * контекста или из публичного API (не из игрового потока / команд).
     */
    public @Nullable String getString(@NotNull UUID uuid, @NotNull String key) {
        SQLManager sql = plugin.storage().sqlReadyOrNull();
        if (sql == null) return null;

        String table = table();
        try (SQLQuery query = sql.createQuery()
                .inTable(table)
                .addCondition("uuid", uuid.toString())
                .addCondition("state_key", key)
                .build()
                .execute()) {
            ResultSet rs = query.getResultSet();
            return rs.next() ? rs.getString("state_value") : null;
        } catch (Exception e) {
            plugin.getLogger().warning("StateStore.getString: " + e.getMessage());
            return null;
        }
    }

    // ============ Async ============

    /** Асинхронно прочитать строковое состояние (пустая строка/null, если нет). */
    public @NotNull CompletableFuture<String> getStringAsync(@NotNull UUID uuid, @NotNull String key) {
        String table = table();
        return plugin.storage().queryAsync("StateStore.getString", null, sql -> {
            try (SQLQuery query = sql.createQuery()
                    .inTable(table)
                    .addCondition("uuid", uuid.toString())
                    .addCondition("state_key", key)
                    .build()
                    .execute()) {
                ResultSet rs = query.getResultSet();
                return rs.next() ? rs.getString("state_value") : null;
            }
        });
    }

    /** Асинхронно прочитать булево состояние. */
    public @NotNull CompletableFuture<Boolean> getAsync(@NotNull UUID uuid, @NotNull String key) {
        return getStringAsync(uuid, key)
                .thenApply(v -> v != null && Boolean.parseBoolean(v));
    }

    // ============ Запись ============

    public void set(@NotNull UUID uuid, @NotNull String key, boolean value) {
        setString(uuid, key, String.valueOf(value));
    }

    public void setString(@NotNull UUID uuid, @NotNull String key, @NotNull String value) {
        String table = table();
        String sql = "REPLACE INTO " + table
                + " (uuid, state_key, state_value, updated_at) VALUES (?, ?, ?, ?)";
        plugin.storage().updateAsync("StateStore.setString", s -> s.executeSQL(sql, new Object[]{
                uuid.toString(), key, value, System.currentTimeMillis()
        }));
    }

    public void clear(@NotNull UUID uuid, @NotNull String key) {
        String table = table();
        String sql = "DELETE FROM " + table + " WHERE uuid = ? AND state_key = ?";
        plugin.storage().updateAsync("StateStore.clear", s ->
                s.executeSQL(sql, new Object[]{uuid.toString(), key}));
    }

    private @NotNull String table() {
        return plugin.storage().prefix() + "states";
    }
}
