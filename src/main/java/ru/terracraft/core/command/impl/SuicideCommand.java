package ru.terracraft.core.command.impl;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.lang.LangKey;

import java.util.Locale;
import ru.terracraft.core.command.core.Cmd;

/**
 * /suicide — убить себя.
 *
 * <p>Право: terracraft.core.suicide (default: true)
 *
 * <p>Не срабатывает в креативе/спектаторе и в god-режиме:
 * урон там не проходит, поэтому сообщение «успех» было бы ложью.
 */
public class SuicideCommand {

    public static final String PERM = "terracraft.core.suicide";

    private final TerraCorePlugin plugin;

    public SuicideCommand(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        new Cmd("suicide")
                .aliases("kill", "die")
                .permission(PERM)
                .executesPlayer((player, args) -> {
                    GameMode mode = player.getGameMode();
                    if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) {
                        plugin.msg().send(player, LangKey.SUICIDE_DENIED,
                                "value", localizedMode(mode, player));
                        return;
                    }
                    if (plugin.gods().isGod(player)) {
                        // Локализованное имя godmode — вместо сырого "god"
                        Object godName = plugin.lang().raw(player.locale(), LangKey.GOD_MODE_NAME) != null
                                ? plugin.lang().component(player.locale(), LangKey.GOD_MODE_NAME)
                                : "god";
                        plugin.msg().send(player, LangKey.SUICIDE_DENIED, "value", godName);
                        return;
                    }

                    plugin.msg().send(player, LangKey.SUICIDE_SUCCESS);
                    player.setHealth(0);
                    plugin.msg().logAction(player, "/suicide");
                    plugin.stats().increment(player, "suicide");
                })
                .register();
    }

    /** GameMode → локализованное имя через GAMEMODE_NAME_*. */
    private @NotNull Object localizedMode(@NotNull GameMode mode, @NotNull Player player) {
        LangKey key = switch (mode) {
            case SURVIVAL  -> LangKey.GAMEMODE_NAME_SURVIVAL;
            case CREATIVE  -> LangKey.GAMEMODE_NAME_CREATIVE;
            case ADVENTURE -> LangKey.GAMEMODE_NAME_ADVENTURE;
            case SPECTATOR -> LangKey.GAMEMODE_NAME_SPECTATOR;
        };
        if (plugin.lang().raw(player.locale(), key) == null) {
            return mode.name().toLowerCase(Locale.ROOT);
        }
        return plugin.lang().component(player.locale(), key);
    }
}
