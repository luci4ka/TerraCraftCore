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

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;

/**
 * /jump — прыгнуть туда, куда смотришь (до 100 блоков).
 *
 * <p>Право: terracraft.core.jump
 */
public class JumpCommand {

  public static final String PERM = "terracraft.core.jump";

  private static final int MAX_DISTANCE = 100;

  private final TerraCorePlugin plugin;

  public JumpCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("jump")
        .permission(PERM)
        .executesPlayer((player, args) -> {
          Block target = player.getTargetBlockExact(MAX_DISTANCE);
          if (target == null) {
            plugin.msg().send(player, LangKey.JUMP_NO_TARGET);
            return;
          }

          Location dest = target.getLocation().add(0.5, 1, 0.5);
          dest.setYaw(player.getLocation().getYaw());
          dest.setPitch(player.getLocation().getPitch());

          player.teleport(dest);
          plugin.msg().actionBar(player, LangKey.JUMP_SUCCESS);
          plugin.msg().sound(player, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.5f);
        })
        .register();
  }
}
