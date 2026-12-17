package ru.terracraft.core.command.util;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.command.core.Arg;

import module java.base;

/**
 * Утилита для построения строковых аргументов с Tab-комплитом.
 */
public final class Args {

    private Args() {}

    // ============ Игроки ============

    /** Слово с саггестами по именам онлайн-игроков. */
    public static @NotNull Arg<String> playerArg(@NotNull String name) {
        return Arg.word(name).suggests((ctx, builder) -> {
            String prefix = builder.getRemainingLowerCase();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    builder.suggest(p.getName());
                }
            }
            return builder.buildFuture();
        });
    }

    // ============ Миры ============

    /** Слово с саггестами по именам миров + {@code "all"}. */
    public static @NotNull Arg<String> worldArg(@NotNull String name) {
        return Arg.word(name).suggests((ctx, builder) -> {
            String prefix = builder.getRemainingLowerCase();
            if ("all".startsWith(prefix)) builder.suggest("all");
            for (World w : Bukkit.getWorlds()) {
                if (w.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    builder.suggest(w.getName());
                }
            }
            return builder.buildFuture();
        });
    }

    // ============ Статический список ============

    /** Слово с фиксированным списком саггестов. */
    public static @NotNull Arg<String> listArg(@NotNull String name,
                                               @NotNull String... options) {
        return Arg.word(name).suggests((ctx, builder) -> {
            String prefix = builder.getRemainingLowerCase();
            for (String opt : options) {
                if (opt.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    builder.suggest(opt);
                }
            }
            return builder.buildFuture();
        });
    }

    // ============ Реестр (Enchant/SpawnMob — с лимитом) ============

    /** Слово с саггестами из {@link Iterable} с ограничением {@code maxSuggestions}. */
    public static @NotNull Arg<String> registryArg(@NotNull String name,
                                                   @NotNull Iterable<String> all,
                                                   int maxSuggestions) {
        return Arg.word(name).suggests((ctx, builder) -> {
            String prefix = builder.getRemainingLowerCase();
            int count = 0;
            for (String opt : all) {
                if (opt.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    builder.suggest(opt);
                    if (++count >= maxSuggestions) break;
                }
            }
            return builder.buildFuture();
        });
    }

    /** Удобный overload с дефолтным лимитом 50. */
    public static @NotNull Arg<String> registryArg(@NotNull String name,
                                                   @NotNull Iterable<String> all) {
        return registryArg(name, all, 50);
    }
}
