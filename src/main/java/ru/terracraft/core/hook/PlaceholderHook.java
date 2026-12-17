package ru.terracraft.core.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.config.AdminToolsConfig;
import ru.terracraft.core.config.CommandKey;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.ServerMetrics;

import module java.base;

/**
 * Внутренний PlaceholderAPI-расширение TerraCore.
 *
 * <p>Плейсхолдеры — см. javadoc в классе, раздел «PAPI».
 *
 * <p>Диспетчер построен на {@code switch} по ключу; тяжёлые серверные метрики
 * ({@code gc_chunks}, {@code gc_entities}) берутся из общего кэша
 * {@link ServerMetrics}.
 *
 * <p>Если PlaceholderAPI нет — этот класс не регистрируется.
 */
public class PlaceholderHook extends PlaceholderExpansion {

    private static final String COOLDOWN_PREFIX     = "cooldown_";
    private static final String COOLDOWN_RAW_SUFFIX = "_raw";

    // Пороги TPS (как в GcCommand)
    private static final double TPS_GOOD   = 19.5;
    private static final double TPS_MEDIUM = 17.0;

    // Пороги памяти (в %)
    private static final int MEM_GOOD   = 70;
    private static final int MEM_MEDIUM = 85;

    private final TerraCorePlugin plugin;

    public PlaceholderHook(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "terracore";
    }

    @Override
    public @NotNull String getAuthor() {
        return String.join(", ", plugin.getPluginMeta().getAuthors());
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        String key = params.toLowerCase(Locale.ROOT);

        // ==== Ключи, не требующие игрока ====
        String global = globalPlaceholder(key);
        if (global != null) return global;

        // ==== Кулдауны: cooldown_<command>[_raw] ====
        if (key.startsWith(COOLDOWN_PREFIX)) {
            return cooldownPlaceholder(player, key);
        }

        // ==== Остальные требуют онлайн-игрока ====
        if (player == null || !player.isOnline()) return null;
        Player online = player.getPlayer();
        if (online == null) return null;

        return playerPlaceholder(online, key);
    }

    // ============ Глобальные ключи ============

    private @Nullable String globalPlaceholder(@NotNull String key) {
        if (key.startsWith("gc_")) return gcPlaceholder(key);

        AdminToolsConfig cfg = plugin.config().get();
        return switch (key) {
            case "vanished_count"  -> String.valueOf(plugin.vanish().size());
            case "god_count"       -> String.valueOf(plugin.gods().size());
            case "fly_count"       -> String.valueOf(plugin.fly().size());
            case "vanished_list"   -> vanishedList();
            case "enchant_max"     -> String.valueOf(cfg.enchant().maxLevel());
            case "give_max"        -> String.valueOf(cfg.give().maxAmount());
            case "spawnmob_max"    -> String.valueOf(cfg.spawnMob().maxCount());
            case "near_radius"     -> String.valueOf(cfg.near().defaultRadius());
            case "compass_duration" -> String.valueOf(cfg.compass().durationSeconds());
            default -> null;
        };
    }

    // ============ /gc — сервер ============

    private @Nullable String gcPlaceholder(@NotNull String key) {
        // Аптайм не требует снимка метрик
        switch (key) {
            case "gc_uptime" -> { return uptimeFormatted(); }
            case "gc_uptime_seconds" -> { return String.valueOf(uptimeSeconds()); }
            case "gc_uptime_minutes" -> { return String.valueOf(uptimeSeconds() / 60); }
            case "gc_uptime_hours"   -> { return String.valueOf(uptimeSeconds() / 3600); }
            default -> { }
        }

        ServerMetrics.Snapshot s = ServerMetrics.snapshot();
        String tpsLine = String.format(Locale.ROOT, "%.2f, %.2f, %.2f", s.tps1(), s.tps5(), s.tps15());

        return switch (key) {
            case "gc_tps"             -> tpsLine;
            case "gc_tps_1m"          -> String.format(Locale.ROOT, "%.2f", s.tps1());
            case "gc_tps_5m"          -> String.format(Locale.ROOT, "%.2f", s.tps5());
            case "gc_tps_15m"         -> String.format(Locale.ROOT, "%.2f", s.tps15());
            case "gc_tps_color"       -> tpsColor(s.tps1());
            case "gc_tps_colored"     -> "<" + tpsColor(s.tps1()) + ">" + tpsLine + "</" + tpsColor(s.tps1()) + ">";
            case "gc_memory_used"     -> String.valueOf(s.usedMb());
            case "gc_memory_max"      -> String.valueOf(s.maxMb());
            case "gc_memory_free"     -> String.valueOf(s.maxMb() - s.usedMb());
            case "gc_memory_percent"  -> String.valueOf(s.memoryPercent());
            case "gc_memory_colored"  -> memoryColored(s.memoryPercent());
            case "gc_chunks"          -> String.valueOf(s.chunks());
            case "gc_entities"        -> String.valueOf(s.entities());
            default -> null;
        };
    }

