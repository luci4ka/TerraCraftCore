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

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.PlayerProfileListResolver;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Описание аргумента команды (обёртка над Brigadier {@link ArgumentType}).
 *
 * <p>Два вида:
 *
 * <ul>
 *   <li><b>Типизированный аргумент</b> — {@link #word}, {@link #integer}, {@link #greedy}, {@link
 *       #itemStack}, {@link #playerProfiles}: значение парсится Brigadier;
 *   <li><b>Литеральный</b> — {@link #literal}, {@link #literals}: набор фиксированных слов, каждое
 *       из которых становится отдельной веткой дерева и подставляется в {@code args} под именем
 *       аргумента.
 * </ul>
 *
 * @param <T> тип значения аргумента
 */
public final class Arg<T> {

  /** Brigadier-тип «greedy string» с поддержкой пользовательских саггестов. */
  private static final class GreedyType implements ArgumentType<String> {
    private static final ArgumentType<String> DELEGATE = StringArgumentType.greedyString();

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
      return DELEGATE.parse(reader);
    }
  }

  private final String name;
  private final @Nullable ArgumentType<T> type;
  private final @Nullable List<String> literals;
  private final @Nullable SuggestionProvider<CommandSourceStack> suggestions;

  private Arg(
      @NotNull String name,
      @Nullable ArgumentType<T> type,
      @Nullable List<String> literals,
      @Nullable SuggestionProvider<CommandSourceStack> suggestions) {
    this.name = name;
    this.type = type;
    this.literals = literals;
    this.suggestions = suggestions;
  }

  // ============ Типизированные аргументы ============

  public static <T> @NotNull Arg<T> of(@NotNull String name, @NotNull ArgumentType<T> type) {
    return new Arg<>(name, type, null, null);
  }

  /** Одно слово (имена, ключи, пресеты). */
  public static @NotNull Arg<String> word(@NotNull String name) {
    return of(name, StringArgumentType.word());
  }

  /** Вся оставшаяся строка (сообщения, произвольный текст). */
  public static @NotNull Arg<String> greedy(@NotNull String name) {
    return of(name, new GreedyType());
  }

  /** Целое число в диапазоне {@code [min, max]}. */
  public static @NotNull Arg<Integer> integer(@NotNull String name, int min, int max) {
    return of(name, IntegerArgumentType.integer(min, max));
  }

  /** Целое число {@code >= min}. */
  public static @NotNull Arg<Integer> integer(@NotNull String name, int min) {
    return of(name, IntegerArgumentType.integer(min));
  }

  /** Предмет (ванильный парсер `minecraft:diamond` и т.п.). */
  public static @NotNull Arg<ItemStack> itemStack(@NotNull String name) {
    return of(name, ArgumentTypes.itemStack());
  }

  /** Игровой профиль по имени (онлайн и офлайн, с саггестами). */
  public static @NotNull Arg<PlayerProfileListResolver> playerProfiles(@NotNull String name) {
    return of(name, ArgumentTypes.playerProfiles());
  }

  // ============ Литеральные аргументы ============

  /** Одно фиксированное слово; в {@code args} попадает под ключом {@code literal}. */
  public static @NotNull Arg<String> literal(@NotNull String literal) {
    return new Arg<>(literal, null, List.of(literal), null);
  }

  /** Набор фиксированных слов; совпавшее слово попадает в {@code args} под ключом {@code name}. */
  public static @NotNull Arg<String> literals(@NotNull String name, @NotNull String... values) {
    if (values.length == 0) {
      throw new IllegalArgumentException("literals(): пустой список значений для " + name);
    }
    return new Arg<>(name, null, List.of(values), null);
  }

  // ============ Саггесты ============

  public @NotNull Arg<T> suggests(@NotNull SuggestionProvider<CommandSourceStack> provider) {
    return new Arg<>(name, type, literals, provider);
  }

  // ============ Геттеры ============

  public @NotNull String name() {
    return name;
  }

  public @Nullable ArgumentType<T> type() {
    return type;
  }

  public boolean isLiteral() {
    return literals != null;
  }

  public @Nullable List<String> literals() {
    return literals;
  }

  public @Nullable SuggestionProvider<CommandSourceStack> suggestions() {
    return suggestions;
  }
}
