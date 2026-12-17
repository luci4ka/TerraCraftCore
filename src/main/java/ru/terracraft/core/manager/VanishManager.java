package ru.terracraft.core.manager;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.api.event.TerraVanishChangeEvent;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.storage.StateStore;
import ru.terracraft.core.util.Tasks;

import module java.base;

/**
 * Vanish: скрывает игрока от тех, у кого нет {@link #PERM_SEE}.
 *
 * <p>Состояние хранится в памяти + в БД ({@link StateStore}), видимость
 * применяется через {@code hidePlayer/showPlayer}. Никаких Bukkit-metadata
 * (пакет {@code org.bukkit.metadata} устарел в Paper 26.2) — для других
 * плагинов есть публичный API {@code TerraCoreAPI#isVanished}.
 */
public class VanishManager {

    public static final String PERM_SEE = "terracraft.core.vanish.see";

    private static final String KEY = "vanish";

    private final TerraCorePlugin plugin;
    private final StateStore store;

    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();

    public VanishManager(@NotNull TerraCorePlugin plugin, @NotNull StateStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    // ============ API ============

    public boolean isVanished(@NotNull Player player) {
        return isVanished(player.getUniqueId());
    }

    public boolean isVanished(@NotNull UUID uuid) {
        return vanished.contains(uuid);
    }

    public boolean enable(@NotNull Player player) {
        if (!vanished.add(player.getUniqueId())) return false;

        applyVisibility(player);
        store.set(player.getUniqueId(), KEY, true);
        Bukkit.getPluginManager().callEvent(new TerraVanishChangeEvent(player, true));
        return true;
    }

    public boolean disable(@NotNull Player player) {
        if (!vanished.remove(player.getUniqueId())) return false;
        restoreVisibility(player);
        store.clear(player.getUniqueId(), KEY);
        Bukkit.getPluginManager().callEvent(new TerraVanishChangeEvent(player, false));
        return true;
    }

    /** Переключить vanish. Возвращает новое состояние (true = скрыт). */
    public boolean toggle(@NotNull Player player) {
        if (isVanished(player)) {
            disable(player);
            return false;
        }
        enable(player);
        return true;
    }

    // ============ Массовые операции ============

    public void hideFrom(@NotNull Player target, @NotNull Player viewer) {
        if (!isVanished(target)) return;
        if (viewer.hasPermission(PERM_SEE)) return;
        if (viewer.equals(target)) return;
        if (!viewer.canSee(target)) return;
        viewer.hidePlayer(plugin, target);
    }

    public void showTo(@NotNull Player target, @NotNull Player viewer) {
        if (viewer.canSee(target)) return;
        viewer.showPlayer(plugin, target);
    }

    private void applyVisibility(@NotNull Player target) {
        boolean hideFromOthers = plugin.config().get().vanish().hideFromTab();

        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.equals(target)) continue;

            // На Folia — в региональном потоке зрителя; на Paper — сразу в главном
            Tasks.forPlayer(plugin, online, () -> {
                if (!online.isOnline()) return;
                boolean viewerCanSee = online.hasPermission(PERM_SEE);
                if (viewerCanSee) {
                    showTo(target, online);
                } else if (hideFromOthers) {
                    hideFrom(target, online);
                }
            });
        }
    }

    /** Показать игрока всем (выход из vanish / выключение плагина / quit). */
    public void restoreVisibility(@NotNull Player player) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.equals(player)) continue;
            Tasks.forPlayer(plugin, online, () -> online.showPlayer(plugin, player));
        }
    }

    public void applyVisibilityForViewer(@NotNull Player viewer) {
        Tasks.forPlayer(plugin, viewer, () -> {
            for (UUID id : vanished) {
                Player target = Bukkit.getPlayer(id);
                if (target != null) {
                    hideFrom(target, viewer);
                }
            }
        });
    }

    public void reapplyAll() {
        for (UUID id : vanished) {
            Player target = Bukkit.getPlayer(id);
            if (target != null) applyVisibility(target);
        }
    }

    // ============ Восстановление ============

    /**
     * Применить состояние, заранее прочитанное из БД (фоновая загрузка в PlayerJoinListener).
     */
    public void applyRestored(@NotNull Player player, boolean vanishedFlag) {
        if (!vanishedFlag) return;
        if (!vanished.add(player.getUniqueId())) return;
        applyVisibility(player);
    }

    // ============ Очистка ============

    public void clear(@NotNull UUID uuid) {
        vanished.remove(uuid);
        store.clear(uuid, KEY);
    }

    public void clearMemoryOnly(@NotNull UUID uuid) {
        vanished.remove(uuid);
    }

    public @NotNull Set<UUID> all() {
        return Collections.unmodifiableSet(vanished);
    }

    public int size() {
        return vanished.size();
    }
}