    private @NotNull String tpsColor(double tps) {
        if (tps >= TPS_GOOD)   return "green";
        if (tps >= TPS_MEDIUM) return "yellow";
        return "red";
    }

    private @NotNull String memoryColored(int percent) {
        String color;
        if (percent <= MEM_GOOD)        color = "green";
        else if (percent <= MEM_MEDIUM) color = "yellow";
        else                            color = "red";
        return "<" + color + ">" + percent + "%</" + color + ">";
    }

    private long uptimeSeconds() {
        return (System.currentTimeMillis() - plugin.getStartTime()) / 1000;
    }

    private @NotNull String uptimeFormatted() {
        long ms = System.currentTimeMillis() - plugin.getStartTime();
        Duration d = Duration.ofMillis(ms);
        return String.format(Locale.ROOT, "%dh %dm %ds",
                d.toHours(), d.toMinutesPart(), d.toSecondsPart());
    }

    // ============ Ключи игрока ============

    private @Nullable String playerPlaceholder(@NotNull Player online, @NotNull String key) {
        int ping = -1;
        if (key.startsWith("ping")) ping = online.getPing();

        return switch (key) {
            // Состояния
            case "god"      -> String.valueOf(plugin.gods().isGod(online));
            case "fly"      -> String.valueOf(plugin.fly().isFlying(online.getUniqueId()));
            case "vanished" -> String.valueOf(plugin.vanish().isVanished(online));

            // Почта (неблокирующий кэш)
            case "mail_unread" -> String.valueOf(plugin.mail().unreadCount(online.getUniqueId()));

            // Пинг
            case "ping"         -> String.valueOf(ping);
            case "ping_color"   -> pingColor(ping);
            case "ping_colored" -> pingColored(ping);

            // Базовые данные
            case "world"          -> online.getWorld().getName();
            case "gamemode"       -> localizedGamemode(online);
            case "gamemode_id"    -> online.getGameMode().name();
            case "health"         -> String.format(Locale.ROOT, "%.1f", online.getHealth());
            case "health_hearts"  -> String.format(Locale.ROOT, "%.1f", online.getHealth() / 2.0);
            case "health_percent" -> String.format(Locale.ROOT, "%.0f", healthPercent(online));
            case "food"           -> String.valueOf(online.getFoodLevel());
            case "saturation"     -> String.format(Locale.ROOT, "%.1f", online.getSaturation());
            case "level"          -> String.valueOf(online.getLevel());
            case "exp"            -> String.format(Locale.ROOT, "%.2f", online.getExp());
            case "walk_speed"     -> String.format(Locale.ROOT, "%.2f", online.getWalkSpeed());
            case "fly_speed"      -> String.format(Locale.ROOT, "%.2f", online.getFlySpeed());

            // Горение / заморозка
            case "fire_ticks"   -> String.valueOf(online.getFireTicks());
            case "freeze_ticks" -> String.valueOf(online.getFreezeTicks());
            case "burning"      -> String.valueOf(online.getFireTicks() > 0);
            case "frozen"       -> String.valueOf(online.getFreezeTicks() > 0);

            // Время и погода мира
            case "world_time"         -> String.valueOf(online.getWorld().getTime());
            case "world_time_name"    -> worldTimeName(online);
            case "world_weather"      -> worldWeatherKey(online);
            case "world_weather_name" -> worldWeatherName(online);

            // Компас
            case "compass"           -> compassKey(online);
            case "compass_localized" -> compassLocalized(online);
            case "compass_sector"    -> String.valueOf(compassSector(online));

            default -> null;
        };
    }

    // ============ Кулдауны ============

    private @Nullable String cooldownPlaceholder(@Nullable OfflinePlayer player, @NotNull String key) {
        if (player == null || !player.isOnline()) return null;
        Player online = player.getPlayer();
        if (online == null) return null;

        String rest = key.substring(COOLDOWN_PREFIX.length());
        boolean raw = rest.endsWith(COOLDOWN_RAW_SUFFIX);
        if (raw) rest = rest.substring(0, rest.length() - COOLDOWN_RAW_SUFFIX.length());

        CommandKey commandKey = parseCommandKey(rest);
        if (commandKey == null) return null;

        int remaining = plugin.cooldowns().remaining(online, commandKey);
        if (raw) return String.valueOf(remaining == 0 ? 0 : remaining - 1);
        return String.valueOf(remaining);
    }

