package ru.terracraft.core.command.impl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.lang.LangKey;

import java.util.Collection;
import ru.terracraft.core.command.core.Cmd;

/**
 * /list
 *
 * Показывает список игроков онлайн. Наведение на имя — мир и пинг.
 *
 * Право: terracraft.core.list
 */
public class ListCommand {

    public static final String PERM = "terracraft.core.list";

    private final TerraCorePlugin plugin;

    public ListCommand(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        new Cmd("list")
                .aliases("online", "who")
                .permission(PERM)
                .executes((sender, args) -> {
                    Collection<? extends Player> players = Bukkit.getOnlinePlayers();

                    if (players.isEmpty()) {
                        plugin.msg().send(sender, LangKey.LIST_EMPTY);
                        return;
                    }

                    plugin.msg().send(sender, LangKey.LIST_HEADER,
                            "value", players.size());

                    for (Player p : players) {
                        Component hover = plugin.msg().componentAny(sender, LangKey.LIST_HOVER,
                                "world", p.getWorld().getName(),
                                "ping", p.getPing());
                        Component name = Component.text(p.getName(), NamedTextColor.AQUA)
                                .hoverEvent(HoverEvent.showText(hover));
                        plugin.msg().sendRaw(sender, LangKey.LIST_ENTRY,
                                "player", name);
                    }
                })
                .register();
    }
}
