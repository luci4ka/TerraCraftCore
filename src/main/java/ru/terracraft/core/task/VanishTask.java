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

package ru.terracraft.core.task;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.util.Tasks;

/**
 * Переприменяет видимость vanished-игроков с периодом из config.yml.
 *
 * <p>Защита от:
 *
 * <ul>
 *   <li>смены прав в LuckPerms без релога;
 *   <li>багов Bukkit при смене мира/респавне.
 * </ul>
 *
 * <p>Повторный {@link #start()} безопасен — предыдущая задача отменяется.
 */
public class VanishTask {

  private final TerraCorePlugin plugin;

  /** Стек-трейс печатается только при первой ошибке — чтобы не спамить лог. */
  private volatile boolean firstError = true;

  private ScheduledTask task;

  public VanishTask(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  private void run() {
    if (!plugin.isEnabled()) return;
    if (plugin.vanish().size() == 0) return;

    try {
      plugin.vanish().reapplyAll();
    } catch (Exception e) {
      plugin.getLogger().warning("Ошибка VanishTask: " + e.getMessage());
      if (firstError) {
        firstError = false;
        e.printStackTrace();
      }
    }
  }

  /** Запустить задачу с периодом из config.yml. Если период ≤ 0 — задача не запускается. */
  public void start() {
    int period = plugin.config().get().vanish().reapplyPeriodTicks();
    if (period <= 0) {
      plugin.getLogger().info("VanishTask disabled (vanish.reapplyPeriodTicks = 0).");
      return;
    }

    stop();
    this.task = Tasks.timer(plugin, period, period, this::run);
  }

  /** Остановить задачу. */
  public void stop() {
    Tasks.cancel(task);
    task = null;
  }
}
