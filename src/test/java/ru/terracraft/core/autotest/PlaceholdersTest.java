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

package ru.terracraft.core.autotest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import ru.terracraft.core.lang.Placeholders;

/** Тесты безопасности подстановки плейсхолдеров (защита от MiniMessage-инъекций). */
class PlaceholdersTest {

  private static final MiniMessage MM = MiniMessage.miniMessage();

  private static String plain(Component component) {
    return PlainTextComponentSerializer.plainText().serialize(component);
  }

  @Test
  void stringValue_isNotParsedAsMiniMessage() {
    Component result = MM.deserialize("Hi <name>", Placeholders.of("name", "<red>Bob</red>"));
    assertEquals("Hi <red>Bob</red>", plain(result));
  }

  @Test
  void clickTagInjectedByUser_isKeptAsPlainText() {
    String evil = "<click:run_command:/op me>click";
    Component result = MM.deserialize("Mail: <message>", Placeholders.of("message", evil));
    assertEquals("Mail: " + evil, plain(result));
    // у компонента нет кликабельного события
    assertEquals(0, collectClickEvents(result));
  }

  @Test
  void componentValue_isInsertedAsIs() {
    Component rich = MM.deserialize("<green>Bob</green>");
    Component result = MM.deserialize("Hi <name>", Placeholders.of("name", rich));
    assertEquals("Hi Bob", plain(result));
  }

  @Test
  void oddArgumentCount_throws() {
    assertThrows(IllegalArgumentException.class, () -> Placeholders.of("only-key"));
  }

  @Test
  void emptyArguments_returnsEmptyResolver() {
    Component result = MM.deserialize("plain", Placeholders.of());
    assertEquals("plain", plain(result));
  }

  private static int collectClickEvents(Component component) {
    int count = component.clickEvent() != null ? 1 : 0;
    for (Component child : component.children()) {
      count += collectClickEvents(child);
    }
    return count;
  }
}
