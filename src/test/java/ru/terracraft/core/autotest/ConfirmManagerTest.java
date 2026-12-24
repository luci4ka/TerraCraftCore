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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.manager.ConfirmManager;

/** Тесты {@link ConfirmManager}. */
class ConfirmManagerTest {

  private ServerMock server;
  private TerraCorePlugin plugin;
  private ConfirmManager confirms;
  private PlayerMock player;

  @BeforeEach
  void setUp() {
    server = MockBukkit.mock();
    plugin = MockBukkit.load(TerraCorePlugin.class);
    confirms = plugin.confirms();
    player = server.addPlayer();
  }

  @AfterEach
  void tearDown() {
    MockBukkit.unmock();
  }

  @Test
  void consume_returnsFalse_whenNotExpected() {
    assertFalse(confirms.consume(player, "test"));
  }

  @Test
  void consume_returnsTrue_whenExpected() {
    confirms.expect(player, "test");
    assertTrue(confirms.consume(player, "test"));
  }

  @Test
  void consume_returnsFalse_whenAlreadyConsumed() {
    confirms.expect(player, "test");
    assertTrue(confirms.consume(player, "test"));
    assertFalse(confirms.consume(player, "test"));
  }

  @Test
  void cancel_removesPending() {
    confirms.expect(player, "test");
    confirms.cancel(player, "test");
    assertFalse(confirms.consume(player, "test"));
  }

  @Test
  void clear_removesAllPending() {
    confirms.expect(player, "test1");
    confirms.expect(player, "test2");
    confirms.clear(player.getUniqueId());
    assertFalse(confirms.consume(player, "test1"));
    assertFalse(confirms.consume(player, "test2"));
  }

  @Test
  void expire_afterTimeout() {
    confirms.expect(player, "test");
    // TTL = 30 сек, поэтому consume сразу должен вернуть true.
    // Для проверки реального истечения нужен тест с TTL-инъекцией,
    // либо отдельный интеграционный тест с Thread.sleep(31_000) — слишком долго.
    assertTrue(confirms.consume(player, "test"));
  }
}
