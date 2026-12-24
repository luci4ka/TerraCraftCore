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

import module java.base;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.config.AdminToolsConfig;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

/**
 * Раз в 30 секунд проверяет, кто «завис» без движения/чата, и помечает AFK.
 *
 * <p>Если в конфиге задан {@code afk.kickAfterSeconds > 0}, игроки, пробывшие в AFK дольше этого
 * времени, кикаются (кроме имеющих {@code terracraft.core.afk.bypass}).
 *
 * <p><b>Folia:</b> таймер идёт в глобальном регионе, а проверка каждого игрока планируется в его
 * региональном потоке ({@link Tasks#forPlayer}).
 */
public class AfkTask {

  /** Период проверки (тики). */
  private static final long PERIOD_TICKS = 20L * 30;

  /** Право-исключение: не помечать AFK автоматически и не кикать за AFK. */
  public static final String PERM_BYPASS = "terracraft.core.afk.bypass";

  private final TerraCorePlugin plugin;
  private ScheduledTask task;

  public AfkTask(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void start() {
    stop();
    this.task = Tasks.timer(plugin, PERIOD_TICKS, PERIOD_TICKS, this::run);
  }

  public void stop() {
    Tasks.cancel(task);
    task = null;
  }

  private void run() {
    if (!plugin.isEnabled()) return;

    AdminToolsConfig.Afk cfg = plugin.config().get().afk();
    long timeoutMs = cfg.timeoutSeconds() * 1000L;
    long kickMs = cfg.kickAfterSeconds() * 1000L;
    if (timeoutMs <= 0) return;

    for (Player p : Bukkit.getOnlinePlayers()) {
      // На Folia — в потоке игрока; на Paper — сразу в главном
      Tasks.forPlayer(plugin, p, () -> checkPlayer(p, timeoutMs, kickMs));
    }
  }

  private void checkPlayer(@NotNull Player p, long timeoutMs, long kickMs) {
    if (!p.isOnline()) return;

    UUID id = p.getUniqueId();
    boolean bypass = p.hasPermission(PERM_BYPASS);
    long now = System.currentTimeMillis();

    if (!plugin.afk().isAfk(id)) {
      if (bypass) return;
      long last = plugin.afk().lastActivity(id);
      if (last <= 0) {
        plugin.afk().touch(p); // первый раз — инициализируем
        return;
      }
      if (now - last < timeoutMs) return;
      plugin.afk().set(p, true);
    }

    // Кик за слишком долгий AFK
    if (kickMs > 0 && !bypass) {
      long since = plugin.afk().afkSince(id);
      if (since > 0 && now - since >= kickMs) {
        p.kick(plugin.msg().component(p, LangKey.AFK_KICKED));
      }
    }
  }
}
