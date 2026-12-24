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

package ru.terracraft.core.command.impl;

import module java.base;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.ServerMetrics;

/**
 * /gc — TPS, память, чанки, сущности, аптайм.
 *
 * <p>Вывод разбит на блоки: Сервер / Память / Мир. Цвет TPS — по порогам (≥19.5 — зелёный, ≥17 —
 * жёлтый, иначе красный).
 */
public class GcCommand {

  public static final String PERM = "terracraft.core.gc";

  /** Порог «хорошего» TPS. */
  private static final double TPS_GOOD = 19.5;

  /** Порог «среднего» TPS. */
  private static final double TPS_MEDIUM = 17.0;

  private final TerraCorePlugin plugin;

  public GcCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("gc")
        .aliases("lag", "tps", "mem")
        .permission(PERM)
        .executes((sender, args) -> {
          Locale locale = senderLocale(sender);

          // === Снимок метрик (чанки/сущности — из 5-секундного кэша) ===
          ServerMetrics.Snapshot snap = ServerMetrics.snapshot();
          String tpsStr =
              String.format(
                  Locale.ROOT, "%.2f, %.2f, %.2f", snap.tps1(), snap.tps5(), snap.tps15());
          LangKey tpsKey = pickTpsKey(snap.tps1());

          // === Память ===
          String mb = raw(locale, LangKey.GC_MB);
          String usedStr = snap.usedMb() + " " + mb;
          String maxStr = snap.maxMb() + " " + mb;
          int percent = snap.memoryPercent();

          // === Чанки / сущности ===
          int chunks = snap.chunks();
          int entities = snap.entities();

          // === Аптайм ===
          long uptimeMs = System.currentTimeMillis() - plugin.getStartTime();
          Duration d = Duration.ofMillis(uptimeMs);
          String uptime =
              String.format(
                  Locale.ROOT, "%dh %dm %ds", d.toHours(), d.toMinutesPart(), d.toSecondsPart());

          // === Вывод ===
          plugin.msg().sendRaw(sender, LangKey.GC_HEADER);
          plugin.msg().sendRaw(sender, LangKey.GC_SECTION_SERVER);
          plugin.msg().sendRaw(sender, tpsKey, "value", tpsStr);
          plugin.msg().sendRaw(sender, LangKey.GC_UPTIME, "value", uptime);

          plugin.msg().sendRaw(sender, LangKey.GC_SECTION_MEMORY);
          plugin
              .msg()
              .sendRaw(
                  sender, LangKey.GC_MEMORY, "used", usedStr, "max", maxStr, "percent", percent);
          plugin
              .msg()
              .sendRaw(sender, LangKey.GC_BAR, "bar", memoryBar(percent), "percent", percent);

          plugin.msg().sendRaw(sender, LangKey.GC_SECTION_WORLD);
          plugin.msg().sendRaw(sender, LangKey.GC_CHUNKS, "value", chunks);
          plugin.msg().sendRaw(sender, LangKey.GC_ENTITIES, "value", entities);
          plugin.msg().sendRaw(sender, LangKey.GC_HEADER);
        })
        .register();
  }

  // ============ Пороги TPS ============

  private @NotNull LangKey pickTpsKey(double tps) {
    if (tps >= TPS_GOOD) return LangKey.GC_TPS_GOOD;
    if (tps >= TPS_MEDIUM) return LangKey.GC_TPS_MEDIUM;
    return LangKey.GC_TPS_BAD;
  }

  // ============ Утилиты ============

  /** Визуальная полоска заполнения памяти: 10 сегментов, цвет по порогам. */
  private @NotNull Component memoryBar(int percent) {
    int p = Math.clamp(percent, 0, 100);
    int filled = (int) Math.round(p / 10.0);
    NamedTextColor color =
        p <= 70 ? NamedTextColor.GREEN : (p <= 85 ? NamedTextColor.YELLOW : NamedTextColor.RED);
    return Component.text("█".repeat(filled) + "░".repeat(10 - filled), color);
  }

  private @NotNull Locale senderLocale(@NotNull org.bukkit.command.CommandSender sender) {
    return (sender instanceof org.bukkit.entity.Player p) ? p.locale() : Locale.US;
  }

  private @NotNull String raw(@NotNull Locale locale, @NotNull LangKey key) {
    String s = plugin.lang().raw(locale, key);
    return s != null ? s : key.path();
  }
}
