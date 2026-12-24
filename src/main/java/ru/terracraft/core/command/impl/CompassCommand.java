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

import module java.base;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.config.AdminToolsConfig;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

/**
 * /compass — показывает направление в BossBar. Повторный вызов — выключает.
 *
 * <p>Стиль: {@code N · · · ● · · · E · · · S · · · W}, где {@code ●} стоит над текущим
 * направлением.
 *
 * <p>Настройки — в {@code config.yml}, раздел {@code compass}.
 */
public class CompassCommand {

  public static final String PERM = "terracraft.core.compass";

  private static final MiniMessage MM = MiniMessage.miniMessage();

  private static final String[] MARKS = {"N", "E", "S", "W"};
  private static final String[] COLORS = {"<red>", "<gold>", "<green>", "<aqua>"};
  private static final LangKey[] KEYS = {
    LangKey.DIRECTION_NORTH, LangKey.DIRECTION_EAST, LangKey.DIRECTION_SOUTH, LangKey.DIRECTION_WEST
  };

  private final TerraCorePlugin plugin;
  private final Map<UUID, CompassSession> sessions = new ConcurrentHashMap<>();

  public CompassCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("compass")
        .permission(PERM)
        .executesPlayer((player, args) -> {
          CompassSession existing = sessions.remove(player.getUniqueId());
          if (existing != null) {
            existing.stop(player);
            return;
          }
          CompassSession session = new CompassSession(player);
          sessions.put(player.getUniqueId(), session);
          session.start();
        })
        .register();
  }

  /** Остановить все активные сессии (вызывается при выключении/reload плагина). */
  public void shutdown() {
    for (UUID id : List.copyOf(sessions.keySet())) {
      CompassSession session = sessions.remove(id);
      if (session != null) session.stop();
    }
  }

  // ============ Внутреннее ============

  private final class CompassSession {
    private final Player player;
    private BossBar bar;
    private ScheduledTask updateTask;
    private ScheduledTask endTask;

    CompassSession(Player player) {
      this.player = player;
    }

    void start() {
      AdminToolsConfig.Compass cfg = plugin.config().get().compass();

      BossBar.Color color = parseColor(cfg.color());
      BossBar.Overlay overlay = parseOverlay(cfg.overlay());

      this.bar = BossBar.bossBar(render(), 1.0f, color, overlay);
      player.showBossBar(bar);

      // Задача привязана к игроку (EntityScheduler): отменяется сама при выходе
      this.updateTask =
          Tasks.playerTimer(
              plugin,
              player,
              1L,
              Math.max(1, cfg.updatePeriodTicks()),
              _ -> bar.name(render()),
              () -> sessions.remove(player.getUniqueId()));

      // durationSeconds = 0 → бесконечно (без endTask)
      if (cfg.durationSeconds() > 0) {
        this.endTask =
            Tasks.later(
                plugin,
                cfg.durationSeconds() * 20L,
                () -> Tasks.forPlayer(plugin, player, () -> stop(player)));
      }
    }

    void stop(@NotNull Player p) {
      Tasks.cancel(updateTask);
      Tasks.cancel(endTask);
      updateTask = null;
      endTask = null;
      BossBar toHide = bar;
      bar = null;
      if (toHide != null) {
        // hideBossBar — в потоке игрока (Folia-safe)
        Tasks.forPlayer(plugin, p, () -> p.hideBossBar(toHide));
      }
      sessions.remove(p.getUniqueId());
    }

    void stop() {
      stop(player);
    }

    private @NotNull Component render() {
      float yaw = player.getLocation().getYaw();
      yaw = (yaw % 360 + 360) % 360;

      int sector;
      if (yaw < 45 || yaw >= 315) sector = 2; // S
      else if (yaw < 135) sector = 3; // W
      else if (yaw < 225) sector = 0; // N
      else sector = 1; // E

      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < 4; i++) {
        if (i == sector) {
          sb.append(COLORS[i])
              .append("<bold>")
              .append(MARKS[i])
              .append("</bold>")
              .append("</")
              .append(COLORS[i].substring(1));
        } else {
          sb.append("<gray>").append(MARKS[i]).append("</gray>");
        }

        if (i < 3) {
          sb.append(" <dark_gray>·</dark_gray>");
          if (i == sector) {
            sb.append(" <white>●</white>");
          } else {
            sb.append(" <dark_gray>·</dark_gray>");
          }
          sb.append(" <dark_gray>·</dark_gray> ");
        }
      }

      LangKey key = KEYS[sector];
      String localized = plugin.lang().raw(player.locale(), key);
      if (localized == null) localized = MARKS[sector];

      sb.append(" <dark_gray>—</dark_gray> <yellow>").append(localized).append("</yellow>");

      return MM.deserialize(sb.toString());
    }
  }

  // ============ Парсеры ============

  private static @NotNull BossBar.Color parseColor(@NotNull String raw) {
    try {
      return BossBar.Color.valueOf(raw.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return BossBar.Color.BLUE;
    }
  }

  private static @NotNull BossBar.Overlay parseOverlay(@NotNull String raw) {
    try {
      return BossBar.Overlay.valueOf(raw.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return BossBar.Overlay.PROGRESS;
    }
  }
}
