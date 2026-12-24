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

package ru.terracraft.core.command;

import module java.base;

import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.inventory.MenuType;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.impl.*;
import ru.terracraft.core.lang.LangKey;

/**
 * Регистрация всех команд TerraCore через нативный Paper Brigadier ({@code
 * LifecycleEvents.COMMANDS} → {@link Commands}).
 *
 * <p>Внимание: некоторые команды перекрывают ванильные ({@code /give}, {@code /list}, {@code
 * /time}, {@code /weather}, {@code /gamemode}, {@code /enchant}, {@code /ext}) — плагин
 * регистрирует их в общем диспетчере Brigadier, и его узлы имеют приоритет.
 *
 * <p><b>Изоляция падений:</b> каждая команда описывается через {@link #safe(String, Runnable)} —
 * если одна упадёт, остальные зарегистрируются.
 */
public class CommandRegistrar {

  private final TerraCorePlugin plugin;

  /** Хуки остановки команд, владеющих задачами/сессиями (Compass, Time). */
  private final List<Runnable> shutdownHooks = new ArrayList<>();

  public CommandRegistrar(@NotNull TerraCorePlugin plugin) {
    this.plugin = plugin;
  }

  /** Вызывается из onDisable: отменяет задачи и скрывает BossBar-сессии. */
  public void shutdown() {
    for (Runnable hook : shutdownHooks) {
      try {
        hook.run();
      } catch (Exception e) {
        plugin.getLogger().warning("Command shutdown hook failed: " + e.getMessage());
      }
    }
    shutdownHooks.clear();
    Cmd.clear();
  }

  private void onShutdown(@NotNull Runnable hook) {
    shutdownHooks.add(hook);
  }

  /**
   * Описать все команды и установить их в Brigadier. Вызывается из обработчика {@code
   * LifecycleEvents.COMMANDS}.
   */
  public void registerAll(@NotNull Commands registrar) {
    Cmd.begin(plugin);
    registerCore();
    registerStates();
    registerPlayerStats();
    registerItems();
    registerWorld();
    registerWorkstations();
    registerWeatherTime();
    registerMovement();
    registerPlayerActions();
    registerInfo();
    registerMail();
    Cmd.install(plugin, registrar);
  }

  // ============ Изоляция ============

  /**
   * Регистрирует команду в try/catch — одна упавшая не ломает остальные.
   *
   * @param name имя команды (для лога)
   * @param action регистратор
   */
  private void safe(@NotNull String name, @NotNull Runnable action) {
    try {
      action.run();
    } catch (Throwable e) {
      plugin
          .getLogger()
          .severe(
              "Failed to register command '"
                  + name
                  + "': "
                  + e.getClass().getSimpleName()
                  + ": "
                  + e.getMessage());
      e.printStackTrace();
    }
  }

  // ============ Группы ============

  private void registerCore() {
    safe("terracore", () -> new TerraCoreCommand(plugin).register());
  }

  private void registerStates() {
    safe("god", () -> new GodCommand(plugin).register());
    safe("fly", () -> new FlyCommand(plugin).register());
    safe("vanish", () -> new VanishCommand(plugin).register());
    safe("afk", () -> new AfkCommand(plugin).register()); // ← NEW
  }

  private void registerPlayerStats() {
    safe("heal", () -> new HealCommand(plugin).register());
    safe("feed", () -> new FeedCommand(plugin).register());
    safe("speed", () -> new SpeedCommand(plugin).register());
  }

  private void registerItems() {
    safe("repair", () -> new RepairCommand(plugin).register());
    safe("enchant", () -> new EnchantCommand(plugin).register());
    safe("give", () -> new GiveCommand(plugin).register());
    safe("hat", () -> new HatCommand(plugin).register());
    safe("more", () -> new MoreCommand(plugin).register());
    safe("skull", () -> new SkullCommand(plugin).register());
    safe("tree", () -> new TreeCommand(plugin).register());
    safe("itemname", () -> new ItemNameCommand(plugin).register());
    safe("itemlore", () -> new ItemLoreCommand(plugin).register());
    safe("clear", () -> new ClearCommand(plugin).register());
  }

