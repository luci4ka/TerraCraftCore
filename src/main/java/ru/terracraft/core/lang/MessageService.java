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

import module java.base;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.util.Tasks;

public class MessageService {

  private static final MiniMessage MM = MiniMessage.miniMessage();

  /** Ширина кнопок в нативном диалоге подтверждения. */
  private static final int DIALOG_BUTTON_WIDTH = 100;

  private final TerraCorePlugin plugin;
  private final LangManager lang;

  public MessageService(@NotNull TerraCorePlugin plugin, @NotNull LangManager lang) {
    this.plugin = plugin;
    this.lang = lang;
  }

  // ============ Отправка ============

  public void send(@NotNull CommandSender sender, @NotNull LangKey key, Object... kv) {
    Locale locale = localeOf(sender);
    String body = lang.raw(locale, key);
    if (body == null || body.isEmpty()) return;

    String prefix = lang.raw(locale, LangKey.PREFIX);
    Component msg = MM.deserialize((prefix == null ? "" : prefix) + body, Placeholders.of(kv));

    runFor(sender, () -> sender.sendMessage(msg));
  }

  public void sendRaw(@NotNull CommandSender sender, @NotNull LangKey key, Object... kv) {
    Locale locale = localeOf(sender);
    String raw = lang.raw(locale, key);
    if (raw == null || raw.isEmpty()) return;

    Component msg = MM.deserialize(raw, Placeholders.of(kv));
    runFor(sender, () -> sender.sendMessage(msg));
  }

  public @NotNull Component component(@NotNull Player player, @NotNull LangKey key, Object... kv) {
    String raw = lang.raw(player.locale(), key);
    if (raw == null) raw = "<red>?" + key.path() + "?";
    return MM.deserialize(raw, Placeholders.of(kv));
  }

  /**
   * Резолвит {@link LangKey} в {@link Component} по локали сендера. Для {@link Player} — его
   * локаль, иначе {@link Locale#US}.
   *
   * <p>Полезно для мест, где нет {@link Player} (консоль, команды с {@code CommandSender}), но
   * нужен локализованный {@link Component} — например, hover-текст в {@code VanishCommand}.
   */
  public @NotNull Component componentAny(
      @NotNull CommandSender sender, @NotNull LangKey key, Object... kv) {
    Locale locale = localeOf(sender);
    String raw = lang.raw(locale, key);
    if (raw == null) raw = "<red>?" + key.path() + "?";
    return MM.deserialize(raw, Placeholders.of(kv));
  }

  public @NotNull Component componentPrefixed(
      @NotNull Player player, @NotNull LangKey key, Object... kv) {
    return Component.text()
        .append(lang.component(player, LangKey.PREFIX))
        .append(lang.component(player, key, kv))
        .build();
  }

  public @NotNull MiniMessage mini() {
    return MM;
  }

  // ============ Action bar ============

  public void actionBar(@NotNull CommandSender sender, @NotNull LangKey key, Object... kv) {
    if (!(sender instanceof Player player)) {
      send(sender, key, kv);
      return;
    }

    if (!plugin.config().get().feedback().actionBar()) {
      send(sender, key, kv);
      return;
    }

    Locale locale = player.locale();
    String body = lang.raw(locale, key);
    if (body == null || body.isEmpty()) return;

    Component msg = MM.deserialize(body, Placeholders.of(kv));
    runFor(player, () -> player.sendActionBar(msg));
  }

  // ============ Sound ============

  public void sound(
      @NotNull CommandSender sender, @NotNull Sound sound, float volume, float pitch) {
    if (!plugin.config().get().feedback().sounds()) return;
    if (!(sender instanceof Player player)) return;

    runFor(player, () -> player.playSound(player.getLocation(), sound, volume, pitch));
  }

  // ============ Title ============

