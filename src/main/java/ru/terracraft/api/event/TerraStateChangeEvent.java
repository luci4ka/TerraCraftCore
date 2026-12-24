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

package ru.terracraft.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Базовое событие смены состояния игрока в TerraCore.
 *
 * <p><b>Не является cancellable:</b> событие вызывается <b>после</b> изменения состояния — отменить
 * действие нельзя.
 *
 * <p>Не вызывайте вручную — события генерируются менеджерами ({@code GodManager}, {@code
 * FlyManager}, {@code VanishManager}, {@code AfkManager}) при изменении состояния.
 *
 * <p>Подписка:
 *
 * <pre>{@code
 * @EventHandler
 * public void onGod(TerraGodChangeEvent e) {
 *     if (e.getNewState()) { ... }
 * }
 * }</pre>
 */
public abstract class TerraStateChangeEvent extends Event {

  private static final HandlerList HANDLERS = new HandlerList();

  private final Player player;
  private final boolean newState;

  protected TerraStateChangeEvent(@NotNull Player player, boolean newState) {
    this.player = player;
    this.newState = newState;
  }

  public @NotNull Player getPlayer() {
    return player;
  }

  /** Новое состояние (true = включено). */
  public boolean getNewState() {
    return newState;
  }

  @Override
  public @NotNull HandlerList getHandlers() {
    return HANDLERS;
  }

  public static @NotNull HandlerList getHandlerList() {
    return HANDLERS;
  }
}
