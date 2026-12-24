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

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;

/**
 * /tree &lt;type&gt; — посадить дерево там, куда смотришь.
 *
 * <p>Реализовано через ванильный {@code /place feature <id> <x> <y> <z>} — {@link
 * org.bukkit.World#generateTree} устарел с 1.21.6 и прямой замены в Bukkit API не имеет. Feature-id
 * деревьев — стандартные ({@code minecraft:oak}, {@code minecraft:cherry}, ...), поэтому работают
 * все типы, а не только 6 пресетов.
 *
 * <p>Право: {@code terracraft.core.tree}
 */
public class TreeCommand {

  public static final String PERM = "terracraft.core.tree";

  private static final int MAX_DISTANCE = 20;

  /** Пресет → id ванильной configured feature. */
  private static final Map<String, String> FEATURES = new LinkedHashMap<>();

  static {
    FEATURES.put("oak", "minecraft:oak");
    FEATURES.put("big_oak", "minecraft:fancy_oak");
    FEATURES.put("birch", "minecraft:birch");
    FEATURES.put("tall_birch", "minecraft:super_birch");
    FEATURES.put("spruce", "minecraft:spruce");
    FEATURES.put("pine", "minecraft:pine");
    FEATURES.put("mega_spruce", "minecraft:mega_spruce");
    FEATURES.put("mega_pine", "minecraft:mega_pine");
    FEATURES.put("jungle", "minecraft:jungle_tree");
    FEATURES.put("jungle_bush", "minecraft:jungle_bush");
    FEATURES.put("acacia", "minecraft:acacia");
    FEATURES.put("dark_oak", "minecraft:dark_oak");
    FEATURES.put("cherry", "minecraft:cherry");
    FEATURES.put("mangrove", "minecraft:mangrove");
    FEATURES.put("tall_mangrove", "minecraft:tall_mangrove");
    FEATURES.put("pale_oak", "minecraft:pale_oak");
    FEATURES.put("swamp", "minecraft:swamp_oak");
    FEATURES.put("azalea", "minecraft:azalea_tree");
    FEATURES.put("red_mushroom", "minecraft:red_mushroom");
    FEATURES.put("brown_mushroom", "minecraft:brown_mushroom");
    FEATURES.put("crimson", "minecraft:crimson_fungus");
    FEATURES.put("warped", "minecraft:warped_fungus");
  }

  private final TerraCorePlugin plugin;

  public TreeCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("tree")
        .permission(PERM)
        .arguments(Arg.literals("type", FEATURES.keySet().toArray(String[]::new)))
        .executesPlayer((player, args) -> {
          String type = (String) args.get("type");
          String feature = FEATURES.get(type);
          if (feature == null) {
            plugin.msg().send(player, LangKey.TREE_INVALID);
            return;
          }

          Block target = player.getTargetBlockExact(MAX_DISTANCE);
          if (target == null) {
            plugin.msg().send(player, LangKey.TREE_INVALID);
            return;
          }

          Location spawnAt = target.getRelative(0, 1, 0).getLocation();
          placeFeature(player, spawnAt, feature, type);
        })
        .register();
  }

  /**
   * Размещает ванильную feature (дерево/гриб) в указанной точке.
   *
   * <p>Команда запускается в регионе целевой локации: на Folia — поток этого региона ({@code
   * RegionScheduler}), на Paper — главный поток (Paper реализует тот же API региональных
   * планировщиков). {@code execute in <измерение>} гарантирует, что дерево вырастет в мире игрока,
   * а не в мире по умолчанию (у консольного отправителя своего измерения нет).
   */
  private void placeFeature(
      @NotNull Player player,
      @NotNull Location location,
      @NotNull String feature,
      @NotNull String type) {
    World world = location.getWorld();
    String dimension = world.getKey().asString();
    int x = location.getBlockX();
    int y = location.getBlockY();
    int z = location.getBlockZ();

    Bukkit.getRegionScheduler()
        .execute(
            plugin,
            location,
            () -> {
              String command =
                  "execute in "
                      + dimension
                      + " run place feature "
                      + feature
                      + " "
                      + x
                      + " "
                      + y
                      + " "
                      + z;
              boolean success = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
              if (!success) {
                plugin.msg().send(player, LangKey.TREE_INVALID);
                return;
              }
              plugin.msg().send(player, LangKey.TREE_SUCCESS);
              plugin.msg().sound(player, Sound.BLOCK_GRASS_PLACE, 0.7f, 1.0f);
              plugin.msg().logAction(player, "/tree", "type", type);
            });
  }
}
