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

import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.core.CmdArgs;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.command.util.WorldResolver;
import ru.terracraft.core.config.AdminToolsConfig;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

public class WeatherCommand {

  public static final String PERM = "terracraft.core.weather";
  public static final String PERM_ALL = "terracraft.core.weather.all";
  public static final String PERM_LOCK = "terracraft.core.weather.lock";

  private final TerraCorePlugin plugin;

  public WeatherCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    // /weather <type> [world|all]
    new Cmd("weather")
        .permission(PERM)
        .arguments(Arg.literals("type", "sun", "rain", "storm"))
        .optional(Args.worldArg("world"))
        .executes((sender, args) -> {
          String type = (String) args.get("type");
          String worldArg = worldArg(args);
          apply(sender, type, worldArg, false);
        })
        .register();

    // /weather lock <type> [world]
    new Cmd("weather")
        .permission(PERM_LOCK)
        .arguments(Arg.literal("lock"))
        .arguments(Arg.literals("type", "sun", "rain", "storm"))
        .optional(Args.worldArg("world"))
        .executes((sender, args) -> {
          String type = (String) args.get("type");
          String worldArg = worldArg(args);
          apply(sender, type, worldArg, true);
        })
        .register();

    // /weather unlock [world]
    new Cmd("weather")
        .permission(PERM_LOCK)
        .arguments(Arg.literal("unlock"))
        .optional(Args.worldArg("world"))
        .executes((sender, args) -> {
          String worldArg = worldArg(args);

          if (isAll(worldArg) && !sender.hasPermission(PERM_ALL)) {
            plugin.msg().send(sender, LangKey.NO_PERMISSION);
            return;
          }

          List<World> worlds = WorldResolver.resolve(sender, worldArg);
          if (worlds == null) {
            plugin
                .msg()
                .send(
                    sender,
                    LangKey.INVALID_ARGUMENT,
                    "value",
                    worldArg == null ? "world" : worldArg);
            return;
          }

          AdminToolsConfig.Weather cfg = plugin.config().get().weather();
          final List<World> targets = worlds;
          Tasks.sync(
              plugin,
              () -> {
                for (World w : targets) {
                  w.setStorm(false);
                  w.setThundering(false);
                  w.setClearWeatherDuration(cfg.clearDuration());
                  w.setWeatherDuration(cfg.rainDuration());
                  w.setThunderDuration(cfg.thunderDuration());
                }
              });
          plugin.msg().send(sender, LangKey.WEATHER_UNLOCKED);
        })
        .register();
  }

  private @Nullable String worldArg(@NotNull CmdArgs args) {
    String raw = (String) args.get("world");
    return (raw == null || raw.isBlank()) ? null : raw;
  }

  private boolean isAll(@Nullable String worldArg) {
    return worldArg != null && worldArg.equalsIgnoreCase("all");
  }

  private void apply(
      @NotNull CommandSender sender, @NotNull String type, String worldArg, boolean lock) {
    if (isAll(worldArg) && !sender.hasPermission(PERM_ALL)) {
      plugin.msg().send(sender, LangKey.NO_PERMISSION);
      return;
    }

    List<World> worlds = WorldResolver.resolve(sender, worldArg);
    if (worlds == null) {
      plugin
          .msg()
          .send(sender, LangKey.INVALID_ARGUMENT, "value", worldArg == null ? "world" : worldArg);
      return;
    }

    final List<World> targets = worlds;
    final boolean lockWeather = lock;
    Tasks.sync(
        plugin,
        () -> {
          for (World w : targets) {
            switch (type) {
              case "sun" -> {
                w.setStorm(false);
                w.setThundering(false);
              }
              case "rain" -> {
                w.setStorm(true);
                w.setThundering(false);
              }
              case "storm" -> {
                w.setStorm(true);
                w.setThundering(true);
              }
            }
            if (lockWeather) {
              if (type.equals("sun")) {
                // Ясная погода хранится в clearWeatherTime, а не в rainTime
                w.setClearWeatherDuration(Integer.MAX_VALUE);
                w.setWeatherDuration(0);
                w.setThunderDuration(0);
              } else {
                w.setClearWeatherDuration(0);
                w.setWeatherDuration(Integer.MAX_VALUE);
                w.setThunderDuration(Integer.MAX_VALUE);
              }
            }
          }
        });

    Object worldName = worldArg;
    if (worldName == null) {
      Locale locale = (sender instanceof Player p) ? p.locale() : Locale.US;
      worldName =
          plugin.lang().raw(locale, LangKey.CURRENT_WORLD) != null
              ? plugin.lang().component(locale, LangKey.CURRENT_WORLD)
              : "current";
    }

    LangKey key = lock ? LangKey.WEATHER_LOCKED : LangKey.WEATHER_SET;
    plugin.msg().send(sender, key, "world", worldName, "value", type);
    plugin.msg().sound(sender, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 1.5f);
  }
}