  public void title(
      @NotNull Player player,
      @NotNull LangKey titleKey,
      @Nullable LangKey subtitleKey,
      Object... kv) {
    String rawTitle = lang.raw(player.locale(), titleKey);
    String rawSub = subtitleKey == null ? null : lang.raw(player.locale(), subtitleKey);

    Component title = MM.deserialize(rawTitle == null ? "" : rawTitle, Placeholders.of(kv));
    Component subtitle =
        rawSub == null ? Component.empty() : MM.deserialize(rawSub, Placeholders.of(kv));

    runFor(
        player,
        () ->
            player.showTitle(
                Title.title(
                    title,
                    subtitle,
                    Title.Times.times(
                        Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500)))));
  }

  // ============ Confirm ============

  /**
   * Подтверждение действия: нативный экран диалога Paper 26.2 ({@link Dialog}), а если он
   * недоступен — кликабельные кнопки в чате.
   */
  public void confirm(
      @NotNull Player player,
      @NotNull LangKey titleKey,
      @NotNull String confirmCmd,
      @NotNull String cancelCmd,
      Object... kv) {
    if (!plugin.config().get().feedback().confirmations()) {
      String cmd = confirmCmd.startsWith("/") ? confirmCmd.substring(1) : confirmCmd;
      runFor(player, () -> player.performCommand(cmd));
      return;
    }

    Locale locale = player.locale();
    String rawHeader = lang.raw(locale, titleKey);
    String rawYes = lang.raw(locale, LangKey.CONFIRM_BUTTON_YES);
    String rawNo = lang.raw(locale, LangKey.CONFIRM_BUTTON_NO);
    String rawYesH = lang.raw(locale, LangKey.CONFIRM_BUTTON_YES_HOVER);
    String rawNoH = lang.raw(locale, LangKey.CONFIRM_BUTTON_NO_HOVER);

    // Fallback: если ключа нет в .lang — игрок всё равно должен увидеть кнопки
    if (rawHeader == null) {
      plugin
          .getLogger()
          .warning("confirm(): нет ключа в .lang для " + titleKey + " — используется fallback.");
      rawHeader = "<yellow>Подтвердите действие:</yellow>";
    }
    if (rawYes == null) rawYes = "<green><bold>[✔ Да]</bold></green>";
    if (rawNo == null) rawNo = "<red><bold>[✘ Нет]</bold></red>";
    // hover'ы — опциональные, без fallback (пустая строка — валидно)

    Component header = MM.deserialize(rawHeader, Placeholders.of(kv));
    Component yesLabel = MM.deserialize(rawYes);
    Component noLabel = MM.deserialize(rawNo);
    Component yesHover = MM.deserialize(rawYesH == null ? "" : rawYesH);
    Component noHover = MM.deserialize(rawNoH == null ? "" : rawNoH);

    String yesCommand = asCommand(confirmCmd);
    String noCommand = asCommand(cancelCmd);

    // 1) Нативный диалог (Paper 1.21.6+ / 26.2)
    Dialog dialog =
        createConfirmDialog(header, yesLabel, yesHover, noLabel, noHover, yesCommand, noCommand);
    if (dialog != null) {
      runFor(player, () -> player.showDialog(dialog));
      return;
    }

    // 2) Fallback — кнопки в чате
    Component yes =
        yesLabel
            .hoverEvent(HoverEvent.showText(yesHover))
            .clickEvent(ClickEvent.runCommand(yesCommand));
    Component no =
        noLabel
            .hoverEvent(HoverEvent.showText(noHover))
            .clickEvent(ClickEvent.runCommand(noCommand));

    Component line =
        Component.text()
            .append(header)
            .append(Component.text(" "))
            .append(yes)
            .append(Component.text(" "))
            .append(no)
            .build();

    runFor(player, () -> player.sendMessage(line));
  }

  private @Nullable Dialog createConfirmDialog(
      @NotNull Component header,
      @NotNull Component yesLabel,
      @NotNull Component yesHover,
      @NotNull Component noLabel,
      @NotNull Component noHover,
      @NotNull String yesCommand,
      @NotNull String noCommand) {
    try {
      return Dialog.create(factory ->
          factory
              .empty()
              .base(
                  DialogBase.builder(header)
                      .canCloseWithEscape(true)
                      .afterAction(DialogBase.DialogAfterAction.CLOSE)
                      .build())
              .type(
                  DialogType.confirmation(
                      ActionButton.create(
                          yesLabel,
                          yesHover,
                          DIALOG_BUTTON_WIDTH,
                          DialogAction.staticAction(ClickEvent.runCommand(yesCommand))),
                      ActionButton.create(
                          noLabel,
                          noHover,
                          DIALOG_BUTTON_WIDTH,
                          DialogAction.staticAction(ClickEvent.runCommand(noCommand))))));
    } catch (Throwable t) {
      plugin.getLogger().warning("Не удалось создать Dialog: " + t);
      return null;
    }
  }

  private static @NotNull String asCommand(@NotNull String cmd) {
    return cmd.startsWith("/") ? cmd : "/" + cmd;
  }

  public void hint(@NotNull Player player, @NotNull LangKey key) {
    Locale locale = player.locale();
    String raw = lang.raw(locale, key);
    if (raw == null || raw.isEmpty()) return;

    Component msg = MM.deserialize(raw);
    runFor(player, () -> player.sendMessage(msg));
  }

  // ============ Внутреннее ============

  /**
   * Выполнить в потоке получателя: для игрока — его региональный поток (Folia: EntityScheduler,
   * Paper: главный поток), для консоли — главный поток.
   */
  private void runFor(@NotNull CommandSender sender, @NotNull Runnable task) {
    if (sender instanceof Player p) {
      Tasks.forPlayer(plugin, p, task);
    } else {
      Tasks.sync(plugin, task);
    }
  }

  private @NotNull Locale localeOf(@NotNull CommandSender sender) {
    return (sender instanceof Player p) ? p.locale() : Locale.US;
  }

  // ============ Логирование ============

  public void logAction(@NotNull CommandSender sender, @NotNull String action, Object... kv) {
    if (!plugin.config().get().general().logAdminActions()) return;

    String who = (sender instanceof Player p) ? p.getName() : "CONSOLE";
    String details = formatKv(kv);
    plugin
        .getLogger()
        .info(
            "[AdminTools] "
                + who
                + " → "
                + action
                + (details.isEmpty() ? "" : " (" + details + ")"));
  }

  private @NotNull String formatKv(Object... kv) {
    if (kv.length == 0) return "";
    if (kv.length % 2 != 0) return "";
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < kv.length; i += 2) {
      if (!sb.isEmpty()) sb.append(", ");
      sb.append(kv[i]).append('=').append(kv[i + 1]);
    }
    return sb.toString();
  }
}
