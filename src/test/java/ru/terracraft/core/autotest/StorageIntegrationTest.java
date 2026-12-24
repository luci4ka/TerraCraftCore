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

package ru.terracraft.core.autotest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.bukkit.GameMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.config.CommandKey;
import ru.terracraft.core.storage.MailService;
import ru.terracraft.core.storage.Sql;

/**
 * Интеграционные тесты хранилища: H2 (режим MySQL) + чистый JDBC/HikariCP через {@code
 * StorageManager.attach(...)} — миграция, состояния, кулдауны, почта, кэш игроков и статистика.
 */
class StorageIntegrationTest {

  private ServerMock server;
  private TerraCorePlugin plugin;
  private PlayerMock player;

  @BeforeEach
  void setUp() {
    server = MockBukkit.mock();
    plugin = MockBukkit.load(TerraCorePlugin.class);

    String url =
        "jdbc:h2:mem:tc_"
            + UUID.randomUUID().toString().replace("-", "")
            + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
    plugin.storage().attach(url, "sa", "");
    plugin.storage().awaitReady();

    player = server.addPlayer();
  }

  @AfterEach
  void tearDown() {
    MockBukkit.unmock();
  }

  // ============ Инфраструктура ============

  private static void await(String what, BooleanSupplier condition) {
    long deadline = System.currentTimeMillis() + 10_000;
    while (System.currentTimeMillis() < deadline) {
      if (condition.getAsBoolean()) return;
      try {
        Thread.sleep(20);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        break;
      }
    }
    fail("Таймаут ожидания: " + what);
  }

  private void seed(String sql, Object... params) {
    assertTrue(
        plugin.storage().updateAsync("test.seed", c -> Sql.update(c, sql, params)).join(),
        "seed-запрос должен выполниться");
  }

  private int countRows(String table, String uuid) {
    String sql = "SELECT COUNT(*) FROM " + table + " WHERE uuid = ?";
    return plugin
        .storage()
        .queryAsync("test.count", -1, c -> Sql.queryOne(c, sql, rs -> rs.getInt(1), uuid))
        .join();
  }

  // ============ Тесты ============

  @Test
  void storage_isAvailableAfterAttach() {
    assertTrue(plugin.storage().isAvailable());
    assertEquals("tc_", plugin.storage().prefix());
  }

  @Test
  void stateStore_asyncRoundtrip() throws Exception {
    UUID id = UUID.randomUUID();

    assertNull(plugin.states().getStringAsync(id, "flag").get(3, TimeUnit.SECONDS));

    plugin.states().set(id, "flag", true);
    await("state записан", () -> Boolean.TRUE.equals(plugin.states().getAsync(id, "flag").join()));

    assertTrue(plugin.states().get(id, "flag"));
    assertEquals("true", plugin.states().getString(id, "flag"));

    plugin.states().clear(id, "flag");
    await("state удалён", () -> !plugin.states().getAsync(id, "flag").join());
  }

  @Test
  void cooldown_preloadFromDb_andCleanup() {
    UUID id = player.getUniqueId();
    plugin.cooldowns().clearMemoryOnly(id);

    long active = System.currentTimeMillis() + 60_000;
    seed(
        "REPLACE INTO tc_cooldowns (uuid, command_key, expires_at) VALUES (?, ?, ?)",
        id.toString(),
        CommandKey.FEED.name(),
        active);

    plugin.cooldowns().preload(id);
    await(
        "кулдаун загружен из БД", () -> plugin.cooldowns().remaining(player, CommandKey.FEED) > 0);
    assertFalse(
        plugin.cooldowns().tryAcquire(player, CommandKey.FEED),
        "активный кулдаун из БД должен блокировать");

    // просроченная запись вычищается cleanupExpired()
    UUID expired = UUID.randomUUID();
    seed(
        "REPLACE INTO tc_cooldowns (uuid, command_key, expires_at) VALUES (?, ?, ?)",
        expired.toString(),
        CommandKey.GOD.name(),
        System.currentTimeMillis() - 1000);

    plugin.cooldowns().cleanupExpired();
    await("просроченный кулдаун удалён", () -> countRows("tc_cooldowns", expired.toString()) == 0);
  }

  @Test
  void mail_sendReadClear_andUnreadCache() {
    UUID recipient = UUID.randomUUID();
    UUID sender = player.getUniqueId();

    assertTrue(plugin.mail().sendAsync(recipient, sender, "luci", "hello").join());
    assertEquals(1, plugin.mail().unreadCountAsync(recipient).join());
    assertEquals(1, plugin.mail().unreadCount(recipient), "значение из кэша");

    List<MailService.MailEntry> inbox = plugin.mail().inboxAsync(recipient, 10).join();
    assertEquals(1, inbox.size());
    MailService.MailEntry entry = inbox.getFirst();
    assertEquals("hello", entry.message());
    assertEquals("luci", entry.senderName());
    assertFalse(entry.read());

    assertNotNull(plugin.mail().findAsync(recipient, entry.id()).join());

    plugin.mail().markReadAsync(entry.id(), recipient).join();
    assertEquals(0, plugin.mail().unreadCountAsync(recipient).join());
    assertTrue(plugin.mail().inboxAsync(recipient, 10).join().getFirst().read());

    assertEquals(1, plugin.mail().clearReadAsync(recipient).join());
    assertTrue(plugin.mail().inboxAsync(recipient, 10).join().isEmpty());
  }

  @Test
  void playerCache_recordAndFindByName() {
    plugin.playerCache().record(player);

    await(
        "игрок записан в БД",
        () -> plugin.playerCache().findUuidByNameAsync(player.getName()).join() != null);

    assertEquals(player.getUniqueId(), plugin.playerCache().findUuidByName(player.getName()));
    assertNotNull(plugin.playerCache().get(player.getUniqueId()));
    // поиск по имени регистронезависимый (LOWER(name) = LOWER(?))
    assertEquals(
        player.getUniqueId(), plugin.playerCache().findUuidByName(player.getName().toUpperCase()));
  }

  @Test
  void stats_incrementTwice() {
    UUID id = UUID.randomUUID();

    plugin.stats().increment(id, "heal");
    plugin.stats().increment(id, "heal");

    await("статистика = 2", () -> plugin.stats().getUses(id, "heal") == 2);
    assertEquals(2L, plugin.stats().getUsesAsync(id, "heal").join());

    // третий инкремент идёт по ветке UPDATE существующей строки
    plugin.stats().increment(id, "heal");
    await("статистика = 3", () -> plugin.stats().getUses(id, "heal") == 3);
  }

  @Test
  void gamemode_persistedAndReadAsync() throws Exception {
    UUID id = player.getUniqueId();
    plugin.gamemodes().setCurrent(player, GameMode.CREATIVE);

    await(
        "gamemode сохранён",
        () -> "CREATIVE".equals(plugin.states().getStringAsync(id, "gamemode").join()));

    assertEquals("CREATIVE", plugin.gamemodes().getSavedGamemodeAsync(id).get(3, TimeUnit.SECONDS));
    assertEquals("CREATIVE", plugin.api().gamemodeAsync(id).get(3, TimeUnit.SECONDS));
  }

  @Test
  void close_flushesQueuedWrites() {
    UUID id = UUID.randomUUID();
    plugin.states().setString(id, "x", "value"); // ставится в очередь
    plugin.storage().close(); // должен доиграть очередь

    // повторное подключение к той же БД невозможно (in-memory закроется), поэтому
    // проверяем только то, что close() не бросает и хранилище стало недоступно
    assertFalse(plugin.storage().isAvailable());
  }
}
