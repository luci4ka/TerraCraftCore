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

package ru.terracraft.core;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.api.TerraCoreAPI;
import ru.terracraft.api.TerraCoreAPIImpl;
import ru.terracraft.api.TerraCoreAdminAPI;
import ru.terracraft.api.TerraCoreAdminAPIImpl;
import ru.terracraft.core.command.CommandRegistrar;
import ru.terracraft.core.config.ConfigManager;
import ru.terracraft.core.hook.PlaceholderHook;
import ru.terracraft.core.hook.UpdateNotifierHook;
import ru.terracraft.core.lang.LangManager;
import ru.terracraft.core.lang.MessageService;
import ru.terracraft.core.listener.*;
import ru.terracraft.core.manager.*;
import ru.terracraft.core.storage.MailService;
import ru.terracraft.core.storage.PlayerCacheService;
import ru.terracraft.core.storage.StateStore;
import ru.terracraft.core.storage.StatsService;
import ru.terracraft.core.storage.StorageManager;
import ru.terracraft.core.task.AfkTask;
import ru.terracraft.core.task.VanishTask;
import ru.terracraft.core.util.StartupBanner;
import ru.terracraft.core.util.Tasks;

public class TerraCorePlugin extends JavaPlugin {

  private static final int BSTATS_ID = 34839;

  private final long startTime = System.currentTimeMillis();

  private ConfigManager configManager;
  private LangManager langManager;
  private MessageService messageService;

  private StorageManager storageManager;
  private StateStore stateStore;
  private StatsService statsService;
  private PlayerCacheService playerCacheService;
  private MailService mailService;

  private GodManager godManager;
  private FlyManager flyManager;
  private GamemodeManager gamemodeManager;
  private CooldownManager cooldownManager;
  private VanishManager vanishManager;
  private ConfirmManager confirmManager;
  private AfkManager afkManager;

  private VanishTask vanishTask;
  private AfkTask afkTask;
  private CommandRegistrar commandRegistrar;
  private volatile boolean commandsRegistered;
  private TerraCoreAPI api;

  private ScheduledTask cooldownCleanupTask;
  private Metrics metrics;

  @Override
  public void onEnable() {
    long t0 = System.currentTimeMillis();

    // 0. PluginManager — нужен раньше, чем слушатели/команды
    var pm = getServer().getPluginManager();

    // 1. Конфиг
    this.configManager = new ConfigManager(this);
    this.configManager.load();

    // 2. Локализация
    this.langManager = new LangManager(this);
    this.langManager.load();
    this.messageService = new MessageService(this, langManager);

    // 3. Хранилище (JDBC: MariaDB / H2)
    this.storageManager = new StorageManager(this);
    this.storageManager.init();
    this.stateStore = new StateStore(this);
    this.statsService = new StatsService(this);
    this.playerCacheService = new PlayerCacheService(this);
    this.mailService = new MailService(this);

    // 4. Менеджеры
    this.godManager = new GodManager(stateStore);
    this.flyManager = new FlyManager(stateStore);
    this.gamemodeManager = new GamemodeManager(stateStore);
    this.cooldownManager = new CooldownManager(this);
    this.vanishManager = new VanishManager(this, stateStore);
    this.confirmManager = new ConfirmManager(this);
    this.confirmManager.start();
    this.afkManager = new AfkManager(this);

    // 5. Команды — нативный Paper Brigadier через LifecycleEvents.COMMANDS
    this.commandRegistrar = new CommandRegistrar(this);
    getLifecycleManager()
        .registerEventHandler(
            LifecycleEvents.COMMANDS,
            event -> {
              try {
                this.commandRegistrar.registerAll(event.registrar());
                this.commandsRegistered = true;
              } catch (Throwable e) {
                getLogger()
                    .severe(
                        "Failed to register commands: "
                            + e.getClass().getSimpleName()
                            + ": "
                            + e.getMessage());
                e.printStackTrace();
              }
            });

    // 6. Слушатели
    pm.registerEvents(new GodListener(this), this);
    pm.registerEvents(new VanishListener(this), this);
    pm.registerEvents(new PlayerJoinListener(this), this);
    pm.registerEvents(new PlayerQuitListener(this), this);
    pm.registerEvents(new AfkListener(this), this);

    // 7. Задачи
    this.vanishTask = new VanishTask(this);
    this.vanishTask.start();

    // AFK-детект — раз в 30 секунд
    startAfkTask();

    // Периодическая очистка просроченных кулдаунов — период из config.yml
    startCooldownCleanup();

    // 8. PlaceholderAPI hook
    if (pm.getPlugin("PlaceholderAPI") != null) {
      new PlaceholderHook(this).register();
    }

    // 9. bStats
    if (configManager.get().integrations().bStats()) {
      if (BSTATS_ID > 0) {
        try {
          this.metrics = new Metrics(this, BSTATS_ID);
          metrics.addCustomChart(
              new SimplePie(
                  "storage",
                  () ->
                      storageManager.isAvailable()
                          ? storageManager.backendName().toLowerCase()
                          : "disabled"));
          metrics.addCustomChart(
              new SimplePie("commands", () -> commandsRegistered ? "enabled" : "disabled"));
          metrics.addCustomChart(
              new SimplePie("locale_count", () -> String.valueOf(langManager.locales().size())));
          getLogger().info("bStats connected (id=" + BSTATS_ID + ").");
        } catch (IllegalStateException e) {
          String msg = e.getMessage() != null ? e.getMessage() : "not relocated";
          getLogger().info("bStats skipped: " + msg);
        }
      } else {
        getLogger().warning("bStats enabled but BSTATS_ID is not set — metrics disabled.");
      }
    } else {
      getLogger().info("bStats disabled in config.yml.");
    }

    // 10. Update notifier
    if (configManager.get().integrations().updateNotifier()) {
      UpdateNotifierHook.check(this);
    }

    // 11. Регистрация публичного API

    this.api = new TerraCoreAPIImpl(this);
    getServer()
        .getServicesManager()
        .register(TerraCoreAPI.class, api, this, ServicePriority.Normal);

    getLogger().info("TerraCoreAPI registered in ServicesManager.");

    getServer()
        .getServicesManager()
        .register(
            TerraCoreAdminAPI.class, new TerraCoreAdminAPIImpl(this), this, ServicePriority.Normal);
    getLogger().info("TerraCoreAdminAPI registered in ServicesManager.");

    // 12. Красивая панель запуска
    long elapsed = System.currentTimeMillis() - t0;
    StartupBanner.printStartup(this, elapsed, BSTATS_ID);
  }

