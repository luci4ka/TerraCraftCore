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

import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

/** /near [радиус] — ближайшие игроки в радиусе. */
public class NearCommand {

  public static final String PERM = "terracraft.core.near";

  private static final int MAX_RADIUS = 1000;

  private final TerraCorePlugin plugin;

  public NearCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  private record PlayerDistance(@NotNull Player player, double distance) {}

  public void register() {
    new Cmd("near")
        .permission(PERM)
        .optional(Arg.integer("radius", 1, MAX_RADIUS))
        .executesPlayer((player, args) -> {
          // Радиус по умолчанию читаем на каждый вызов — /tc reload учитывается
          int defaultRadius =
              Math.clamp(plugin.config().get().near().defaultRadius(), 1, MAX_RADIUS);
          int radius = (int) args.getOrDefault("radius", defaultRadius);

          Location origin = player.getLocation();
          World world = player.getWorld();

          List<Player> candidates = new ArrayList<>(world.getPlayers());
          candidates.remove(player);

          if (candidates.isEmpty()) {
            plugin.msg().send(player, LangKey.NEAR_EMPTY);
            return;
          }

          if (!Tasks.isFolia()) {
            // Paper: главный поток, читаем позиции напрямую
            List<PlayerDistance> nearby = new ArrayList<>();
            for (Player p : candidates) {
              double dist = p.getLocation().distance(origin);
              if (dist <= radius) nearby.add(new PlayerDistance(p, dist));
            }
            show(player, nearby);
            return;
          }

          // Folia: позиции каждого игрока читаем в его региональном потоке
          List<CompletableFuture<PlayerDistance>> futures = new ArrayList<>(candidates.size());
          for (Player p : candidates) {
            CompletableFuture<PlayerDistance> future = new CompletableFuture<>();
            if (!p.isOnline()) {
              future.complete(null);
            } else {
              p.getScheduler()
                  .run(
                      plugin,
                      _ -> {
                        if (p.isOnline() && p.getWorld().equals(world)) {
                          future.complete(new PlayerDistance(p, p.getLocation().distance(origin)));
                        } else {
                          future.complete(null);
                        }
                      },
                      () -> future.complete(null));
            }
            futures.add(future);
          }

          CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
              .thenRun(() ->
                  Tasks.forPlayer(
                      plugin,
                      player,
                      () -> {
                        List<PlayerDistance> nearby = new ArrayList<>();
                        for (var f : futures) {
                          PlayerDistance pd = f.getNow(null);
                          if (pd != null && pd.distance() <= radius) nearby.add(pd);
                        }
                        show(player, nearby);
                      }))
              .exceptionally(err -> {
                plugin.getLogger().log(Level.WARNING, "near: " + err.getMessage());
                return null;
              });
        })
        .register();
  }

  private void show(@NotNull Player player, @NotNull List<PlayerDistance> nearby) {
    if (nearby.isEmpty()) {
      plugin.msg().send(player, LangKey.NEAR_EMPTY);
      return;
    }

    nearby.sort(Comparator.comparingDouble(PlayerDistance::distance));

    plugin.msg().sendRaw(player, LangKey.NEAR_HEADER, "value", nearby.size());
    for (PlayerDistance pd : nearby) {
      plugin
          .msg()
          .sendRaw(
              player,
              LangKey.NEAR_ENTRY,
              "player",
              pd.player().getName(),
              "distance",
              (int) pd.distance());
    }
  }
}
