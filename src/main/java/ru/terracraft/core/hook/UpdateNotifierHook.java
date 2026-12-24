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

package ru.terracraft.core.hook;

import module java.base;

import com.github.ezplugins.updater.UpdateChecker;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;

/**
 * Проверка обновлений через GitHub Releases.
 *
 * <p>Репозиторий задаётся в константах — поменяй под свой.
 *
 * <p>Вызывать в {@code onEnable()}, если {@code config.integrations().updateNotifier() == true}.
 */
public final class UpdateNotifierHook {

  /** GitHub owner/org. */
  private static final String GITHUB_OWNER = "luci4ka";

  /** GitHub repo. */
  private static final String GITHUB_REPO = "TerraCraftCore";

  private UpdateNotifierHook() {}

  public static void check(@NotNull TerraCorePlugin plugin) {
    String currentVersion = plugin.getPluginMeta().getVersion();

    UpdateChecker checker;
    try {
      checker =
          UpdateChecker.builder(GITHUB_OWNER, GITHUB_REPO, currentVersion)
              .timeout(Duration.ofSeconds(8))
              .userAgent("TerraCore/" + currentVersion + " (Paper)")
              .build();
    } catch (Exception e) {
      plugin.getLogger().warning("Не удалось создать UpdateChecker: " + e.getMessage());
      return;
    }

    // Асинхронно — не блокируем старт сервера
    checker
        .checkNowAsync()
        .thenAccept(result -> {
          if (result == null) {
            plugin.getLogger().warning("Проверка обновлений вернула null.");
            return;
          }

          if (result.hasError()) {
            // Безопасно достаём сообщение — getError() может быть пуст
            String msg = result.getError().map(Throwable::getMessage).orElse("неизвестная ошибка");
            plugin.getLogger().warning("Проверка обновлений не удалась: " + msg);
            return;
          }

          if (result.isUpdateAvailable()) {
            String latest = result.getLatestTag().orElse("unknown");
            String url = result.getReleaseUrl().orElse("n/a");

            plugin.getLogger().info("========================================");
            plugin.getLogger().info("Доступна новая версия TerraCore!");
            plugin.getLogger().info("Сейчас: " + currentVersion);
            plugin.getLogger().info("Новая:   " + latest);
            plugin.getLogger().info("Скачать: " + url);
            plugin.getLogger().info("========================================");
          } else {
            plugin.getLogger().info("TerraCore актуален (v" + currentVersion + ").");
          }
        })
        .exceptionally(ex -> {
          // На случай, если CompletableFuture упадёт до thenAccept
          plugin.getLogger().warning("Ошибка проверки обновлений: " + ex.getMessage());
          return null;
        });
  }
}
