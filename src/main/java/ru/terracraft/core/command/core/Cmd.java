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

package ru.terracraft.core.command.core;

import module java.base;

import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.resolvers.ArgumentResolver;
import java.util.logging.Level;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.lang.LangKey;

/**
 * Декларативный построитель команд поверх нативного Paper Brigadier ({@link Commands} + {@code
 * LifecycleEvents.COMMANDS}).
 *
 * <p>Использование:
 *
 * <pre>{@code
 * new Cmd("heal")
 *     .aliases("h")
 *     .permission("terracraft.core.heal")
 *     .executesPlayer((player, args) -> heal(player, player))
 *     .register();
 * }</pre>
 *
 * <p>Команды с одинаковым корневым именем, зарегистрированные несколько раз (например, «себе» и
 * «другим» с разными правами), <b>сливаются в одно дерево</b>. Права ставятся Brigadier-предикатом
 * {@code requires} на узел команды и наследуются вложенными ветвями.
 *
 * <p>Реальная регистрация в Brigadier выполняется один раз в {@link #install} (внутри обработчика
 * {@code LifecycleEvents.COMMANDS}); {@link #register()} лишь накапливает описание.
 */
public final class Cmd {

  /** Исполнитель команды (любой {@link CommandSender}). */
  @FunctionalInterface
  public interface SenderFn {
    void run(@NotNull CommandSender sender, @NotNull CmdArgs args) throws CommandSyntaxException;
  }

  /** Исполнитель команды, доступной только игроку. */
  @FunctionalInterface
  public interface PlayerFn {
    void run(@NotNull Player player, @NotNull CmdArgs args) throws CommandSyntaxException;
  }

  // ============ Описание команды ============

  private final String name;
  private final List<String> aliases = new ArrayList<>();
  private String permission;
  private final List<Arg<?>> required = new ArrayList<>();
  private final List<Arg<?>> optional = new ArrayList<>();
  private final List<Cmd> subs = new ArrayList<>();
  private SenderFn senderFn;
  private PlayerFn playerFn;

  public Cmd(@NotNull String name) {
    this.name = name;
  }

  public @NotNull Cmd aliases(@NotNull String... aliases) {
    this.aliases.addAll(List.of(aliases));
    return this;
  }

  public @NotNull Cmd permission(@NotNull String permission) {
    this.permission = permission;
    return this;
  }

  public @NotNull Cmd arguments(@NotNull Arg<?>... args) {
    this.required.addAll(List.of(args));
    return this;
  }

  public @NotNull Cmd optional(@NotNull Arg<?>... args) {
    this.optional.addAll(List.of(args));
    return this;
  }

  public @NotNull Cmd subcommand(@NotNull Cmd sub) {
    this.subs.add(sub);
    return this;
  }

  public @NotNull Cmd executes(@NotNull SenderFn fn) {
    this.senderFn = fn;
    return this;
  }

  public @NotNull Cmd executesPlayer(@NotNull PlayerFn fn) {
    this.playerFn = fn;
    return this;
  }

  /** Запомнить описание; в Brigadier всё уедет в {@link #install}. */
  public void register() {
    TerraCorePlugin p = plugin;
    if (p == null) {
      throw new IllegalStateException("Cmd.begin(plugin) не вызван");
    }
    TreeNode root = ROOTS.computeIfAbsent(name, _ -> new TreeNode(name, null, null, null, null));
    root.aliases.addAll(aliases);
    insert(this, root);
  }

  // ============ Реестр ============

  private static TerraCorePlugin plugin;
  private static final Map<String, TreeNode> ROOTS = new LinkedHashMap<>();

  /** Начать накопление команд (сбрасывает предыдущий набор). */
  public static void begin(@NotNull TerraCorePlugin plugin) {
    Cmd.plugin = plugin;
    ROOTS.clear();
  }

  /**
   * Сбросить статическое состояние (вызывается при выключении плагина, чтобы не держать ссылку на
   * старый экземпляр TerraCorePlugin).
   */
  public static void clear() {
    ROOTS.clear();
    Cmd.plugin = null;
  }

  /** Собрать дерево и зарегистрировать все команды в Brigadier. */
  public static void install(@NotNull TerraCorePlugin plugin, @NotNull Commands commands) {
    Cmd.plugin = plugin;
    for (var entry : ROOTS.entrySet()) {
      TreeNode root = entry.getValue();
      LiteralArgumentBuilder<CommandSourceStack> builder = Commands.literal(entry.getKey());
      apply(builder, root);
      commands.register(builder.build(), null, List.copyOf(root.aliases));
    }
    ROOTS.clear();
  }

  // ============ Дерево ============

  private static final class TreeNode {
    final @Nullable String literal; // не null для литеральных узлов
    final @Nullable Arg<?> arg; // не null для типизированных аргументов
    final @Nullable String bindKey; // ключ в CmdArgs (для литеральных аргументов)
    final @Nullable String bindValue;
    final @Nullable TreeNode parent;

    String permission;
    SenderFn senderFn;
    PlayerFn playerFn;

    final Map<String, TreeNode> children = new LinkedHashMap<>();
    final List<String> aliases = new ArrayList<>();

    TreeNode(
        @Nullable String literal,
        @Nullable Arg<?> arg,
        @Nullable String bindKey,
        @Nullable String bindValue,
        @Nullable TreeNode parent) {
      this.literal = literal;
      this.arg = arg;
      this.bindKey = bindKey;
      this.bindValue = bindValue;
      this.parent = parent;
    }
  }

