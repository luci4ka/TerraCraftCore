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

package ru.terracraft.core.config;

import de.exlll.configlib.YamlConfigurationProperties;
import de.exlll.configlib.YamlConfigurations;
import java.nio.file.Path;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;

/**
 * Единая точка работы с config.yml.
 *
 * <p>Использование: plugin.config().get() — текущий конфиг plugin.config().reload() — перечитать с
 * диска plugin.config().save() — записать текущий в файл plugin.config().set(newCfg) — заменить в
 * памяти + сохранить
 */
public class ConfigManager {

  private static final String FILE_NAME = "config.yml";
  private static final String HEADER =
      "TerraCore configuration\n"
          + "Документация по ключам — в комментариях к полям AdminToolsConfig";

  private final TerraCorePlugin plugin;
  private final Path path;
  private final YamlConfigurationProperties props;

  private volatile AdminToolsConfig current;

  public ConfigManager(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
    this.path = plugin.getDataFolder().toPath().resolve(FILE_NAME);
    this.props = YamlConfigurationProperties.newBuilder().header(HEADER).build();
  }

  // ============ Загрузка ============

  /** Первичная загрузка. Создаёт файл, если его нет. */
  public void load() {
    plugin.getDataFolder().mkdirs();
    this.current = YamlConfigurations.update(path, AdminToolsConfig.class, props);
    plugin.getLogger().info("Конфиг загружен: " + path.getFileName());
  }

  /** Перечитать с диска. Бросает исключение при ошибке парсинга — ловим в команде. */
  public void reload() {
    this.current = YamlConfigurations.load(path, AdminToolsConfig.class, props);
  }

  /** Записать текущий конфиг в файл. */
  public void save() {
    if (current == null) return;
    YamlConfigurations.save(path, AdminToolsConfig.class, current, props);
  }

  /** Заменить конфиг в памяти + сразу сохранить. */
  public void set(@NotNull AdminToolsConfig cfg) {
    this.current = cfg;
    save();
  }

  // ============ Доступ ============

  public @NotNull AdminToolsConfig get() {
    AdminToolsConfig c = current;
    if (c == null) {
      // На случай, если кто-то обратился до load() — грузим на месте
      synchronized (this) {
        if (current == null) load();
        c = current;
      }
    }
    return c;
  }

  public @NotNull Path path() {
    return path;
  }
}
