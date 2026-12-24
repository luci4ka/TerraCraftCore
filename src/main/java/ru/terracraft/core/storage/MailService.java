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
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;

/**
 * Внутренняя почта (offline-сообщения между игроками).
 *
 * <p><b>Потоки:</b> все обращения к БД асинхронные (пул хранилища). {@link #unreadCount(UUID)} —
 * неблокирующий: отдаёт значение из кэша и при необходимости запускает фоновое обновление
 * (используется в PAPI, где плейсхолдеры запрашиваются очень часто).
 *
 * <p>Graceful skip: если хранилище недоступно — методы тихо возвращают {@code null}/{@code
 * 0}/пустой список.
 */
public class MailService {

  /** Максимальная длина сообщения (символов). */
  public static final int MAX_LENGTH = 512;

  /** Свежесть кэша unread до фонового обновления. */
  private static final long UNREAD_TTL_MS = 5_000;

  private static final String SELECT_ENTRY =
      "SELECT id, sender, sender_name, message, sent_at, is_read FROM ";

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

  public @NotNull CompletableFuture<Boolean> sendAsync(
      @NotNull UUID recipient,
      @NotNull UUID sender,
      @NotNull String senderName,
      @NotNull String message) {
    String q =
        "INSERT INTO "
            + table()
            + " (recipient, sender, sender_name, message, sent_at, is_read) "
            + "VALUES (?, ?, ?, ?, ?, FALSE)";
    long now = System.currentTimeMillis();

    return plugin
        .storage()
        .updateAsync(
            "Mail.send",
            c ->
                Sql.update(c, q, recipient.toString(), sender.toString(), senderName, message, now))
        .thenApply(ok -> {
          if (ok) adjustUnread(recipient, 1);
          return ok;
        });
  }

  // ============ Чтение ============

  /**
   * Последние {@code limit} писем получателя (свежие — первыми). SQL {@code LIMIT} — БД возвращает
   * только нужное количество строк.
   */
  public @NotNull CompletableFuture<List<MailEntry>> inboxAsync(
      @NotNull UUID recipient, int limit) {
    if (limit <= 0) return CompletableFuture.completedFuture(List.of());

    String q = SELECT_ENTRY + table() + " WHERE recipient = ? ORDER BY sent_at DESC LIMIT ?";
    return plugin
        .storage()
        .queryAsync(
            "Mail.inbox",
            List.<MailEntry>of(),
            c -> Sql.queryList(c, q, this::readEntry, recipient.toString(), limit));
  }

  public @NotNull CompletableFuture<MailEntry> findAsync(@NotNull UUID recipient, long id) {
    String q = SELECT_ENTRY + table() + " WHERE id = ? AND recipient = ?";
    return plugin
        .storage()
        .queryAsync(
            "Mail.find", null, c -> Sql.queryOne(c, q, this::readEntry, id, recipient.toString()));
  }

  /**
   * Неблокирующее количество непрочитанных (кэш + фоновое обновление). Не выполняет запрос в БД в
   * вызывающем потоке.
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
    String q = "SELECT COUNT(*) FROM " + table() + " WHERE recipient = ? AND is_read = FALSE";
    return plugin
        .storage()
        .queryAsync(
            "Mail.unreadCount",
            0,
            c -> Sql.queryOne(c, q, rs -> rs.getInt(1), recipient.toString()))
        .thenApply(count -> {
          int value = count == null ? 0 : count;
          unread.put(recipient, new UnreadState(value, System.currentTimeMillis()));
          return value;
        });
  }

  private void refreshUnread(@NotNull UUID recipient) {
    if (!plugin.storage().isAvailable()) return;
    if (!refreshing.add(recipient)) return;
    unreadCountAsync(recipient).whenComplete((count, error) -> refreshing.remove(recipient));
  }

  // ============ Изменение ============

  public @NotNull CompletableFuture<Boolean> markReadAsync(long id, @NotNull UUID recipient) {
    String q =
        "UPDATE "
            + table()
            + " SET is_read = TRUE WHERE id = ? AND recipient = ? AND is_read = FALSE";
    return plugin
        .storage()
        .<Integer>queryAsync("Mail.markRead", 0, c -> Sql.update(c, q, id, recipient.toString()))
        .thenApply(changed -> {
          if (changed != null && changed > 0) adjustUnread(recipient, -1);
          return changed != null && changed > 0;
        });
  }

  public @NotNull CompletableFuture<Integer> clearReadAsync(@NotNull UUID recipient) {
    String q = "DELETE FROM " + table() + " WHERE recipient = ? AND is_read = TRUE";
    return plugin
        .storage()
        .queryAsync("Mail.clearRead", -1, c -> Sql.update(c, q, recipient.toString()));
  }

  // ============ Кэш ============

  /** Сбросить кэш непрочитанных для игрока (вызывается при выходе). */
  public void forget(@NotNull UUID recipient) {
    unread.remove(recipient);
    refreshing.remove(recipient);
  }

  private void adjustUnread(@NotNull UUID recipient, int delta) {
    unread.computeIfPresent(
        recipient, (k, st) -> new UnreadState(Math.max(0, st.count() + delta), st.fetchedAt()));
  }

  // ============ Внутреннее ============

  private MailEntry readEntry(@NotNull ResultSet rs) throws SQLException {
    return new MailEntry(
        rs.getLong("id"),
        UUID.fromString(rs.getString("sender")),
        rs.getString("sender_name"),
        rs.getString("message"),
        rs.getLong("sent_at"),
        rs.getBoolean("is_read"));
  }

  public record MailEntry(
      long id,
      @NotNull UUID senderUuid,
      @NotNull String senderName,
      @NotNull String message,
      long sentAt,
      boolean read) {}
}
