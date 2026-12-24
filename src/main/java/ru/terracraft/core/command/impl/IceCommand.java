package ru.terracraft.core.command.impl;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.util.Tasks;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.config.AdminToolsConfig;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.core.Arg;

public class IceCommand {

    public static final String PERM = "terracraft.core.ice";
    public static final String PERM_OTHERS = "terracraft.core.ice.others";

    /** Жёсткий предел аргумента seconds (валидация по конфигу — в рантайме). */
    private static final int SECONDS_HARD_LIMIT = 3600;

    private final TerraCorePlugin plugin;

    public IceCommand(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        new Cmd("ice")
                .aliases("freeze")
                .permission(PERM)
                .arguments(Args.playerArg("target"))
                .optional(Arg.integer("seconds", 1, SECONDS_HARD_LIMIT))
                .executes((sender, args) -> {
                    String name = (String) args.get("target");
                    Player target = Bukkit.getPlayerExact(name);
                    if (target == null) {
                        plugin.msg().send(sender, LangKey.PLAYER_NOT_FOUND, "player", name);
                        return;
                    }
                    Tasks.forPlayer(plugin, target, () -> {

                        if (!target.equals(sender)
                                && !sender.hasPermission(PERM_OTHERS)) {
                            plugin.msg().send(sender, LangKey.NO_PERMISSION);
                            return;
                        }

                        AdminToolsConfig.Ice cfg = plugin.config().get().ice();
                        int defaultSeconds = Math.max(1, cfg.defaultSeconds());
                        int maxSeconds = Math.max(defaultSeconds, cfg.maxSeconds());
                        int seconds = (int) args.getOrDefault("seconds", defaultSeconds);
                        if (seconds > maxSeconds) {
                            plugin.msg().send(sender, LangKey.INVALID_ARGUMENT,
                                    "value", seconds + " (max " + maxSeconds + ")");
                            return;
                        }
                        target.setFreezeTicks(seconds * 20);

                        if (target.equals(sender)) {
                            plugin.msg().actionBar(target, LangKey.ICE_SUCCESS);
                        } else {
                            plugin.msg().send(sender, LangKey.ICE_OTHER,
                                    "player", target.getName());
                            plugin.msg().actionBar(target, LangKey.ICE_SUCCESS);
                        }
                        plugin.msg().sound(target, Sound.BLOCK_GLASS_BREAK, 0.5f, 1.5f);
                        if (sender instanceof Player p) plugin.stats().increment(p, "ice");

                        plugin.msg().logAction(sender, "/ice",
                                "player", target.getName(),
                                "seconds", seconds);
                    });
                })
                .register();
    }
}
