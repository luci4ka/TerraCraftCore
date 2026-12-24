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

package ru.terracraft.core.listener;

import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.impl.FlyCommand;
import ru.terracraft.core.command.impl.GodCommand;
import ru.terracraft.core.util.Tasks;

/**
 * Очистка состояния игрока при выходе.
 *
 * <p>Правила сохранения:
 *
 * <ul>
 *   <li>god — сохраняется в БД, если есть {@code terracraft.core.god} (восстанавливается в {@link
 *       PlayerJoinListener}).
 *   <li>fly — сохраняется в БД, если есть {@code terracraft.core.fly}.
 *   <li>gamemode.current — сохраняется в БД всегда (восстанавливается в {@link
 *       PlayerJoinListener}).
 *   <li>vanish — сохраняется в БД (режим «vanish навсегда»), восстанавливается в {@link
 *       PlayerJoinListener#onJoin}.
 *   <li>Кулдауны — сохраняются в БД (не сбрасываются на quit).
 *   <li>Статистика — пишется в БД при использовании команд.
 *   <li>Офлайн-кэш — записывается при quit ({@link
 *       ru.terracraft.core.storage.PlayerCacheService#record}).
 * </ul>
 *
 * <p>Всегда сбрасываются:
 *
 * <ul>
 *   <li>gamemode.previous (для /gm back);
 *   <li>подтверждения (ConfirmManager);
 *   <li>in-memory кэш кулдаунов и vanish (в БД остаётся).
 * </ul>
 */
public class PlayerQuitListener implements Listener {

  private final TerraCorePlugin plugin;

  public PlayerQuitListener(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onQuit(@NotNull PlayerQuitEvent event) {
    Player player = event.getPlayer();
    UUID id = player.getUniqueId();

    // ==== Части, которым нужен доступ к сущности игрока (позиция, полёт) ====
    // На Folia — в потоке игрока (если событие пришло из другого потока),
    // на Paper — сразу в главном.
    Tasks.forPlayerOrNow(
        plugin,
        player,
        () -> {
          // Офлайн-кэш (seen/whois) — снимок состояния сейчас, запись в БД в фоне
          plugin.playerCache().record(player);

          // Fly
          if (plugin.fly().isFlying(id)) {
            boolean keepFly = player.hasPermission(FlyCommand.PERM_SELF);
            if (!keepFly) {
              plugin.fly().disable(player); // снимает и флаг в БД
            } else {
              plugin.fly().clearMemoryOnly(id); // чистим память, БД остаётся
            }
          }
        });

    // ==== God ====
    if (plugin.gods().isGod(player)) {
      if (!player.hasPermission(GodCommand.PERM_SELF)) {
        plugin.gods().clear(id); // снимает и флаг в БД
      } else {
        plugin.gods().clearMemoryOnly(id); // ← фикс: чистим память
      }
    }

    // ==== Vanish — снимаем видимость, но НЕ трогаем БД ====
    // Игрок выходит из игры «скрытым», при следующем входе состояние вернётся из БД.
    if (plugin.vanish().isVanished(player)) {
      plugin.vanish().restoreVisibility(player);
      plugin.vanish().clearMemoryOnly(id); // БД остаётся
    }

    // ==== Подтверждения и кэш почты — сбрасываем ====
    plugin.confirms().clear(id);
    plugin.mail().forget(id);

    // ==== Кулдауны — чистим только память, БД остаётся ====
    plugin.cooldowns().clearMemoryOnly(id);

    // ==== Gamemode previous — сбрасываем, current в БД остаётся ====
    plugin.gamemodes().clear(id);
    // ==== AFK — полная очистка (сессионное состояние) ====
    plugin.afk().clear(id);
  }
}
