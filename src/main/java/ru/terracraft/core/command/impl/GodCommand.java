package ru.terracraft.core.command.impl;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.util.Tasks;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.config.CommandKey;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.command.core.Cmd;

public class GodCommand {

    public static final String PERM_SELF   = "terracraft.core.god";
    public static final String PERM_OTHERS = "terracraft.core.god.others";

    private final TerraCorePlugin plugin;

    public GodCommand(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        new Cmd("god")
                .aliases("godmode", "invul")
                .permission(PERM_SELF)
                .executesPlayer((player, args) -> {
                    if (!plugin.cooldowns().check(player, CommandKey.GOD)) return;

                    boolean nowOn = plugin.gods().toggle(player);
                    plugin.msg().actionBar(player,
                            nowOn ? LangKey.GOD_ENABLED_SELF : LangKey.GOD_DISABLED_SELF);
                    plugin.msg().sound(player,
                            nowOn ? Sound.BLOCK_BEACON_ACTIVATE : Sound.BLOCK_BEACON_DEACTIVATE,
                            0.7f, 1.0f);
                    plugin.msg().logAction(player, "/god",
                            "player", player.getName(),
                            "state", nowOn ? "on" : "off");
                    plugin.stats().increment(player, "god");
                })
                .register();

        new Cmd("god")
                .permission(PERM_OTHERS)
                .arguments(Args.playerArg("target"))
                .executes((sender, args) -> {
                    String name = (String) args.get("target");
                    Player target = Bukkit.getPlayerExact(name);
                    if (target == null) {
                        plugin.msg().send(sender, LangKey.PLAYER_NOT_FOUND, "player", name);
                        return;
                    }
                    Tasks.forPlayer(plugin, target, () -> {
                        if (!plugin.cooldowns().check(target, CommandKey.GOD)) return;

                        boolean nowOn = plugin.gods().toggle(target);
                        plugin.msg().send(sender,
                                nowOn ? LangKey.GOD_ENABLED_OTHER : LangKey.GOD_DISABLED_OTHER,
                                "player", target.getName());

                        if (!target.equals(sender)) {
                            plugin.msg().actionBar(target,
                                    nowOn ? LangKey.GOD_RECEIVED_ENABLED : LangKey.GOD_RECEIVED_DISABLED);
                            plugin.msg().sound(target,
                                    nowOn ? Sound.BLOCK_BEACON_ACTIVATE : Sound.BLOCK_BEACON_DEACTIVATE,
                                    0.7f, 1.0f);
                        }
                        plugin.msg().logAction(sender, "/god",
                                "player", target.getName(),
                                "state", nowOn ? "on" : "off");
                        if (sender instanceof Player p) plugin.stats().increment(p, "god");
                    });
                })
                .register();
    }
}
