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

package ru.terracraft.core.command.impl;

import java.util.Locale;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;

/**
 * /suicide — убить себя.
 *
 * <p>Право: terracraft.core.suicide (default: op)
 *
 * <p>Не срабатывает в креативе/спектаторе и в god-режиме: урон там не проходит, поэтому сообщение
 * «успех» было бы ложью.
 */
public class SuicideCommand {

  public static final String PERM = "terracraft.core.suicide";

  private final TerraCorePlugin plugin;

  public SuicideCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("suicide")
        .aliases("die")
        .permission(PERM)
        .executesPlayer((player, args) -> {
          GameMode mode = player.getGameMode();
          if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) {
            plugin.msg().send(player, LangKey.SUICIDE_DENIED, "value", localizedMode(mode, player));
            return;
          }
          if (plugin.gods().isGod(player)) {
            // Локализованное имя godmode — вместо сырого "god"
            Object godName =
                plugin.lang().raw(player.locale(), LangKey.GOD_MODE_NAME) != null
                    ? plugin.lang().component(player.locale(), LangKey.GOD_MODE_NAME)
                    : "god";
            plugin.msg().send(player, LangKey.SUICIDE_DENIED, "value", godName);
            return;
          }

          plugin.msg().send(player, LangKey.SUICIDE_SUCCESS);
          player.setHealth(0);
          plugin.msg().logAction(player, "/suicide");
          plugin.stats().increment(player, "suicide");
        })
        .register();
  }

  /** GameMode → локализованное имя через GAMEMODE_NAME_*. */
  private @NotNull Object localizedMode(@NotNull GameMode mode, @NotNull Player player) {
    LangKey key =
        switch (mode) {
          case SURVIVAL -> LangKey.GAMEMODE_NAME_SURVIVAL;
          case CREATIVE -> LangKey.GAMEMODE_NAME_CREATIVE;
          case ADVENTURE -> LangKey.GAMEMODE_NAME_ADVENTURE;
          case SPECTATOR -> LangKey.GAMEMODE_NAME_SPECTATOR;
        };
    if (plugin.lang().raw(player.locale(), key) == null) {
      return mode.name().toLowerCase(Locale.ROOT);
    }
    return plugin.lang().component(player.locale(), key);
  }
}