  @Override
  public void onDisable() {
    long uptime = System.currentTimeMillis() - startTime;

    if (vanishTask != null) vanishTask.stop();
    if (afkTask != null) afkTask.stop();
    Tasks.cancel(cooldownCleanupTask);
    cooldownCleanupTask = null;
    if (confirmManager != null) confirmManager.stop();
    if (commandRegistrar != null) commandRegistrar.shutdown();
    if (metrics != null) {
      metrics.shutdown();
      metrics = null;
    }
    if (storageManager != null) storageManager.close();

    StartupBanner.printShutdown(this, uptime);
  }

  /** Перезагрузка конфига + языков + перезапуск задач с новыми периодами. */
  public void reloadAll() {
    configManager.reload();
    langManager.load();

    if (vanishTask != null) {
      vanishTask.stop();
      vanishTask.start();
    }

    Tasks.cancel(cooldownCleanupTask);
    cooldownCleanupTask = null;
    startCooldownCleanup();

    // AFK-задача — перезапуск (мог измениться timeoutSeconds)
    if (afkTask != null) {
      afkTask.stop();
      afkTask = null;
    }
    startAfkTask();
  }

  /** Запуск задачи очистки кулдаунов с периодом из config.yml. */
  private void startCooldownCleanup() {
    int minutes = configManager.get().cooldowns().cleanupPeriodMinutes();
    if (minutes <= 0) {
      getLogger().info("Cooldown cleanup disabled (cooldowns.cleanupPeriodMinutes = 0).");
      return;
    }
    long periodMs = minutes * 60_000L;
    this.cooldownCleanupTask =
        Tasks.asyncTimer(this, periodMs, periodMs, () -> cooldownManager.cleanupExpired());
    getLogger().info("Cooldown cleanup scheduled every " + minutes + " min.");
  }

  /** Запуск AFK-задачи. */
  private void startAfkTask() {
    int timeout = configManager.get().afk().timeoutSeconds();
    if (timeout <= 0) {
      getLogger().info("AFK detection disabled (afk.timeoutSeconds = 0).");
      return;
    }
    this.afkTask = new AfkTask(this);
    this.afkTask.start();
    getLogger().info("AFK detection scheduled (timeout=" + timeout + "s).");
  }

  // ============ Геттеры ============

  public long getStartTime() {
    return startTime;
  }

  /** Удалось ли зарегистрировать команды в Brigadier. */
  public boolean hasCommands() {
    return commandsRegistered;
  }

  public ConfigManager config() {
    return configManager;
  }

  public LangManager lang() {
    return langManager;
  }

  public MessageService msg() {
    return messageService;
  }

  public StorageManager storage() {
    return storageManager;
  }

  public StateStore states() {
    return stateStore;
  }

  public StatsService stats() {
    return statsService;
  }

  public PlayerCacheService playerCache() {
    return playerCacheService;
  }

  public MailService mail() {
    return mailService;
  }

  public GodManager gods() {
    return godManager;
  }

  public FlyManager fly() {
    return flyManager;
  }

  public GamemodeManager gamemodes() {
    return gamemodeManager;
  }

  public CooldownManager cooldowns() {
    return cooldownManager;
  }

  public VanishManager vanish() {
    return vanishManager;
  }

  public ConfirmManager confirms() {
    return confirmManager;
  }

  public AfkManager afk() {
    return afkManager;
  }

  public @NotNull TerraCoreAPI api() {
    return api;
  }
}
