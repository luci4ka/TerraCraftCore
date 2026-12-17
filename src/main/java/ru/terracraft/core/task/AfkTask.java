package ru.terracraft.core.task;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.util.Tasks;

/**
 * Раз в 30 секунд проверяет, кто «завис» без движения/чата, и помечает AFK.
 */
public class AfkTask {

    /** Период проверки (тики). */
    private static final long PERIOD_TICKS = 20L * 30;

    private final TerraCorePlugin plugin;
    private ScheduledTask task;

    public AfkTask(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        this.task = Tasks.timer(plugin, PERIOD_TICKS, PERIOD_TICKS, this::run);
    }

    public void stop() {
        Tasks.cancel(task);
        task = null;
    }

    private void run() {
        if (!plugin.isEnabled()) return;

        long timeoutMs = plugin.config().get().afk().timeoutSeconds() * 1000L;
        if (timeoutMs <= 0) return;

        long now = System.currentTimeMillis();

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.afk().isAfk(p.getUniqueId())) continue;
            if (p.hasPermission("terracraft.core.afk.bypass")) continue;

            long last = plugin.afk().lastActivity(p.getUniqueId());
            if (last <= 0) {
                plugin.afk().touch(p);   // первый раз — инициализируем
                continue;
            }

            if (now - last >= timeoutMs) {
                plugin.afk().set(p, true);
            }
        }
    }
}
