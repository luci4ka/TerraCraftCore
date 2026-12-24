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

package ru.terracraft.core.lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.jetbrains.annotations.NotNull;

/**
 * Единый построитель {@link TagResolver} для MiniMessage-шаблонов.
 *
 * <p><b>Безопасность:</b> строковые значения подставляются как «сырой» текст ({@link
 * Placeholder#unparsed}), поэтому пользовательский ввод (текст письма, имена, введённые аргументы)
 * не может внедрить MiniMessage-теги ({@code <click:...>}, {@code <hover:...>} и т.п.).
 *
 * <p>Если значение должно быть отформатировано — передайте готовый {@link Component} (например,
 * {@code lang.component(locale, key)}): он подставляется как есть.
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
