package ru.terracraft.core.command.impl;

import org.bukkit.GameRules;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.util.Args;
import ru.terracraft.core.command.util.WorldResolver;
import ru.terracraft.core.config.AdminToolsConfig;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;
import ru.terracraft.core.command.core.CmdArgs;

import module java.base;

public class TimeCommand {

    public static final String PERM        = "terracraft.core.time";
    public static final String PERM_ALL    = "terracraft.core.time.all";
    public static final String PERM_FREEZE = "terracraft.core.time.freeze";
    public static final String PERM_SMOOTH = "terracraft.core.time.smooth";

    private static final int MIN_TICKS = 0;
    private static final int MAX_TICKS = 24000;

    /** Жёсткий предел аргумента seconds (валидация по конфигу — в рантайме, /tc reload учитывается). */
    private static final int SMOOTH_SECONDS_HARD_LIMIT = 3600;

    private static final String[] PRESETS = {
            "day", "noon", "night", "midnight", "dawn", "dusk"
    };

    private final TerraCorePlugin plugin;
    private final Map<World, ScheduledTask> smoothTasks = new ConcurrentHashMap<>();

    public TimeCommand(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        // /time <preset> [instant] [world|all]
        new Cmd("time")
                .permission(PERM)
                .arguments(Arg.literals("preset", PRESETS))
                .optional(Arg.literal("instant"))
                .optional(Args.worldArg("world"))
                .executes((sender, args) -> {
                    String preset = (String) args.get("preset");
                    Long ticks = presetToTicks(preset);
                    if (ticks == null) {
                        plugin.msg().send(sender, LangKey.INVALID_ARGUMENT, "value", preset);
                        return;
                    }
                    boolean instant = args.get("instant") != null;
                    setTime(sender, ticks, worldArg(args), !instant);
                })
                .register();

        // /time set <preset|ticks> [instant] [world]
        new Cmd("time")
                .permission(PERM)
                .arguments(Arg.literal("set"))
                .arguments(valueArgument())
                .optional(Arg.literal("instant"))
                .optional(Args.worldArg("world"))
                .executes((sender, args) -> {
                    String raw = (String) args.get("value");
                    Long ticks = parseTimeValue(raw);
                    if (ticks == null) {
                        plugin.msg().send(sender, LangKey.INVALID_ARGUMENT, "value", raw);
                        return;
                    }
                    boolean instant = args.get("instant") != null;
                    setTime(sender, ticks, worldArg(args), !instant);
                })
                .register();

        // /time smooth <preset|ticks> [seconds] [world]
        new Cmd("time")
                .permission(PERM_SMOOTH)
                .arguments(Arg.literal("smooth"))
                .arguments(valueArgument())
                .optional(Arg.integer("seconds", 1, SMOOTH_SECONDS_HARD_LIMIT))
                .optional(Args.worldArg("world"))
                .executes((sender, args) -> {
                    String raw = (String) args.get("value");
                    Long ticks = parseTimeValue(raw);
                    if (ticks == null) {
                        plugin.msg().send(sender, LangKey.INVALID_ARGUMENT, "value", raw);
                        return;
                    }
                    AdminToolsConfig.Time cfg = plugin.config().get().time();
                    int maxSec = Math.max(1, Math.min(cfg.maxSmoothSeconds(), SMOOTH_SECONDS_HARD_LIMIT));
                    int seconds = (int) args.getOrDefault("seconds", Math.min(cfg.defaultSmoothSeconds(), maxSec));
                    if (seconds > maxSec) {
                        plugin.msg().send(sender, LangKey.INVALID_ARGUMENT,
                                "value", seconds + " (max " + maxSec + ")");
                        return;
                    }
                    setTime(sender, ticks, worldArg(args), true, seconds);
                })
                .register();

        // /time add <ticks> [world]
        new Cmd("time")
                .permission(PERM)
                .arguments(Arg.literal("add"))
                .arguments(Arg.integer("ticks", -MAX_TICKS, MAX_TICKS))
                .optional(Args.worldArg("world"))
                .executes((sender, args) -> {
                    int ticks = (int) args.get("ticks");
                    String worldArg = worldArg(args);

                    if (isAll(worldArg) && !sender.hasPermission(PERM_ALL)) {
                        plugin.msg().send(sender, LangKey.NO_PERMISSION);
                        return;
                    }

                    List<World> worlds = WorldResolver.resolve(sender, worldArg);
                    if (worlds == null) {
                        plugin.msg().send(sender, LangKey.INVALID_ARGUMENT,
                                "value", worldArg == null ? "world" : worldArg);
                        return;
                    }
                    final List<World> targets = worlds;
                    Tasks.sync(plugin, () -> {
                        for (World w : targets) {
                            cancelSmoothTime(w);
                            w.setTime(w.getTime() + ticks);
                        }
                    });
                    plugin.msg().send(sender, LangKey.TIME_ADDED, "value", ticks);
                    plugin.msg().sound(sender, Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 1.5f);
                })
                .register();

        // /time freeze <on|off> [world]
        new Cmd("time")
                .permission(PERM_FREEZE)
                .arguments(Arg.literal("freeze"))
                .arguments(Arg.literals("state", "on", "off"))
                .optional(Args.worldArg("world"))
                .executes((sender, args) -> {
                    String state = (String) args.get("state");
                    String worldArg = worldArg(args);
                    boolean freeze = state.equals("on");

                    if (isAll(worldArg) && !sender.hasPermission(PERM_ALL)) {
                        plugin.msg().send(sender, LangKey.NO_PERMISSION);
                        return;
                    }

                    List<World> worlds = WorldResolver.resolve(sender, worldArg);
                    if (worlds == null) {
                        plugin.msg().send(sender, LangKey.INVALID_ARGUMENT,
                                "value", worldArg == null ? "world" : worldArg);
                        return;
                    }
                    final List<World> targets = worlds;
                    Tasks.sync(plugin, () -> {
                        for (World w : targets) {
                            w.setGameRule(GameRules.ADVANCE_TIME, !freeze);
                        }
                    });

                    plugin.msg().send(sender,
                            freeze ? LangKey.TIME_FROZEN : LangKey.TIME_UNFROZEN);
                    plugin.msg().sound(sender, Sound.BLOCK_BEACON_DEACTIVATE, 0.7f, 1.0f);
                })
                .register();
    }

