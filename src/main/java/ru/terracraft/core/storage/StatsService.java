package ru.terracraft.core.storage;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;

import module java.base;
import java.sql.SQLException;

/**
 * Статистика использования команд.
 *
 * <p>Инкремент — переносимый между MariaDB и H2: сначала {@code UPDATE ... uses = uses + 1},
 * если строка ещё не создана — {@code INSERT}; при гонке (кто-то вставил параллельно)
 * повторяем {@code UPDATE}. Всё выполняется асинхронно на пуле хранилища.
 */
public class StatsService {

    /** Длина колонки command_key. */
    private static final int KEY_MAX_LENGTH = 32;

    private final TerraCorePlugin plugin;

    public StatsService(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void increment(@NotNull Player player, @NotNull String commandKey) {
        increment(player.getUniqueId(), commandKey);
    }

    public void increment(@NotNull UUID uuid, @NotNull String commandKey) {
        String table = table();
        String key = commandKey.length() > KEY_MAX_LENGTH
                ? commandKey.substring(0, KEY_MAX_LENGTH) : commandKey;
        String id = uuid.toString();

        String update = "UPDATE " + table
                + " SET uses = uses + 1, last_used = ? WHERE uuid = ? AND command_key = ?";
        String insert = "INSERT INTO " + table
                + " (uuid, command_key, uses, last_used) VALUES (?, ?, 1, ?)";

        long now = System.currentTimeMillis();
        plugin.storage().updateAsync("Stats.increment", c -> {
            // UPDATE → (если строки ещё нет) INSERT → при гонке (кто-то вставил параллельно)
            // снова UPDATE. До 3 попыток — без диалект-специфичных upsert'ов.
            for (int attempt = 0; attempt < 3; attempt++) {
                if (Sql.update(c, update, now, id, key) > 0) return;
                try {
                    Sql.update(c, insert, id, key, now);
                    return;
                } catch (SQLException race) {
                    // Параллельный инкремент успел вставить строку — следующая итерация досчитает её.
                }
            }
        });
    }

    /** Синхронное чтение (не из игрового потока). Для игрового — {@link #getUsesAsync}. */
    public long getUses(@NotNull UUID uuid, @NotNull String commandKey) {
        String sql = "SELECT uses FROM " + table() + " WHERE uuid = ? AND command_key = ?";
        Long uses = plugin.storage().querySync("Stats.get", 0L, c ->
                Sql.queryOne(c, sql, rs -> rs.getLong(1), uuid.toString(), commandKey));
        // Записи может ещё не быть (инкремент в очереди) — queryOne вернёт null
        return uses == null ? 0L : uses;
    }

    public @NotNull CompletableFuture<Long> getUsesAsync(@NotNull UUID uuid, @NotNull String commandKey) {
        String sql = "SELECT uses FROM " + table() + " WHERE uuid = ? AND command_key = ?";
        return plugin.storage().<Long>queryAsync("Stats.get", 0L, c ->
                        Sql.queryOne(c, sql, rs -> rs.getLong(1), uuid.toString(), commandKey))
                .thenApply(uses -> uses == null ? 0L : uses);
    }

    private @NotNull String table() {
        return plugin.storage().prefix() + "stats";
    }
}
