package ru.terracraft.core.manager;

import cc.carm.lib.easysql.api.SQLQuery;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.config.CommandKey;
import ru.terracraft.core.lang.LangKey;

import java.sql.ResultSet;

import module java.base;

/**
 * Кулдауны команд.
 *
 * <p>Чтение — всегда из памяти (без запросов в БД из игрового потока).
 * Значения из БД подгружаются один раз в фоне при входе игрока
 * ({@link #preload(UUID)}) и при первом обращении. Запись — асинхронная,
 * на пуле EasySQL.
 */
public class CooldownManager {

    private final TerraCorePlugin plugin;

    private final Map<UUID, Map<CommandKey, Long>> cooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Map<CommandKey, Long>> pending = new ConcurrentHashMap<>();

    /** Игроки, для которых уже запускалась фоновая загрузка из БД. */
    private final java.util.Set<UUID> preloaded = ConcurrentHashMap.newKeySet();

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
        Map<CommandKey, Long> map = cooldowns.computeIfAbsent(
                player.getUniqueId(), _ -> new ConcurrentHashMap<>());

        Long until = map.get(key);
        if (until != null && until > now) {
            long left = (until - now) / 1000 + 1;
            plugin.msg().send(player, LangKey.COOLDOWN_ACTIVE, "value", left);
            return false;
        }

        pending.computeIfAbsent(player.getUniqueId(), _ -> new ConcurrentHashMap<>())
                .put(key, now + seconds * 1000L);
        return true;
    }

    public void commit(@NotNull Player player, @NotNull CommandKey key) {
        Map<CommandKey, Long> map = pending.get(player.getUniqueId());
        if (map == null) return;
        Long until = map.remove(key);
        if (until == null) return;

        cooldowns.computeIfAbsent(player.getUniqueId(), _ -> new ConcurrentHashMap<>())
                .put(key, until);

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
        if (!preloaded.add(uuid)) return;

        String table = plugin.storage().prefix() + "cooldowns";
        plugin.storage().<Map<CommandKey, Long>>queryAsync("Cooldown.preload",
                new EnumMap<>(CommandKey.class), sql -> {
                    Map<CommandKey, Long> loaded = new EnumMap<>(CommandKey.class);
                    try (SQLQuery query = sql.createQuery()
                            .inTable(table)
                            .addCondition("uuid", uuid.toString())
                            .build()
                            .execute()) {
                        ResultSet rs = query.getResultSet();
                        long now = System.currentTimeMillis();
                        while (rs.next()) {
                            CommandKey k = parseKey(rs.getString("command_key"));
                            long expires = rs.getLong("expires_at");
                            if (k != null && expires > now) {
                                loaded.put(k, expires);
                            }
                        }
                    }
                    return loaded;
                })
                .thenAccept(loaded -> {
                    if (loaded == null || loaded.isEmpty()) return;
                    Map<CommandKey, Long> mem = cooldowns.computeIfAbsent(
                            uuid, _ -> new ConcurrentHashMap<>());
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
        String table = plugin.storage().prefix() + "cooldowns";
        String sql = "REPLACE INTO " + table + " (uuid, command_key, expires_at) VALUES (?, ?, ?)";
        plugin.storage().updateAsync("Cooldown.save", s ->
                s.executeSQL(sql, new Object[]{uuid.toString(), key.name(), until}));
    }

    private void deleteAsync(@NotNull UUID uuid) {
        String table = plugin.storage().prefix() + "cooldowns";
        String sql = "DELETE FROM " + table + " WHERE uuid = ?";
        plugin.storage().updateAsync("Cooldown.delete", s ->
                s.executeSQL(sql, new Object[]{uuid.toString()}));
    }

    public void cleanupExpired() {
        String table = plugin.storage().prefix() + "cooldowns";
        String sql = "DELETE FROM " + table + " WHERE expires_at < ?";
        plugin.storage().updateAsync("Cooldown.cleanup", s -> {
            Integer deleted = s.executeSQL(sql, new Object[]{System.currentTimeMillis()});
            if (deleted != null && deleted > 0) {
                plugin.getLogger().info("Cooldown cleanup: removed " + deleted);
            }
        });
    }

    public void clearMemoryOnly(@NotNull UUID uuid) {
        cooldowns.remove(uuid);
        pending.remove(uuid);
        preloaded.remove(uuid);
    }
}
