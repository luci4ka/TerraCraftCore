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

package ru.terracraft.core.util;

import io.papermc.paper.ServerBuildInfo;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;

/**
 * Панель запуска/выключения TerraCore (Adventure-компоненты вместо ANSI-escape).
 *
 * <p>При старте выводит:
 *
 * <ul>
 *   <li>версию, сервер, Java, OS, время загрузки;
 *   <li>компоненты: Storage, Languages, Commands, PlaceholderAPI, bStats, Updater;
 *   <li>статус: ready / with warnings / check log.
 * </ul>
 */
public final class StartupBanner {

  private static final int LINE_WIDTH = 60;

  private StartupBanner() {}

  // ============ STARTUP ============

  public static void printStartup(@NotNull TerraCorePlugin plugin, long elapsedMs, int bStatsId) {
    String version = plugin.getPluginMeta().getVersion();
    String server = serverName();
    String java = System.getProperty("java.version");
    String os = System.getProperty("os.name") + " " + System.getProperty("os.arch");

    log(Component.empty());
    log(dim("  ╭" + "─".repeat(LINE_WIDTH) + "╮"));
    log(
        Component.text("  │  ")
            .append(Component.text("TerraCore", NamedTextColor.AQUA, TextDecoration.BOLD))
            .append(dim("  ·  Admin utilities for Paper")));
    log(dim("  ╰" + "─".repeat(LINE_WIDTH) + "╯"));
    log(Component.empty());

    line("Version", version);
    line("Server", server);
    line("Java", java);
    line("OS", os);
    line("Load time", Math.max(1, elapsedMs) + " ms");
    log(Component.empty());

    // ==== Компоненты ====
    boolean commandsOk = plugin.hasCommands();
    boolean papi = isPluginPresent("PlaceholderAPI");

    boolean storageOk = plugin.storage() != null && plugin.storage().isAvailable();

    String storageDetail;
    if (!storageOk) storageDetail = "not connected — check logs";
    else
      storageDetail =
          plugin.storage().backendName()
              + " ("
              + plugin.config().get().storage().tablePrefix()
              + ")";
    component("Storage", storageOk, storageDetail);

    boolean langOk = plugin.lang() != null && !plugin.lang().locales().isEmpty();
    String langDetail = langOk ? plugin.lang().locales().size() + " loaded" : "not loaded";
    component("Languages", langOk, langDetail);

    component("Commands", commandsOk, commandsOk ? "registered (Brigadier)" : "not registered");

    component("PlaceholderAPI", papi, papi ? "hook active" : "not installed (optional)");

    boolean bStats = plugin.config().get().integrations().bStats();
    component(
        "bStats",
        bStats,
        bStats
            ? (bStatsId > 0 ? "id=" + bStatsId : "id not set — disabled")
            : "disabled in config");

    boolean updater = plugin.config().get().integrations().updateNotifier();
    component("Updater", updater, updater ? "checking GitHub" : "disabled in config");

    log(Component.empty());
    log(dim("  " + "─".repeat(LINE_WIDTH)));

    // ==== Итог ====
    int warnings = 0;
    if (!storageOk) warnings++;
    if (!langOk) warnings++;
    if (!commandsOk) warnings++;

    if (warnings == 0) {
      log(
          Component.text("  ✓ TerraCore enabled", NamedTextColor.GREEN, TextDecoration.BOLD)
              .append(dim(" — ready.")));
    } else {
      log(
          Component.text(
                  "  ⚠ TerraCore enabled with " + warnings + " warning(s)",
                  NamedTextColor.YELLOW,
                  TextDecoration.BOLD)
              .append(dim(" — check log.")));
    }

    log(dim("  " + "─".repeat(LINE_WIDTH)));
    log(Component.empty());
  }

  // ============ SHUTDOWN ============

  public static void printShutdown(@NotNull TerraCorePlugin plugin, long uptimeMs) {
    printShutdown(plugin, uptimeMs, null);
  }

  /**
   * @param reason причина выключения (например, "server stop", "reload") — опционально.
   */
  public static void printShutdown(
      @NotNull TerraCorePlugin plugin, long uptimeMs, @Nullable String reason) {
    long s = uptimeMs / 1000;
    long m = s / 60;
    long h = m / 60;

    String uptime = String.format("%dh %dm %ds", h, m % 60, s % 60);
    String extra = (reason == null || reason.isBlank()) ? "" : " (" + reason + ")";

    log(Component.empty());
    log(dim("  " + "─".repeat(LINE_WIDTH)));
    log(
        Component.text("  TerraCore disabled", NamedTextColor.YELLOW)
            .append(dim(" — uptime " + uptime + extra)));
    log(dim("  " + "─".repeat(LINE_WIDTH)));
    log(Component.empty());
  }

  // ============ HELPERS ============

  private static @NotNull String serverName() {
    try {
      ServerBuildInfo info = ServerBuildInfo.buildInfo();
      return info.brandName()
          + " "
          + info.asString(ServerBuildInfo.StringRepresentation.VERSION_FULL);
    } catch (Throwable _) {
      return Bukkit.getName() + " " + Bukkit.getVersion();
    }
  }

  private static void line(@NotNull String key, @NotNull String value) {
    log(Component.text("  ").append(dim(pad(key, 14))).append(Component.text(" " + value)));
  }

  private static void component(@NotNull String name, boolean ok, @NotNull String detail) {
    Component icon =
        ok ? Component.text("✓", NamedTextColor.GREEN) : Component.text("✗", NamedTextColor.RED);
    log(
        Component.text("  ")
            .append(icon)
            .append(Component.text(" " + pad(name, 18)))
            .append(dim(detail)));
  }

  private static @NotNull Component dim(@NotNull String text) {
    return Component.text(text, NamedTextColor.DARK_GRAY);
  }

  private static boolean isPluginPresent(@NotNull String name) {
    return Bukkit.getPluginManager().getPlugin(name) != null;
  }

  private static @NotNull String pad(@NotNull String s, int len) {
    if (s.length() >= len) return s;
    return s + " ".repeat(len - s.length());
  }

  private static void log(@NotNull Component message) {
    Bukkit.getConsoleSender().sendMessage(message);
  }
}
