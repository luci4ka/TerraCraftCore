package ru.terracraft.core.storage;

import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.api.SQLQuery;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;

import java.sql.ResultSet;

import module java.base;

/**
 * Внутренняя почта (offline-сообщения между игроками).
 *
 * <p><b>Потоки:</b> все обращения к БД асинхронные (пул EasySQL).
 * {@link #unreadCount(UUID)} — неблокирующий: отдаёт значение из кэша
 * и при необходимости запускает фоновое обновление (используется в PAPI,
 * где плейсхолдеры запрашиваются очень часто).
 *
 * <p>Graceful skip: если MineSQL не загружен — методы тихо возвращают
 * {@code null}/{@code 0}/пустой список.
 */
public class MailService {

    /** Максимальная длина сообщения (символов). */
    public static final int MAX_LENGTH = 512;

    /** Свежесть кэша unread до фонового обновления. */
    private static final long UNREAD_TTL_MS = 5_000;

    private final TerraCorePlugin plugin;

    /** UUID → кэш количества непрочитанных. */
    private final Map<UUID, UnreadState> unread = new ConcurrentHashMap<>();
    /** UUID → уже идёт фоновое обновление. */
    private final Set<UUID> refreshing = ConcurrentHashMap.newKeySet();

    private record UnreadState(int count, long fetchedAt) {}

    public MailService(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    private @NotNull String table() {
        return plugin.storage().prefix() + "mail";
    }

    // ============ Отправка ============

    public @NotNull CompletableFuture<Boolean> sendAsync(@NotNull UUID recipient,
                                                         @NotNull UUID sender,
                                                         @NotNull String senderName,
                                                         @NotNull String message) {
        String q = "INSERT INTO " + table()
                + " (recipient, sender, sender_name, message, sent_at, is_read) "
                + "VALUES (?, ?, ?, ?, ?, FALSE)";
        long now = System.currentTimeMillis();

        return plugin.storage().updateAsync("Mail.send", sql -> sql.executeSQL(q, new Object[]{
                recipient.toString(),
                sender.toString(),
                senderName,
                message,
                now
        })).thenApply(ok -> {
            if (ok) adjustUnread(recipient, 1);
            return ok;
        });
    }

    // ============ Чтение ============

    /**
     * Последние {@code limit} писем получателя (свежие — первыми).
     * SQL {@code LIMIT} — БД возвращает только нужное количество строк.
     */
    public @NotNull CompletableFuture<List<MailEntry>> inboxAsync(@NotNull UUID recipient, int limit) {
        if (limit <= 0) return CompletableFuture.completedFuture(List.of());

        String table = table();
        return plugin.storage().queryAsync("Mail.inbox", List.<MailEntry>of(), sql -> {
            List<MailEntry> list = new ArrayList<>();
            try (SQLQuery query = sql.createQuery()
                    .inTable(table)
                    .addCondition("recipient", recipient.toString())
                    .orderBy("sent_at", false)
                    .setLimit(limit)
                    .build()
                    .execute()) {
                ResultSet rs = query.getResultSet();
                while (rs.next()) {
                    list.add(readEntry(rs));
                }
            }
            return List.copyOf(list);
        });
    }

    public @NotNull CompletableFuture<MailEntry> findAsync(@NotNull UUID recipient, long id) {
        String table = table();
        return plugin.storage().queryAsync("Mail.find", null, sql -> {
            try (SQLQuery query = sql.createQuery()
                    .inTable(table)
                    .addCondition("id", id)
                    .addCondition("recipient", recipient.toString())
                    .build()
                    .execute()) {
                ResultSet rs = query.getResultSet();
                return rs.next() ? readEntry(rs) : null;
            }
        });
    }

    /**
     * Неблокирующее количество непрочитанных (кэш + фоновое обновление).
     * Не выполняет запрос в БД в вызывающем потоке.
     */
    public int unreadCount(@NotNull UUID recipient) {
        UnreadState state = unread.get(recipient);
        if (state == null) {
            refreshUnread(recipient);
            return 0;
        }
        if (System.currentTimeMillis() - state.fetchedAt() > UNREAD_TTL_MS) {
            refreshUnread(recipient);
        }
        return state.count();
    }

    /** Точное количество непрочитанных (асинхронный запрос) + обновление кэша. */
    public @NotNull CompletableFuture<Integer> unreadCountAsync(@NotNull UUID recipient) {
        String table = table();
        return plugin.storage().queryAsync("Mail.unreadCount", 0, sql -> countUnread(sql, table, recipient))
                .thenApply(count -> {
                    int value = count == null ? 0 : count;
                    unread.put(recipient, new UnreadState(value, System.currentTimeMillis()));
                    return value;
                });
    }

    private void refreshUnread(@NotNull UUID recipient) {
        if (!plugin.storage().isAvailable()) return;
        if (!refreshing.add(recipient)) return;
        unreadCountAsync(recipient)
                .whenComplete((count, error) -> refreshing.remove(recipient));
    }

    private int countUnread(@NotNull SQLManager sql,
                            @NotNull String table,
                            @NotNull UUID recipient) throws Exception {
        try (SQLQuery query = sql.createQuery()
                .inTable(table)
                .addCondition("recipient", recipient.toString())
                .addCondition("is_read", false)
                .build()
                .execute()) {
            ResultSet rs = query.getResultSet();
            int count = 0;
            while (rs.next()) count++;
            return count;
        }
    }

    // ============ Изменение ============

    public @NotNull CompletableFuture<Boolean> markReadAsync(long id, @NotNull UUID recipient) {
        String q = "UPDATE " + table() + " SET is_read = TRUE WHERE id = ? AND recipient = ? AND is_read = FALSE";
        return plugin.storage().updateAsync("Mail.markRead", sql -> {
            Integer changed = sql.executeSQL(q, new Object[]{id, recipient.toString()});
            if (changed != null && changed > 0) {
                adjustUnread(recipient, -1);
            }
        });
    }

    public @NotNull CompletableFuture<Integer> clearReadAsync(@NotNull UUID recipient) {
        String q = "DELETE FROM " + table() + " WHERE recipient = ? AND is_read = TRUE";
        return plugin.storage().queryAsync("Mail.clearRead", -1, sql -> {
            Integer deleted = sql.executeSQL(q, new Object[]{recipient.toString()});
            return deleted == null ? 0 : deleted;
        });
    }

    // ============ Кэш ============

    /** Сбросить кэш непрочитанных для игрока (вызывается при выходе). */
    public void forget(@NotNull UUID recipient) {
        unread.remove(recipient);
        refreshing.remove(recipient);
    }

    private void adjustUnread(@NotNull UUID recipient, int delta) {
        unread.computeIfPresent(recipient, (k, st) ->
                new UnreadState(Math.max(0, st.count() + delta), st.fetchedAt()));
    }

    // ============ Внутреннее ============

    private @NotNull MailEntry readEntry(@NotNull ResultSet rs) throws Exception {
        return new MailEntry(
                rs.getLong("id"),
                UUID.fromString(rs.getString("sender")),
                rs.getString("sender_name"),
                rs.getString("message"),
                rs.getLong("sent_at"),
                rs.getBoolean("is_read")
        );
    }

    public record MailEntry(
            long id,
            @NotNull UUID senderUuid,
            @NotNull String senderName,
            @NotNull String message,
            long sentAt,
            boolean read
    ) {}
}
