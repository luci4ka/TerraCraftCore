package ru.terracraft.core.command.core;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import module java.base;

/**
 * Разобранные аргументы выполненной команды: имя → значение.
 *
 * <p>Значения имеют те же типы, что и {@link Arg}: {@code String}, {@code Integer},
 * {@code ItemStack}, {@code Collection<PlayerProfile>} и т.д.
 */
public final class CmdArgs {

    private final Map<String, Object> values;

    CmdArgs(@NotNull Map<String, Object> values) {
        this.values = values;
    }

    public @Nullable Object get(@NotNull String name) {
        return values.get(name);
    }

    @SuppressWarnings("unchecked")
    public <T> T getOrDefault(@NotNull String name, T def) {
        Object value = values.get(name);
        return value == null ? def : (T) value;
    }

    public boolean has(@NotNull String name) {
        return values.containsKey(name);
    }
}
