package ru.terracraft.core.task;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.util.Tasks;

/**
 * Переприменяет видимость vanished-игроков с периодом из config.yml.
 *
 * <p>Защита от:
 * <ul>
 *   <li>смены прав в LuckPerms без релога;</li>
 *   <li>багов Bukkit при смене мира/респавне.</li>
 * </ul>
 *
 * <p>Повторный {@link #start()} безопасен — предыдущая задача отменяется.
 */
public class VanishTask {

    private final TerraCorePlugin plugin;

    /** Стек-трейс печатается только при первой ошибке — чтобы не спамить лог. */
    private volatile boolean firstError = true;

    private ScheduledTask task;

    public VanishTask(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    private void run() {
        if (!plugin.isEnabled()) return;
        if (plugin.vanish().size() == 0) return;

        try {
            plugin.vanish().reapplyAll();
        } catch (Exception e) {
            plugin.getLogger().warning("Ошибка VanishTask: " + e.getMessage());
            if (firstError) {
                firstError = false;
                e.printStackTrace();
            }
        }
    }

    /**
     * Запустить задачу с периодом из config.yml.
     * Если период ≤ 0 — задача не запускается.
     */
    public void start() {
        int period = plugin.config().get().vanish().reapplyPeriodTicks();
        if (period <= 0) {
            plugin.getLogger().info("VanishTask disabled (vanish.reapplyPeriodTicks = 0).");
            return;
        }

        stop();
        this.task = Tasks.timer(plugin, period, period, this::run);
    }

    /** Остановить задачу. */
    public void stop() {
        Tasks.cancel(task);
        task = null;
    }
}
