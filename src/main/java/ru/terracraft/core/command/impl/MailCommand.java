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

import com.destroystokyo.paper.profile.PlayerProfile;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.storage.MailService;
import ru.terracraft.core.util.Tasks;

/**
 * /mail — внутренняя почта.
 *
 * <pre>
 *   /mail send &lt;player&gt; &lt;message&gt;
 *   /mail inbox
 *   /mail read &lt;id&gt;
 *   /mail clear
 *   /mail unread
 * </pre>
 *
 * <p>Все обращения к БД асинхронные; ответ игроку отправляется после завершения запроса в главном
 * потоке.
 */
public class MailCommand {

  public static final String PERM = "terracraft.core.mail";
  public static final String PERM_CLEAR = "terracraft.core.mail.clear";
  public static final String PERM_OTHERS = "terracraft.core.mail.others";

  private static final int INBOX_LIMIT = 10;

  private final TerraCorePlugin plugin;

  public MailCommand(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  public void register() {
    new Cmd("mail")
        .permission(PERM)
        .subcommand(sendCmd())
        .subcommand(inboxCmd())
        .subcommand(readCmd())
        .subcommand(clearCmd())
        .subcommand(unreadCmd())
        .register();
  }

  // ============ /mail send <player> <message> ============

  private @NotNull Cmd sendCmd() {
    return new Cmd("send")
        .arguments(Arg.playerProfiles("player"))
        .arguments(Arg.greedy("message"))
        .executesPlayer((player, args) -> {
          @SuppressWarnings("unchecked")
          Collection<PlayerProfile> profiles = (Collection<PlayerProfile>) args.get("player");
          String message = ((String) args.get("message")).trim();

          if (profiles == null || profiles.isEmpty()) {
            plugin.msg().send(player, LangKey.PLAYER_NOT_FOUND, "player", "?");
            return;
          }

          PlayerProfile profile = profiles.iterator().next();
          UUID targetUuid = profile.getId();
          String targetName = profile.getName() != null ? profile.getName() : "?";

          if (targetUuid.equals(player.getUniqueId())) {
            plugin.msg().send(player, LangKey.MAIL_SELF);
            return;
          }
          if (!player.hasPermission(PERM_OTHERS)) {
            plugin.msg().send(player, LangKey.NO_PERMISSION);
            return;
          }
          if (message.isEmpty()) {
            plugin.msg().send(player, LangKey.INVALID_ARGUMENT, "value", "message");
            return;
          }
          if (message.length() > MailService.MAX_LENGTH) {
            plugin.msg().send(player, LangKey.MAIL_TOO_LONG, "value", MailService.MAX_LENGTH);
            return;
          }

          plugin
              .mail()
              .sendAsync(targetUuid, player.getUniqueId(), player.getName(), message)
              .thenAccept(ok ->
                  Tasks.sync(
                      plugin,
                      () -> {
                        if (!player.isOnline()) return;
                        if (!ok) {
                          plugin.msg().send(player, LangKey.STORAGE_UNAVAILABLE);
                          return;
                        }

                        plugin.msg().send(player, LangKey.MAIL_SENT, "player", targetName);
                        plugin
                            .msg()
                            .logAction(
                                player, "/mail send", "to", targetName, "len", message.length());

                        // Если получатель онлайн — уведомить сразу
                        Player online = Bukkit.getPlayer(targetUuid);
                        if (online != null) {
                          plugin
                              .mail()
                              .unreadCountAsync(targetUuid)
                              .thenAccept(count ->
                                  Tasks.sync(
                                      plugin,
                                      () -> {
                                        if (online.isOnline()) {
                                          plugin
                                              .msg()
                                              .send(online, LangKey.MAIL_RECEIVED, "value", count);
                                        }
                                      }));
                        }
                      }));
        });
  }

  // ============ /mail inbox ============

  private @NotNull Cmd inboxCmd() {
    return new Cmd("inbox")
        .executesPlayer((player, args) -> showInbox(player, player.getUniqueId()));
  }

  // ============ /mail read <id> ============

  private @NotNull Cmd readCmd() {
    return new Cmd("read")
        .arguments(Arg.integer("id", 1))
        .executesPlayer((player, args) -> {
          int idInt = (int) args.get("id");
          long id = idInt;

          plugin
              .mail()
              .findAsync(player.getUniqueId(), id)
              .thenAccept(entry ->
                  Tasks.sync(
                      plugin,
                      () -> {
                        if (!player.isOnline()) return;
                        if (entry == null) {
                          plugin.msg().send(player, LangKey.MAIL_NOT_FOUND, "value", id);
                          return;
                        }

                        if (!entry.read()) {
                          plugin.mail().markReadAsync(entry.id(), player.getUniqueId());
                        }

                        plugin
                            .msg()
                            .sendRaw(
                                player,
                                LangKey.MAIL_INBOX_ENTRY,
                                "id",
                                entry.id(),
                                "player",
                                entry.senderName(),
                                "time",
                                formatTime(entry.sentAt()),
                                "message",
                                entry.message());
                      }));
        });
  }

  // ============ /mail clear ============

  private @NotNull Cmd clearCmd() {
    return new Cmd("clear")
        .permission(PERM_CLEAR)
        .executesPlayer((player, args) -> {
          plugin
              .mail()
              .clearReadAsync(player.getUniqueId())
              .thenAccept(deleted ->
                  Tasks.sync(
                      plugin,
                      () -> {
                        if (!player.isOnline()) return;
                        if (deleted < 0) {
                          plugin.msg().send(player, LangKey.STORAGE_UNAVAILABLE);
                          return;
                        }
                        plugin.msg().send(player, LangKey.MAIL_CLEARED, "value", deleted);
                        plugin.msg().logAction(player, "/mail clear", "removed", deleted);
                      }));
        });
  }

  // ============ /mail unread ============

  private @NotNull Cmd unreadCmd() {
    return new Cmd("unread")
        .executesPlayer((player, args) -> {
          plugin
              .mail()
              .unreadCountAsync(player.getUniqueId())
              .thenAccept(count ->
                  Tasks.sync(
                      plugin,
                      () -> {
                        if (!player.isOnline()) return;
                        plugin.msg().send(player, LangKey.MAIL_RECEIVED, "value", count);
                      }));
        });
  }

  // ============ Показ inbox ============

  private void showInbox(@NotNull Player player, @NotNull UUID owner) {
    plugin
        .mail()
        .inboxAsync(owner, INBOX_LIMIT)
        .thenAccept(list ->
            Tasks.sync(
                plugin,
                () -> {
                  if (!player.isOnline()) return;

                  plugin.msg().sendRaw(player, LangKey.MAIL_INBOX_HEADER);
                  if (list.isEmpty()) {
                    plugin.msg().sendRaw(player, LangKey.MAIL_INBOX_EMPTY);
                    plugin.msg().sendRaw(player, LangKey.MAIL_INBOX_HEADER);
                    return;
                  }

                  for (MailService.MailEntry e : list) {
                    plugin
                        .msg()
                        .sendRaw(
                            player,
                            LangKey.MAIL_INBOX_ENTRY,
                            "id",
                            e.id(),
                            "player",
                            e.senderName(),
                            "time",
                            formatTime(e.sentAt()),
                            "message",
                            e.message());
                  }
                  plugin.msg().sendRaw(player, LangKey.MAIL_INBOX_HEADER);
                }));
  }

  // ============ Утилиты ============

  private @NotNull String formatTime(long millis) {
    long diff = System.currentTimeMillis() - millis;
    if (diff < 0) diff = 0;

    Duration d = Duration.ofMillis(diff);
    long days = d.toDays();
    long hours = d.toHoursPart();
    long minutes = d.toMinutesPart();

    if (days > 0) return days + "d " + hours + "h";
    if (hours > 0) return hours + "h " + minutes + "m";
    if (minutes > 0) return minutes + "m";
    return "<1m";
  }
}
