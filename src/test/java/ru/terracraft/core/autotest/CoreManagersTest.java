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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.config.CommandKey;

/** Базовые тесты менеджеров состояний и кулдаунов (без БД — storage disabled). */
class CoreManagersTest {

  private ServerMock server;
  private TerraCorePlugin plugin;
  private PlayerMock player;

  @BeforeEach
  void setUp() {
    server = MockBukkit.mock();
    plugin = MockBukkit.load(TerraCorePlugin.class);
    player = server.addPlayer();
  }

  @AfterEach
  void tearDown() {
    MockBukkit.unmock();
  }

  // ============ God ============

  @Test
  void god_enableDisable() {
    assertTrue(plugin.gods().enable(player));
    assertTrue(plugin.gods().isGod(player));
    assertFalse(plugin.gods().enable(player), "повторное включение — no-op");
    assertTrue(plugin.gods().disable(player));
    assertFalse(plugin.gods().isGod(player));
  }

  @Test
  void god_applyRestored() {
    plugin.gods().applyRestored(player.getUniqueId(), true);
    assertTrue(plugin.gods().isGod(player.getUniqueId()));
    plugin.gods().applyRestored(player.getUniqueId(), false);
    assertTrue(plugin.gods().isGod(player.getUniqueId()));
  }

  // ============ Fly ============

  @Test
  void fly_enableDisable() {
    assertTrue(plugin.fly().enable(player));
    assertTrue(plugin.fly().isFlying(player.getUniqueId()));
    assertTrue(player.getAllowFlight());

    assertTrue(plugin.fly().disable(player));
    assertFalse(plugin.fly().isFlying(player.getUniqueId()));
  }

  // ============ Vanish ============

  @Test
  void vanish_toggle() {
    assertTrue(plugin.vanish().toggle(player), "первый вызов включает vanish");
    assertTrue(plugin.vanish().isVanished(player));
    assertEquals(1, plugin.vanish().size());

    assertFalse(plugin.vanish().toggle(player), "второй вызов выключает vanish");
    assertFalse(plugin.vanish().isVanished(player));
    assertEquals(0, plugin.vanish().size());
  }

  @Test
  void vanish_applyRestored() {
    plugin.vanish().applyRestored(player, true);
    assertTrue(plugin.vanish().isVanished(player.getUniqueId()));
  }

  // ============ Gamemode ============

  @Test
  void gamemode_applyRestoredAndSaved() {
    assertEquals(
        org.bukkit.GameMode.CREATIVE, plugin.gamemodes().applyRestored(player, "CREATIVE"));
    assertEquals("CREATIVE", plugin.gamemodes().getSavedGamemode(player.getUniqueId()));
    assertEquals(null, plugin.gamemodes().applyRestored(player, "NOT_A_MODE"));
  }

  @Test
  void gamemode_rememberAndPopPrevious() {
    player.setGameMode(org.bukkit.GameMode.SURVIVAL);
    plugin.gamemodes().remember(player, org.bukkit.GameMode.SURVIVAL);
    assertEquals(org.bukkit.GameMode.SURVIVAL, plugin.gamemodes().popPrevious(player));
    assertEquals(null, plugin.gamemodes().getPrevious(player));
  }

  // ============ AFK ============

  @Test
  void afk_setTouchToggle() {
    assertFalse(plugin.afk().isAfk(player.getUniqueId()));
    plugin.afk().set(player, true);
    assertTrue(plugin.afk().isAfk(player.getUniqueId()));

    plugin.afk().touch(player);
    assertFalse(plugin.afk().isAfk(player.getUniqueId()));
    assertTrue(plugin.afk().lastActivity(player.getUniqueId()) > 0);
  }

  // ============ Cooldowns (память, без БД) ============

  @Test
  void cooldown_tryAcquireCommitBlocksSecondUse() {
    // feed: 5 секунд в дефолтном конфиге
    assertTrue(plugin.cooldowns().tryAcquire(player, CommandKey.FEED));
    plugin.cooldowns().commit(player, CommandKey.FEED);

    assertFalse(
        plugin.cooldowns().tryAcquire(player, CommandKey.FEED),
        "второй вызов внутри кулдауна должен блокироваться");
    assertTrue(plugin.cooldowns().remaining(player, CommandKey.FEED) > 0);
  }

  @Test
  void cooldown_rollbackRemovesPending() {
    assertTrue(plugin.cooldowns().tryAcquire(player, CommandKey.REPAIR));
    plugin.cooldowns().rollback(player, CommandKey.REPAIR);
    assertTrue(plugin.cooldowns().tryAcquire(player, CommandKey.REPAIR));
    assertEquals(0, plugin.cooldowns().remaining(player, CommandKey.REPAIR));
  }

  @Test
  void cooldown_zeroSeconds_isAlwaysAllowed() {
    CommandKey free = CommandKey.GOD; // 0 секунд по умолчанию
    assertTrue(plugin.cooldowns().tryAcquire(player, free));
    plugin.cooldowns().commit(player, free);
    assertTrue(plugin.cooldowns().tryAcquire(player, free));
  }

  // ============ Mail (кэш, без БД) ============

  @Test
  void mail_unreadCount_isNonBlockingWithoutStorage() {
    plugin.storage().close(); // имитируем недоступное хранилище

    UUID id = player.getUniqueId();
    assertEquals(0, plugin.mail().unreadCount(id));
    assertEquals(0, plugin.mail().unreadCountAsync(id).join());
    assertFalse(plugin.mail().sendAsync(id, id, "x", "msg").join());
  }

  // ============ Storage / API ============

  @Test
  void storage_unavailableAfterClose() {
    plugin.storage().close();

    assertFalse(plugin.storage().isAvailable());
    assertEquals("tc_", plugin.storage().prefix());
    assertNotNull(plugin.api());
  }
}
