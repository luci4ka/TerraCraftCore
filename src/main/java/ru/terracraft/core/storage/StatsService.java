package ru.terracraft.core.storage;

import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.api.SQLQuery;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;

import java.sql.ResultSet;

import module java.base;

/**
 * Статистика использования команд.
 *
 * <p>Инкремент — атомарный {@code INSERT ... ON DUPLICATE KEY UPDATE} (MariaDB/MySQL),
 * выполняется асинхронно на пуле EasySQL, что исключает гонку между
 * {@code UPDATE} (0 строк) и {@code INSERT} при одновременных вызовах.
 */
public class StatsService {

    private final TerraCorePlugin plugin;

    public StatsService(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void increment(@NotNull Player player, @NotNull String commandKey) {
        increment(player.getUniqueId(), commandKey);
    }

    public void increment(@NotNull UUID uuid, @NotNull String commandKey) {
        String table = table();
        // MariaDB/MySQL: атомарный upsert — один statement, без гонки.
        // Без deprecated VALUES(col) (MySQL 8.0.20+) и работает в H2 MySQL-режиме.
        String sql = "INSERT INTO " + table + " (uuid, command_key, uses, last_used) "
                + "VALUES (?, ?, 1, ?) "
                + "ON DUPLICATE KEY UPDATE uses = uses + 1, last_used = ?";

        long now = System.currentTimeMillis();
        plugin.storage().updateAsync("Stats.increment", s ->
                s.executeSQL(sql, new Object[]{uuid.toString(), commandKey, now, now}));
    }

    /** Синхронное чтение (не из игрового потока). Для игрового — {@link #getUsesAsync}. */
    public long getUses(@NotNull UUID uuid, @NotNull String commandKey) {
        SQLManager sql = plugin.storage().sqlReadyOrNull();
        if (sql == null) return 0;

        String table = table();
        try (SQLQuery query = sql.createQuery()
                .inTable(table)
                .addCondition("uuid", uuid.toString())
                .addCondition("command_key", commandKey)
                .build()
                .execute()) {
            ResultSet rs = query.getResultSet();
            return rs.next() ? rs.getLong("uses") : 0;
        } catch (Exception e) {
            plugin.getLogger().warning("Stats.get: " + e.getMessage());
            return 0;
        }
    }

    public @NotNull CompletableFuture<Long> getUsesAsync(@NotNull UUID uuid, @NotNull String commandKey) {
        String table = table();
        return plugin.storage().queryAsync("Stats.get", 0L, sql -> {
            try (SQLQuery query = sql.createQuery()
                    .inTable(table)
                    .addCondition("uuid", uuid.toString())
                    .addCondition("command_key", commandKey)
                    .build()
                    .execute()) {
                ResultSet rs = query.getResultSet();
                return rs.next() ? rs.getLong("uses") : 0L;
            }
        });
    }

    private @NotNull String table() {
        return plugin.storage().prefix() + "stats";
    }
}