    // ============ Ping ============

    private @NotNull String pingColor(int ping) {
        AdminToolsConfig.Ping cfg = plugin.config().get().ping();
        if (ping < cfg.goodThreshold()) return "green";
        if (ping < cfg.badThreshold())  return "yellow";
        return "red";
    }

    private @NotNull String pingColored(int ping) {
        String color = pingColor(ping);
        return "<" + color + ">" + ping + "</" + color + ">";
    }

    // ============ Vanished list ============

    private @NotNull String vanishedList() {
        StringJoiner sj = new StringJoiner(", ");
        for (var id : plugin.vanish().all()) {
            var p = plugin.getServer().getPlayer(id);
            if (p != null) sj.add(p.getName());
        }
        return sj.toString();
    }

    // ============ World time / weather ============

    private @NotNull String worldTimeName(@NotNull Player player) {
        long ticks = player.getWorld().getTime() % 24000L;
        LangKey key;
        if      (ticks < 9000)  key = LangKey.TIME_NAME_DAY;
        else if (ticks < 12000) key = LangKey.TIME_NAME_NOON;
        else if (ticks < 13800) key = LangKey.TIME_NAME_DUSK;
        else if (ticks < 22200) key = LangKey.TIME_NAME_NIGHT;
        else                    key = LangKey.TIME_NAME_DAWN;

        String s = plugin.lang().raw(player.locale(), key);
        return s != null ? s : key.path();
    }

    private @NotNull String worldWeatherKey(@NotNull Player player) {
        var w = player.getWorld();
        if (w.isThundering()) return "storm";
        if (w.hasStorm())     return "rain";
        return "sun";
    }

    private @NotNull String worldWeatherName(@NotNull Player player) {
        var w = player.getWorld();
        LangKey key;
        if (w.isThundering())  key = LangKey.WEATHER_NAME_STORM;
        else if (w.hasStorm()) key = LangKey.WEATHER_NAME_RAIN;
        else                   key = LangKey.WEATHER_NAME_SUN;

        String s = plugin.lang().raw(player.locale(), key);
        return s != null ? s : key.path();
    }

    // ============ Compass ============

    private int compassSector(@NotNull Player player) {
        float yaw = player.getLocation().getYaw();
        yaw = (yaw % 360 + 360) % 360;
        if      (yaw < 45 || yaw >= 315) return 2;   // S
        else if (yaw < 135)              return 3;   // W
        else if (yaw < 225)              return 0;   // N
        else                             return 1;   // E
    }

    private @NotNull String compassKey(@NotNull Player player) {
        return switch (compassSector(player)) {
            case 0 -> "N";
            case 1 -> "E";
            case 2 -> "S";
            default -> "W";
        };
    }

    private @NotNull String compassLocalized(@NotNull Player player) {
        LangKey key = switch (compassSector(player)) {
            case 0 -> LangKey.DIRECTION_NORTH;
            case 1 -> LangKey.DIRECTION_EAST;
            case 2 -> LangKey.DIRECTION_SOUTH;
            default -> LangKey.DIRECTION_WEST;
        };
        String s = plugin.lang().raw(player.locale(), key);
        return s != null ? s : key.path();
    }

    // ============ Внутреннее ============

    private @NotNull String localizedGamemode(@NotNull Player player) {
        LangKey key = switch (player.getGameMode()) {
            case SURVIVAL  -> LangKey.GAMEMODE_NAME_SURVIVAL;
            case CREATIVE  -> LangKey.GAMEMODE_NAME_CREATIVE;
            case ADVENTURE -> LangKey.GAMEMODE_NAME_ADVENTURE;
            case SPECTATOR -> LangKey.GAMEMODE_NAME_SPECTATOR;
        };
        String s = plugin.lang().raw(player.locale(), key);
        return s != null ? s : player.getGameMode().name();
    }

    private double healthPercent(@NotNull Player player) {
        AttributeInstance maxAttr = player.getAttribute(Attribute.MAX_HEALTH);
        double max = maxAttr != null ? maxAttr.getValue() : 20.0;
        if (max <= 0) return 0;
        return Math.min(100.0, player.getHealth() / max * 100.0);
    }

    private @Nullable CommandKey parseCommandKey(@NotNull String name) {
        try {
            return CommandKey.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException _) {
            return null;
        }
    }
}
