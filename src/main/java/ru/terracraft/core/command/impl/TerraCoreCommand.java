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
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.lang.LangManager;

/**
 * /terracore <reload|info|lang|help>
 *
 * <p>Алиасы: /tc, /terra
 */
public class TerraCoreCommand {

  public static final String PERM_USE = "terracraft.core.use";
  public static final String PERM_RELOAD = "terracraft.core.reload";
  public static final String PERM_INFO = "terracraft.core.info";
  public static final String PERM_LANG = "terracraft.core.lang";

  private final TerraCorePlugin plugin;

  public TerraCoreCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("terracore")
        .aliases("tc", "terra")
        .permission(PERM_USE)
        .executes((sender, args) -> showHelp(sender))
        .subcommand(new Cmd("help").executes((sender, args) -> showHelp(sender)))
        .subcommand(
            new Cmd("reload")
                .permission(PERM_RELOAD)
                .executes((sender, args) -> {
                  try {
                    plugin.reloadAll();
                    plugin.msg().send(sender, LangKey.RELOADED);
                    plugin.msg().logAction(sender, "/terracore reload");
                    if (sender instanceof Player p) plugin.stats().increment(p, "reload");
                  } catch (Exception e) {
                    plugin.msg().send(sender, LangKey.RELOAD_FAILED, "value", e.getMessage());
                    plugin.msg().logAction(sender, "/terracore reload", "result", "failed");
                    plugin.getLogger().warning("Ошибка reload: " + e.getMessage());
                  }
                }))
        .subcommand(
            new Cmd("info")
                .permission(PERM_INFO)
                .executes((sender, args) -> {
                  String version = plugin.getPluginMeta().getVersion();
                  String server = serverName();
                  String authors = String.join(", ", plugin.getPluginMeta().getAuthors());

                  plugin.msg().sendRaw(sender, LangKey.INFO_HEADER);
                  plugin.msg().sendRaw(sender, LangKey.INFO_VERSION, "value", version);
                  plugin.msg().sendRaw(sender, LangKey.INFO_SERVER, "value", server);
                  plugin.msg().sendRaw(sender, LangKey.INFO_AUTHORS, "value", authors);
                  plugin.msg().sendRaw(sender, LangKey.INFO_HEADER);
                }))
        .subcommand(
            new Cmd("lang").permission(PERM_LANG).executes((sender, args) -> showLang(sender)))
        .register();
  }

  // ============ /terracore help ============

  /** Краткая справка по подкомандам: клик — выполнить, наведение — подсказка. */
  private void showHelp(@NotNull CommandSender sender) {
    sender.sendMessage(plugin.msg().componentAny(sender, LangKey.HELP_HEADER));

    if (sender.hasPermission(PERM_RELOAD)) helpEntry(sender, "reload", LangKey.HELP_DESC_RELOAD);
    if (sender.hasPermission(PERM_INFO)) helpEntry(sender, "info", LangKey.HELP_DESC_INFO);
    if (sender.hasPermission(PERM_LANG)) helpEntry(sender, "lang", LangKey.HELP_DESC_LANG);
  }

  private void helpEntry(
      @NotNull CommandSender sender, @NotNull String sub, @NotNull LangKey descKey) {
    String full = "/terracore " + sub;

    Component hover =
        plugin.msg().componentAny(sender, LangKey.HELP_HOVER, "command", "terracore " + sub);
    Component command =
        Component.text(full, NamedTextColor.AQUA)
            .clickEvent(ClickEvent.runCommand(full))
            .hoverEvent(HoverEvent.showText(hover));
    Component description = plugin.msg().componentAny(sender, descKey);

    sender.sendMessage(
        plugin
            .msg()
            .componentAny(
                sender, LangKey.HELP_ENTRY, "command", command, "description", description));
  }

  /** Имя сервера через современный ServerBuildInfo (fallback — Bukkit). */
  private @NotNull String serverName() {
    try {
      var info = io.papermc.paper.ServerBuildInfo.buildInfo();
      return info.brandName()
          + " "
          + info.asString(io.papermc.paper.ServerBuildInfo.StringRepresentation.VERSION_FULL);
    } catch (Throwable _) {
      return Bukkit.getName() + " " + Bukkit.getVersion();
    }
  }

  // ============ /tc lang ============

  private void showLang(@NotNull CommandSender sender) {
    List<LangManager.LocaleStats> stats = plugin.lang().stats();

    plugin.msg().sendRaw(sender, LangKey.INFO_HEADER);
    sender.sendMessage(
        Component.text("Загруженные локали: " + stats.size()).color(NamedTextColor.GRAY));

    for (LangManager.LocaleStats s : stats) {
      String tag = s.locale().toLanguageTag();
      String type = s.builtin() ? "built-in" : "custom";
      int percent = s.percentComplete();

      NamedTextColor color =
          s.missingKeys() == 0
              ? NamedTextColor.GREEN
              : (percent >= 80 ? NamedTextColor.YELLOW : NamedTextColor.RED);

      String icon = s.missingKeys() == 0 ? "✔" : "⚠";

      Component line =
          Component.text()
              .append(Component.text("  " + icon + " ", color))
              .append(Component.text(tag, NamedTextColor.WHITE))
              .append(Component.text(" · ", NamedTextColor.DARK_GRAY))
              .append(Component.text(type, NamedTextColor.GRAY))
              .append(Component.text(" · ", NamedTextColor.DARK_GRAY))
              .append(Component.text(percent + "%", color))
              .append(
                  Component.text(
                      " (" + (s.totalKeys() - s.missingKeys()) + "/" + s.totalKeys() + ")",
                      NamedTextColor.DARK_GRAY))
              .build();

      sender.sendMessage(line);

      // Если missing — показать первые 5
      if (s.missingKeys() > 0) {
        List<String> missing = plugin.lang().missingKeys(s.locale());
        int show = Math.min(5, missing.size());
        String preview = String.join(", ", missing.subList(0, show));
        if (missing.size() > show) preview += ", … (+" + (missing.size() - show) + ")";

        sender.sendMessage(Component.text("      " + preview, NamedTextColor.DARK_GRAY));
      }
    }

    plugin.msg().sendRaw(sender, LangKey.INFO_HEADER);
  }
}
