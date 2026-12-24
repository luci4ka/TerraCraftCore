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

import org.bukkit.GameMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import ru.terracraft.core.TerraCorePlugin;

/**
 * Тесты нативного Brigadier-каркаса команд: регистрация через {@code LifecycleEvents.COMMANDS},
 * слияние одинаковых корней, алиасы, права и выполнение.
 */
class NativeCommandsTest {

  private ServerMock server;
  private TerraCorePlugin plugin;
  private PlayerMock player;

  @BeforeEach
  void setUp() {
    server = MockBukkit.mock();
    plugin = MockBukkit.load(TerraCorePlugin.class);
    player = server.addPlayer();
    // MockBukkit исполняет LifecycleEvents.COMMANDS лениво — при первом dispatch
    server.dispatchCommand(server.getConsoleSender(), "terracore info");
  }

  @AfterEach
  void tearDown() {
    MockBukkit.unmock();
  }

  private boolean dispatch(String command) {
    return server.dispatchCommand(player, command);
  }

  private void grant(String... permissions) {
    var attachment = player.addAttachment(plugin);
    for (String p : permissions) {
      attachment.setPermission(p, true);
    }
  }

  @Test
  void commandsRegisteredThroughLifecycle() {
    assertTrue(
        plugin.hasCommands(), "команды должны зарегистрироваться через LifecycleEvents.COMMANDS");
  }

  @Test
  void withoutPermission_commandDoesNothing() {
    dispatch("god");
    assertFalse(
        plugin.gods().isGod(player), "без права terracraft.core.god команда не должна выполняться");
  }

  @Test
  void god_togglesWithPermission() {
    grant("terracraft.core.god");

    assertTrue(dispatch("god"));
    assertTrue(plugin.gods().isGod(player));

    assertTrue(dispatch("god"));
    assertFalse(plugin.gods().isGod(player));
  }

  @Test
  void gamemode_commandWithArgument() {
    grant("terracraft.core.gamemode");

    assertTrue(dispatch("gamemode creative"));
    assertEquals(GameMode.CREATIVE, player.getGameMode());

    assertTrue(dispatch("gm survival"), "алиас gm должен работать");
    assertEquals(GameMode.SURVIVAL, player.getGameMode());
  }

  @Test
  void vanish_andHeal_differentRegistrationsMergedIntoOneRoot() {
    grant("terracraft.core.vanish", "terracraft.core.heal");

    assertTrue(dispatch("vanish"));
    assertTrue(plugin.vanish().isVanished(player));
    assertTrue(dispatch("vanish"));
    assertFalse(plugin.vanish().isVanished(player));

    // /heal — отдельная регистрация того же корня (self)
    assertTrue(dispatch("heal"));
  }

  @Test
  void subcommandsAndAliases_terracore() {
    grant("terracraft.core.use", "terracraft.core.info");
    assertTrue(dispatch("terracore info"));
    assertTrue(dispatch("tc info"), "алиас tc должен работать");
  }

  @Test
  void playerOnlyCommand_fromConsole() {
    // Консоль имеет все права, но god — только для игроков
    boolean result = server.dispatchCommand(server.getConsoleSender(), "god");
    assertFalse(plugin.gods().isGod(player));
    assertTrue(result, "команда найдена и обработана (отправлено сообщение player-only)");
  }

  @Test
  void subcommandRequiresRootPermissionToo() {
    while (player.nextMessage() != null) {
      /* очистить очередь сообщений */
    }

    grant("terracraft.core.lang"); // только право подкоманды
    dispatch("tc lang");
    String denied = player.nextMessage();
    assertNotNull(denied);
    assertTrue(
        denied.contains("Unknown command"),
        "без terracraft.core.use подкоманда недоступна, ответ: " + denied);

    while (player.nextMessage() != null) {
      /* drain */
    }

    grant("terracraft.core.use"); // + право корня
    dispatch("tc lang");
    String answered = player.nextMessage();
    assertNotNull(answered, "с обоими правами подкоманда отвечает");
    assertFalse(answered.contains("Unknown command"));
  }

  @Test
  void unknownCommand_returnsFalse() {
    assertFalse(dispatch("definitely_not_a_command"));
  }
}
