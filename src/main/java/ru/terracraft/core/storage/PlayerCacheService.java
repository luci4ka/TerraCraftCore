package ru.terracraft.core.storage;

import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.api.SQLQuery;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;

import java.sql.ResultSet;

import module java.base;

/**
 * Кэш офлайн-игроков (seen / whois).
 *
 * <p>Записывается при входе/выходе, читается для офлайн-игроков.
 * Снимок данных игрока формируется <b>на главном потоке</b>,
 * запись в БД — асинхронно на пуле EasySQL.
 *
 * <p>Если MineSQL не загружен — методы тихо возвращают {@code null}
 * (graceful skip в тестах / без плагина).
 */
public class PlayerCacheService {

    /** Размер in-memory кэша последних снимков (LRU). */
    private static final int RECENT_CAPACITY = 256;

    private final TerraCorePlugin plugin;

    /** Последние известные снимки игроков — чтобы API/команды не ждали БД. */
    private final Map<UUID, PlayerData> recent = Collections.synchronizedMap(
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
     * Зафиксировать данные игрока. Вызывать из главного потока —
     * снимок состояния снимается сразу, запись в БД идёт в фоне.
     */
    public void record(@NotNull Player player) {
        Location loc = player.getLocation();
        String ip = player.getAddress() != null
                && player.getAddress().getAddress() != null
                ? player.getAddress().getAddress().getHostAddress()
                : null;

        long now = System.currentTimeMillis();
        long firstJoin = player.getFirstPlayed() > 0 ? player.getFirstPlayed() : now;

        PlayerData snapshot = new PlayerData(
                player.getUniqueId(),
                player.getName(),
                firstJoin,
                now,
                ip,
                loc.getWorld() != null ? loc.getWorld().getName() : null,
                loc.getX(),
                loc.getY(),
                loc.getZ(),
                player.getGameMode().name()
        );

        recent.put(snapshot.uuid(), snapshot);

        String table = table();
        String q = "REPLACE INTO " + table + " (uuid, name, first_join, last_seen, last_ip, last_world, last_x, last_y, last_z, last_gamemode) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        plugin.storage().updateAsync("PlayerCache.record", sql ->
                sql.executeSQL(q, new Object[]{
                        snapshot.uuid().toString(),
                        snapshot.name(),
                        snapshot.firstJoin(),
                        snapshot.lastSeen(),
                        snapshot.lastIp(),
                        snapshot.lastWorld(),
                        snapshot.lastX(),
                        snapshot.lastY(),
                        snapshot.lastZ(),
                        snapshot.lastGamemode()
                }));
    }

    /**
     * Синхронное чтение (память → БД). Не вызывать из игрового потока;
     * для команд/слушателей используйте {@link #getAsync(UUID)}.
     */
    public @Nullable PlayerData get(@NotNull UUID uuid) {
        PlayerData cached = recent.get(uuid);
        if (cached != null) return cached;

        SQLManager sql = plugin.storage().sqlReadyOrNull();
        if (sql == null) return null;

        String table = table();
        try (SQLQuery query = sql.createQuery()
                .inTable(table)
                .addCondition("uuid", uuid.toString())
                .build()
                .execute()) {
            ResultSet rs = query.getResultSet();
            if (!rs.next()) return null;
            PlayerData data = readData(rs);
            recent.put(uuid, data);
            return data;
        } catch (Exception e) {
            plugin.getLogger().warning("PlayerCache.get: " + e.getMessage());
            return null;
        }
    }

    /** Асинхронное чтение: память → пул EasySQL. */
    public @NotNull CompletableFuture<PlayerData> getAsync(@NotNull UUID uuid) {
        PlayerData cached = recent.get(uuid);
        if (cached != null) return CompletableFuture.completedFuture(cached);

        String table = table();
        return plugin.storage().queryAsync("PlayerCache.get", null, sql -> {
            try (SQLQuery query = sql.createQuery()
                    .inTable(table)
                    .addCondition("uuid", uuid.toString())
                    .build()
                    .execute()) {
                ResultSet rs = query.getResultSet();
                return rs.next() ? readData(rs) : null;
            }
        }).thenApply(data -> {
            if (data != null) recent.put(data.uuid(), data);
            return data;
        });
    }

    /** Синхронный поиск UUID по имени (не из игрового потока). */
    public @Nullable UUID findUuidByName(@NotNull String name) {
        SQLManager sql = plugin.storage().sqlReadyOrNull();
        if (sql == null) return null;

        String table = table();
        try (SQLQuery query = sql.createQuery()
                .inTable(table)
                .addCondition("name", name)
                .orderBy("last_seen", false)
                .setLimit(1)
                .build()
                .execute()) {
            ResultSet rs = query.getResultSet();
            return rs.next() ? UUID.fromString(rs.getString("uuid")) : null;
        } catch (Exception e) {
            plugin.getLogger().warning("PlayerCache.find: " + e.getMessage());
            return null;
        }
    }

    /** Асинхронный поиск UUID по имени. */
    public @NotNull CompletableFuture<UUID> findUuidByNameAsync(@NotNull String name) {
        String table = table();
        return plugin.storage().queryAsync("PlayerCache.find", null, sql -> {
            try (SQLQuery query = sql.createQuery()
                    .inTable(table)
                    .addCondition("name", name)
                    .orderBy("last_seen", false)
                    .setLimit(1)
                    .build()
                    .execute()) {
                ResultSet rs = query.getResultSet();
                return rs.next() ? UUID.fromString(rs.getString("uuid")) : null;
            }
        });
    }

    /** Асинхронный поиск: имя → последний снимок из кэша/БД. */
    public @NotNull CompletableFuture<PlayerData> findByNameAsync(@NotNull String name) {
        return findUuidByNameAsync(name).thenCompose(uuid ->
                uuid == null ? CompletableFuture.completedFuture(null) : getAsync(uuid));
    }

    private @NotNull PlayerData readData(@NotNull ResultSet rs) throws Exception {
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
                rs.getString("last_gamemode")
        );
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
            @Nullable String lastGamemode
    ) {}
}
