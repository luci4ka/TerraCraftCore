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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.config.CommandKey;
import ru.terracraft.core.hook.PlaceholderHook;

/** Тесты PAPI-расширения (switch-диспетчер и кэш метрик). */
class PlaceholderHookTest {

  private ServerMock server;
  private TerraCorePlugin plugin;
  private PlayerMock player;
  private PlaceholderHook hook;

  @BeforeEach
  void setUp() {
    server = MockBukkit.mock();
    plugin = MockBukkit.load(TerraCorePlugin.class);
    player = server.addPlayer();
    hook = new PlaceholderHook(plugin);
  }

  @AfterEach
  void tearDown() {
    MockBukkit.unmock();
  }

  @Test
  void identifierAndMeta() {
    assertEquals("terracore", hook.getIdentifier());
    assertEquals(String.join(", ", plugin.getPluginMeta().getAuthors()), hook.getAuthor());
    assertEquals(plugin.getPluginMeta().getVersion(), hook.getVersion());
    assertTrue(hook.persist());
  }

  @Test
  void globalCounters_doNotRequirePlayer() {
    assertEquals("0", hook.onRequest(null, "god_count"));
    assertEquals("0", hook.onRequest(null, "vanished_count"));
    assertEquals("0", hook.onRequest(null, "fly_count"));
    assertEquals("", hook.onRequest(null, "vanished_list"));

    plugin.gods().enable(player);
    assertEquals("1", hook.onRequest(player, "GOD_COUNT"), "ключ приводится к нижнему регистру");
  }

  @Test
  void configKeys() {
    assertEquals(
        String.valueOf(plugin.config().get().enchant().maxLevel()),
        hook.onRequest(null, "enchant_max"));
    assertEquals(
        String.valueOf(plugin.config().get().give().maxAmount()), hook.onRequest(null, "give_max"));
    assertEquals(
        String.valueOf(plugin.config().get().near().defaultRadius()),
        hook.onRequest(null, "near_radius"));
  }

  @Test
  void playerStateKeys() {
    assertEquals("false", hook.onRequest(player, "god"));
    assertEquals("false", hook.onRequest(player, "fly"));
    assertEquals("false", hook.onRequest(player, "vanished"));

    plugin.gods().enable(player);
    plugin.fly().enable(player);
    plugin.vanish().enable(player);

    assertEquals("true", hook.onRequest(player, "god"));
    assertEquals("true", hook.onRequest(player, "fly"));
    assertEquals("true", hook.onRequest(player, "vanished"));
  }

  @Test
  void playerDataKeys() {
    assertNotNull(hook.onRequest(player, "world"));
    assertNotNull(hook.onRequest(player, "gamemode"));
    assertNotNull(hook.onRequest(player, "gamemode_id"));
    assertNotNull(hook.onRequest(player, "health"));
    assertNotNull(hook.onRequest(player, "health_percent"));
    assertNotNull(hook.onRequest(player, "level"));
    assertNotNull(hook.onRequest(player, "compass"));
    assertNotNull(hook.onRequest(player, "compass_sector"));
    assertNotNull(hook.onRequest(player, "world_time_name"));
    assertNotNull(hook.onRequest(player, "world_weather"));
    assertNotNull(hook.onRequest(player, "mail_unread"));
  }

  @Test
  void serverKeys_workWithoutPlayer() {
    assertNotNull(hook.onRequest(null, "gc_tps"));
    assertNotNull(hook.onRequest(null, "gc_tps_colored"));
    assertNotNull(hook.onRequest(null, "gc_memory_percent"));
    assertNotNull(hook.onRequest(null, "gc_memory_colored"));
    assertNotNull(hook.onRequest(null, "gc_chunks"));
    assertNotNull(hook.onRequest(null, "gc_entities"));
    assertNotNull(hook.onRequest(null, "gc_uptime"));
    assertNotNull(hook.onRequest(null, "gc_uptime_seconds"));
  }

  @Test
  void cooldownPlaceholders() {
    assertEquals("0", hook.onRequest(player, "cooldown_feed"));

    assertTrue(plugin.cooldowns().tryAcquire(player, CommandKey.FEED));
    plugin.cooldowns().commit(player, CommandKey.FEED);

    // Кулдаун /feed по умолчанию — 5 сек: remaining = ceil(left/1000) ∈ [1..6],
    // raw = remaining - 1. Два вызова идут в разное время, поэтому допускаем
    // расхождение в 1 на границе секунды.
    int remaining = Integer.parseInt(hook.onRequest(player, "cooldown_feed"));
    assertTrue(remaining >= 1 && remaining <= 6, "remaining=" + remaining);

    int raw = Integer.parseInt(hook.onRequest(player, "cooldown_feed_raw"));
    assertTrue(raw >= 0 && raw <= 5, "raw=" + raw);
    assertTrue(Math.abs((remaining - 1) - raw) <= 1, "remaining=" + remaining + ", raw=" + raw);

    assertNull(hook.onRequest(player, "cooldown_unknown_command"));
    assertNull(hook.onRequest(null, "cooldown_feed"));
  }

  @Test
  void unknownKey_returnsNull() {
    assertNull(hook.onRequest(player, "definitely_not_a_key"));
    assertNull(hook.onRequest(null, "god"), "ключ игрока без игрока → null");
  }
}
