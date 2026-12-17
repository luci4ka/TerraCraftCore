package ru.terracraft.core.lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.jetbrains.annotations.NotNull;

/**
 * Единый построитель {@link TagResolver} для MiniMessage-шаблонов.
 *
 * <p><b>Безопасность:</b> строковые значения подставляются как «сырой» текст
 * ({@link Placeholder#unparsed}), поэтому пользовательский ввод (текст письма,
 * имена, введённые аргументы) не может внедрить MiniMessage-теги
 * ({@code <click:...>}, {@code <hover:...>} и т.п.).
 *
 * <p>Если значение должно быть отформатировано — передайте готовый
 * {@link Component} (например, {@code lang.component(locale, key)}):
 * он подставляется как есть.
 */
public final class Placeholders {

    private Placeholders() {}

    /**
     * Строит резолвер из пар {@code key, value, key, value, ...}.
     *
     * @throws IllegalArgumentException если передано нечётное число аргументов
     */
    public static @NotNull TagResolver of(Object... kv) {
        if (kv.length == 0) return TagResolver.empty();
        if (kv.length % 2 != 0) {
            throw new IllegalArgumentException(
                    "Ожидается чётное число аргументов key/value, получено: " + kv.length);
        }

        TagResolver.Builder b = TagResolver.builder();
        for (int i = 0; i < kv.length; i += 2) {
            String name = String.valueOf(kv[i]);
            Object value = kv[i + 1];

            if (value instanceof Component c) {
                b.resolver(Placeholder.component(name, c));
            } else {
                b.resolver(Placeholder.unparsed(name, String.valueOf(value)));
            }
        }
        return b.build();
    }
}
