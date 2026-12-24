package ru.terracraft.core.command.impl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.util.Tasks;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.lang.LangKey;

import java.util.Locale;
import ru.terracraft.core.command.core.Cmd;

public class GetPosCommand {

    public static final String PERM        = "terracraft.core.getpos";
    public static final String PERM_OTHERS = "terracraft.core.getpos.others";

    private final TerraCorePlugin plugin;

    public GetPosCommand(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        new Cmd("getpos")
                .permission(PERM)
                .executesPlayer((player, args) -> {
                    sendPos(player, player);
                })
                .register();

        new Cmd("getpos")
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
                        sendPos(sender, target);
                    });
                })
                .register();
    }

    private void sendPos(@NotNull CommandSender sender,
                         @NotNull Player target) {
        Location l = target.getLocation();
        String x = String.format(Locale.ROOT, "%.1f", l.getX());
        String y = String.format(Locale.ROOT, "%.1f", l.getY());
        String z = String.format(Locale.ROOT, "%.1f", l.getZ());

        // Клик по любой координате копирует всю тройку «x y z»
        String clipboard = x + " " + y + " " + z;
        Component hover = plugin.msg().componentAny(sender, LangKey.GETPOS_COPY_HOVER);

        Object cx = clickableCoord(x, clipboard, hover);
        Object cy = clickableCoord(y, clipboard, hover);
        Object cz = clickableCoord(z, clipboard, hover);

        if (target.equals(sender)) {
            plugin.msg().send(sender, LangKey.GETPOS_SELF, "x", cx, "y", cy, "z", cz);
        } else {
            plugin.msg().send(sender, LangKey.GETPOS_OTHER,
                    "player", target.getName(), "x", cx, "y", cy, "z", cz);
        }
    }

    private @NotNull Component clickableCoord(@NotNull String value,
                                              @NotNull String clipboard,
                                              @NotNull Component hover) {
        return Component.text(value)
                .clickEvent(ClickEvent.copyToClipboard(clipboard))
                .hoverEvent(HoverEvent.showText(hover));
    }
}
