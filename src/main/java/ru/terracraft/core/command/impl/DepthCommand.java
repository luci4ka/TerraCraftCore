package ru.terracraft.core.command.impl;

import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.command.core.Cmd;

/**
 * /depth — на какой высоте над бедроком находится игрок.
 *
 * Право: terracraft.core.depth
 */
public class DepthCommand {

    public static final String PERM = "terracraft.core.depth";

    private final TerraCorePlugin plugin;

    public DepthCommand(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        new Cmd("depth")
                .permission(PERM)
                .executesPlayer((player, args) -> {
                    int blockY = player.getLocation().getBlockY();
                    int minY = player.getWorld().getMinHeight();
                    int depth = blockY - minY;

                    plugin.msg().send(player, LangKey.DEPTH_SELF, "value", depth);
                })
                .register();
    }
}