  private static void insert(@NotNull Cmd cmd, @NotNull TreeNode base) {
    // Право команды ставится на её корневой узел и наследуется вложенными ветвями
    // (Brigadier requires). При слиянии нескольких регистраций — приоритет у первой.
    if (cmd.permission != null && base.permission == null) {
      base.permission = cmd.permission;
    }

    List<Arg<?>> chain = new ArrayList<>(cmd.required.size() + cmd.optional.size());
    chain.addAll(cmd.required);
    chain.addAll(cmd.optional);
    int requiredCount = cmd.required.size();

    List<TreeNode> level = List.of(base);
    for (int i = 0; i < chain.size(); i++) {
      if (i >= requiredCount) {
        attachExecutor(level, cmd); // можно остановиться перед опциональным аргументом
      }
      level = step(level, chain.get(i));
    }
    attachExecutor(level, cmd);

    for (Cmd sub : cmd.subs) {
      TreeNode child =
          base.children.computeIfAbsent(
              "lit:" + sub.name, _ -> new TreeNode(sub.name, null, null, null, base));
      insert(sub, child);
    }
  }

  private static void attachExecutor(@NotNull List<TreeNode> nodes, @NotNull Cmd cmd) {
    if (cmd.senderFn == null && cmd.playerFn == null) return;
    for (TreeNode node : nodes) {
      if (node.permission == null) {
        node.permission = cmd.permission;
      }
      if (cmd.playerFn != null) {
        node.playerFn = cmd.playerFn;
      } else {
        node.senderFn = cmd.senderFn;
      }
    }
  }

  private static List<TreeNode> step(@NotNull List<TreeNode> parents, @NotNull Arg<?> arg) {
    List<TreeNode> next = new ArrayList<>();
    if (arg.isLiteral()) {
      for (TreeNode parent : parents) {
        for (String literal : arg.literals()) {
          TreeNode child =
              parent.children.computeIfAbsent(
                  "litarg:" + arg.name() + ":" + literal,
                  _ -> new TreeNode(literal, null, arg.name(), literal, parent));
          next.add(child);
        }
      }
    } else {
      for (TreeNode parent : parents) {
        TreeNode child =
            parent.children.computeIfAbsent(
                "arg:" + arg.name(), _ -> new TreeNode(null, arg, null, null, parent));
        next.add(child);
      }
    }
    return next;
  }

  // ============ Сборка Brigadier ============

  private static void apply(
      @NotNull ArgumentBuilder<CommandSourceStack, ?> builder, @NotNull TreeNode node) {
    if (node.permission != null) {
      String permission = node.permission;
      builder.requires(source -> source.getSender().hasPermission(permission));
    }
    if (node.senderFn != null || node.playerFn != null) {
      builder.executes(context -> execute(context, node));
    }
    for (TreeNode child : node.children.values()) {
      builder.then(buildChild(child));
    }
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  private static ArgumentBuilder<CommandSourceStack, ?> buildChild(@NotNull TreeNode node) {
    if (node.literal != null) {
      LiteralArgumentBuilder<CommandSourceStack> builder = Commands.literal(node.literal);
      apply(builder, node);
      return builder;
    }
    Arg arg = node.arg;
    return buildArgNode(node, arg);
  }

  private static <T> ArgumentBuilder<CommandSourceStack, ?> buildArgNode(
      @NotNull TreeNode node, @NotNull Arg<T> arg) {
    RequiredArgumentBuilder<CommandSourceStack, T> builder =
        Commands.argument(arg.name(), arg.type());
    if (arg.suggestions() != null) {
      builder.suggests(arg.suggestions());
    }
    apply(builder, node);
    return builder;
  }

  // ============ Выполнение ============

  private static int execute(
      @NotNull CommandContext<CommandSourceStack> context, @NotNull TreeNode node)
      throws CommandSyntaxException {
    CommandSender sender = context.getSource().getSender();
    CmdArgs args = buildArgs(context, node);

    try {
      if (node.playerFn != null) {
        if (!(sender instanceof Player player)) {
          plugin.msg().send(sender, LangKey.PLAYER_ONLY);
          return 0;
        }
        node.playerFn.run(player, args);
      } else if (node.senderFn != null) {
        node.senderFn.run(sender, args);
      }
    } catch (CommandSyntaxException e) {
      throw e;
    } catch (RuntimeException e) {
      plugin.getLogger().log(Level.WARNING, "Ошибка выполнения команды /" + rootName(node), e);
      return 0;
    }
    return 1;
  }

  private static @NotNull String rootName(@NotNull TreeNode node) {
    TreeNode n = node;
    while (n.parent != null) n = n.parent;
    return n.literal != null ? n.literal : "?";
  }

  private static @NotNull CmdArgs buildArgs(
      @NotNull CommandContext<CommandSourceStack> context, @NotNull TreeNode node)
      throws CommandSyntaxException {
    List<TreeNode> chain = new ArrayList<>();
    for (TreeNode n = node; n != null; n = n.parent) chain.add(n);
    Collections.reverse(chain);

    Map<String, Object> values = new LinkedHashMap<>();
    for (TreeNode n : chain) {
      if (n.literal != null) {
        if (n.bindKey != null) values.put(n.bindKey, n.bindValue);
      } else if (n.arg != null) {
        Object value = context.getArgument(n.arg.name(), Object.class);
        if (value instanceof ArgumentResolver<?> resolver) {
          value = resolver.resolve(context.getSource());
        }
        values.put(n.arg.name(), value);
      }
    }
    return new CmdArgs(values);
  }
}
