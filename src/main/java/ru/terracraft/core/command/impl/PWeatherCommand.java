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
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.WeatherType;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

public class PWeatherCommand {

  public static final String PERM = "terracraft.core.pweather";
  public static final String PERM_OTHERS = "terracraft.core.pweather.others";

  private static final String[] PRESETS = {"sun", "rain", "storm", "reset"};

  private final TerraCorePlugin plugin;

  public PWeatherCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("pweather")
        .permission(PERM)
        .arguments(Arg.literals("preset", PRESETS))
        .executesPlayer((player, args) -> {
          apply(player, player, (String) args.get("preset"));
        })
        .register();

    new Cmd("pweather")
        .permission(PERM_OTHERS)
        .arguments(Arg.literals("preset", PRESETS))
        .arguments(Args.playerArg("target"))
        .executes((sender, args) -> {
          String name = (String) args.get("target");
          Player target = Bukkit.getPlayerExact(name);
          if (target == null) {
            plugin.msg().send(sender, LangKey.PLAYER_NOT_FOUND, "player", name);
            return;
          }
          apply(sender, target, (String) args.get("preset"));
        })
        .register();
  }

  private void apply(
      @NotNull CommandSender sender, @NotNull Player target, @NotNull String preset) {
    // На Folia — в региональном потоке target; на Paper — сразу
    Tasks.forPlayer(plugin, target, () -> applyNow(sender, target, preset));
  }

  private void applyNow(
      @NotNull CommandSender sender, @NotNull Player target, @NotNull String preset) {
    String key = preset.toLowerCase(Locale.ROOT);

    if (key.equals("reset")) {
      target.resetPlayerWeather();
      plugin.msg().send(sender, LangKey.PWEATHER_RESET);
    } else {
      WeatherType type =
          switch (key) {
            case "sun" -> WeatherType.CLEAR;
            case "rain", "storm" -> WeatherType.DOWNFALL;
            default -> null;
          };
      if (type == null) {
        plugin.msg().send(sender, LangKey.INVALID_ARGUMENT, "value", preset);
        return;
      }
      target.setPlayerWeather(type);

      LangKey nameKey = presetToNameKey(key);
      Object localized = key;
      if (nameKey != null && plugin.lang().raw(target.locale(), nameKey) != null) {
        localized = plugin.lang().component(target.locale(), nameKey);
      }

      plugin.msg().send(sender, LangKey.PWEATHER_SET, "value", localized);
    }
    plugin.msg().sound(target, Sound.ITEM_BUCKET_FILL, 0.5f, 1.5f);
  }

  private @Nullable LangKey presetToNameKey(@NotNull String key) {
    return switch (key) {
      case "sun" -> LangKey.WEATHER_NAME_SUN;
      case "rain" -> LangKey.WEATHER_NAME_RAIN;
      case "storm" -> LangKey.WEATHER_NAME_STORM;
      default -> null;
    };
  }
}
