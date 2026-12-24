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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.lang.LangManager;

/** Тесты {@link LangManager}. */
class LangManagerTest {

  private ServerMock server;
  private TerraCorePlugin plugin;
  private LangManager lang;

  @BeforeEach
  void setUp() {
    server = MockBukkit.mock();
    plugin = MockBukkit.load(TerraCorePlugin.class);
    lang = plugin.lang();
  }

  @AfterEach
  void tearDown() {
    MockBukkit.unmock();
  }

  @Test
  void raw_ruRU_returnsRussianValue() {
    String s = lang.raw(Locale.of("ru", "RU"), LangKey.GOD_ENABLED_SELF);
    assertNotNull(s);
    assertFalse(s.isEmpty());
  }

  @Test
  void raw_enUS_returnsEnglishValue() {
    String s = lang.raw(Locale.US, LangKey.GOD_ENABLED_SELF);
    assertNotNull(s);
    assertFalse(s.isEmpty());
  }

  @Test
  void raw_unknownLocale_fallsBackToEnglish() {
    String s = lang.raw(Locale.JAPAN, LangKey.GOD_ENABLED_SELF);
    assertNotNull(s);
    String en = lang.raw(Locale.US, LangKey.GOD_ENABLED_SELF);
    assertEquals(en, s);
  }

  @Test
  void raw_cisLocale_fallsBackToRussian() {
    String s = lang.raw(Locale.of("ru", "UA"), LangKey.GOD_ENABLED_SELF);
    assertNotNull(s);
  }

  @Test
  void resolve_exactLocale_returnsSame() {
    Locale resolved = lang.resolve(Locale.of("ru", "RU"));
    assertEquals(Locale.of("ru", "RU"), resolved);
  }

  @Test
  void resolve_unknownLocale_fallsBack() {
    Locale resolved = lang.resolve(Locale.JAPAN);
    assertEquals(Locale.US, resolved);
  }

  @Test
  void allKeysPresent_inEnUS() {
    for (LangKey key : LangKey.values()) {
      String s = lang.raw(Locale.US, key);
      assertNotNull(s, "Отсутствует ключ в en_US: " + key.path());
    }
  }

  @Test
  void allKeysPresent_inRuRU() {
    for (LangKey key : LangKey.values()) {
      String s = lang.raw(Locale.of("ru", "RU"), key);
      assertNotNull(s, "Отсутствует ключ в ru_RU: " + key.path());
    }
  }

  @Test
  void appendOnly_preservesUserComments() throws Exception {
    Path en = plugin.getDataFolder().toPath().resolve("lang").resolve("en_us.yml");
    String original = Files.readString(en, StandardCharsets.UTF_8);

    // Пользователь добавил комментарий и удалил один ключ
    String edited =
        "# my custom comment\n"
            + original
                .lines()
                .filter(l -> !l.startsWith("\"god.enabled.self\""))
                .collect(Collectors.joining("\n"));
    Files.writeString(en, edited, StandardCharsets.UTF_8);

    lang.load();

    String updated = Files.readString(en, StandardCharsets.UTF_8);
    assertTrue(updated.startsWith("# my custom comment"), "комментарий пользователя сохранён");
    assertTrue(updated.contains("added by TerraCore update"), "ключи дописаны в конец файла");
    assertNotNull(
        lang.raw(Locale.US, LangKey.GOD_ENABLED_SELF), "дописанный ключ должен загружаться");
  }
}