  private void registerWorld() {
    safe("gamemode", () -> new GamemodeCommand(plugin).register());
    safe("spawnmob", () -> new SpawnMobCommand(plugin).register());
    safe("enderchest", () -> new EnderchestCommand(plugin).register());
  }

  /**
   * Все верстаки — через один {@link WorkstationCommand}. Права: {@code terracraft.core.<name>}.
   * Кулдаун: {@code cooldowns.workbench}. Миры: {@code worlds.workbenchDisabledWorlds}.
   */
  private void registerWorkstations() {
    safe(
        "workbench",
        () ->
            new WorkstationCommand(
                    plugin,
                    "workbench",
                    "wb",
                    MenuType.CRAFTING,
                    LangKey.WORKBENCH_OPENED,
                    LangKey.WORKBENCH_TITLE)
                .register());
    safe(
        "anvil",
        () ->
            new WorkstationCommand(
                    plugin,
                    "anvil",
                    null,
                    MenuType.ANVIL,
                    LangKey.ANVIL_OPENED,
                    LangKey.ANVIL_TITLE)
                .register());
    safe(
        "loom",
        () ->
            new WorkstationCommand(
                    plugin, "loom", null, MenuType.LOOM, LangKey.LOOM_OPENED, LangKey.LOOM_TITLE)
                .register());
    safe(
        "grindstone",
        () ->
            new WorkstationCommand(
                    plugin,
                    "grindstone",
                    null,
                    MenuType.GRINDSTONE,
                    LangKey.GRINDSTONE_OPENED,
                    LangKey.GRINDSTONE_TITLE)
                .register());
    safe(
        "stonecutter",
        () ->
            new WorkstationCommand(
                    plugin,
                    "stonecutter",
                    "stonecut",
                    MenuType.STONECUTTER,
                    LangKey.STONECUTTER_OPENED,
                    LangKey.STONECUTTER_TITLE)
                .register());
    safe(
        "smithingtable",
        () ->
            new WorkstationCommand(
                    plugin,
                    "smithingtable",
                    "smithing",
                    MenuType.SMITHING,
                    LangKey.SMITHINGTABLE_OPENED,
                    LangKey.SMITHINGTABLE_TITLE)
                .register());
  }

  private void registerWeatherTime() {
    safe("weather", () -> new WeatherCommand(plugin).register());
    safe(
        "time",
        () -> {
          TimeCommand cmd = new TimeCommand(plugin);
          cmd.register();
          onShutdown(cmd::shutdown);
        });
    safe("ptime", () -> new PTimeCommand(plugin).register());
    safe("pweather", () -> new PWeatherCommand(plugin).register());
  }

  private void registerMovement() {
    safe("top", () -> new TopCommand(plugin).register());
    safe("jump", () -> new JumpCommand(plugin).register());
  }

  private void registerPlayerActions() {
    safe("ext", () -> new ExtCommand(plugin).register());
    safe("suicide", () -> new SuicideCommand(plugin).register());
    safe("burn", () -> new BurnCommand(plugin).register());
    safe("ice", () -> new IceCommand(plugin).register());
  }

  private void registerInfo() {
    safe("gc", () -> new GcCommand(plugin).register());
    safe("getpos", () -> new GetPosCommand(plugin).register());
    safe("depth", () -> new DepthCommand(plugin).register());
    safe(
        "compass",
        () -> {
          CompassCommand cmd = new CompassCommand(plugin);
          cmd.register();
          onShutdown(cmd::shutdown);
        });
    safe("whois", () -> new WhoisCommand(plugin).register());
    safe("near", () -> new NearCommand(plugin).register());
    safe("seen", () -> new SeenCommand(plugin).register());
    safe("list", () -> new ListCommand(plugin).register());
    safe("ping", () -> new PingCommand(plugin).register());
  }

  private void registerMail() {
    safe("mail", () -> new MailCommand(plugin).register());
  }
}