    // ============ Аргумент value (пресеты) ============

    private @NotNull Arg<String> valueArgument() {
        return Arg.word("value").suggests((ctx, builder) -> {
            String current = builder.getRemainingLowerCase();
            for (String preset : PRESETS) {
                if (preset.startsWith(current)) builder.suggest(preset);
            }
            return builder.buildFuture();
        });
    }

    private @Nullable String worldArg(@NotNull CmdArgs args) {
        String raw = (String) args.get("world");
        return (raw == null || raw.isBlank()) ? null : raw;
    }

    private boolean isAll(@Nullable String worldArg) {
        return worldArg != null && worldArg.equalsIgnoreCase("all");
    }

    // ============ Парсинг ============

    private @Nullable Long parseTimeValue(@NotNull String raw) {
        String key = raw.toLowerCase(Locale.ROOT);
        Long preset = presetToTicks(key);
        if (preset != null) return preset;
        try {
            long v = Long.parseLong(key);
            if (v < MIN_TICKS || v > MAX_TICKS) return null;
            return v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private @Nullable Long presetToTicks(@NotNull String preset) {
        return switch (preset.toLowerCase(Locale.ROOT)) {
            case "day"      -> 1000L;
            case "noon"     -> 6000L;
            case "night"    -> 13000L;
            case "midnight" -> 18000L;
            case "dawn"     -> 23000L;
            case "dusk"     -> 12000L;
            default -> null;
        };
    }

    // ============ Применение ============

    private void setTime(@NotNull CommandSender sender,
                         long ticks,
                         String worldArg,
                         boolean smooth) {
        int defaultSec = plugin.config().get().time().defaultSmoothSeconds();
        setTime(sender, ticks, worldArg, smooth, defaultSec);
    }

    private void setTime(@NotNull CommandSender sender,
                         long ticks,
                         String worldArg,
                         boolean smooth,
                         int seconds) {
        if (isAll(worldArg) && !sender.hasPermission(PERM_ALL)) {
            plugin.msg().send(sender, LangKey.NO_PERMISSION);
            return;
        }

        List<World> worlds = WorldResolver.resolve(sender, worldArg);
        if (worlds == null) {
            plugin.msg().send(sender, LangKey.INVALID_ARGUMENT,
                    "value", worldArg == null ? "world" : worldArg);
            return;
        }

        final List<World> targets = worlds;
        // Мутации миров — на глобальном регионе (Folia) / главном потоке (Paper)
        Tasks.sync(plugin, () -> {
            for (World w : targets) {
                if (smooth) {
                    startSmoothTime(w, ticks, seconds * 20L);
                } else {
                    cancelSmoothTime(w);
                    w.setTime(ticks);
                }
            }
        });

        Object worldName = worldArg;
        if (worldName == null) {
            Locale locale = (sender instanceof Player p) ? p.locale() : Locale.US;
            worldName = plugin.lang().raw(locale, LangKey.CURRENT_WORLD) != null
                    ? plugin.lang().component(locale, LangKey.CURRENT_WORLD)
                    : "current";
        }

        plugin.msg().send(sender, LangKey.TIME_SET,
                "world", worldName,
                "value", ticks);
        plugin.msg().sound(sender, Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 1.5f);
    }

    private void startSmoothTime(@NotNull World world,
                                 long targetTicks,
                                 long durationTicks) {
        cancelSmoothTime(world);

        long startTime = world.getTime();
        long delta = targetTicks - startTime;

        if (delta > 12000)  delta -= 24000;
        if (delta < -12000) delta += 24000;

        long finalDelta = delta;
        long totalSteps = Math.max(1L, durationTicks);

        class SmoothStep implements Runnable {
            long step = 0;
            ScheduledTask task;

            @Override
            public void run() {
                if (step >= totalSteps) {
                    world.setTime(targetTicks);
                    smoothTasks.remove(world);
                    Tasks.cancel(task);
                    return;
                }
                step++;
                long current = startTime + (finalDelta * step / totalSteps);
                world.setTime(Math.floorMod(current, 24000L));
            }
        }

        SmoothStep step = new SmoothStep();
        step.task = Tasks.timer(plugin, 1L, 1L, step);
        if (step.task != null) {
            smoothTasks.put(world, step.task);
        }
    }

    /** Остановить все плавные смены времени (выключается при выключении плагина). */
    public void shutdown() {
        for (World world : List.copyOf(smoothTasks.keySet())) {
            cancelSmoothTime(world);
        }
    }

    private void cancelSmoothTime(@NotNull World world) {
        Tasks.cancel(smoothTasks.remove(world));
    }
}
