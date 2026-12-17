package ru.terracraft.core.manager;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.api.event.TerraFlyChangeEvent;
import ru.terracraft.core.storage.StateStore;

import module java.base;

public class FlyManager {

    private static final String KEY = "fly";

    private final Set<UUID> flying = ConcurrentHashMap.newKeySet();
    private final StateStore store;

    public FlyManager(@NotNull StateStore store) {
        this.store = store;
    }

    // ============ API ============

    /** Работает и для офлайн-игроков (читает in-memory set). */
    public boolean isFlying(@NotNull UUID uuid) {
        return flying.contains(uuid);
    }

    public boolean enable(@NotNull Player player) {
        UUID id = player.getUniqueId();
        if (!flying.add(id)) return false;
        player.setAllowFlight(true);
        player.setFlying(true);
        store.set(id, KEY, true);
        Bukkit.getPluginManager().callEvent(new TerraFlyChangeEvent(player, true));
        return true;
    }

    public boolean disable(@NotNull Player player) {
        UUID id = player.getUniqueId();
        if (!flying.remove(id)) return false;
        if (player.getGameMode() != GameMode.CREATIVE
                && player.getGameMode() != GameMode.SPECTATOR) {
            player.setFlying(false);
            player.setAllowFlight(false);
        }
        store.clear(id, KEY);
        Bukkit.getPluginManager().callEvent(new TerraFlyChangeEvent(player, false));
        return true;
    }

    public void clearMemoryOnly(@NotNull UUID uuid) {
        flying.remove(uuid);
    }

    public boolean toggle(@NotNull Player player) {
        return isFlying(player.getUniqueId()) ? !disable(player) : enable(player);
    }

    public void clear(@NotNull UUID uuid) {
        flying.remove(uuid);
        store.clear(uuid, KEY);
    }

    /**
     * Применить состояние, заранее прочитанное из БД (фоновая загрузка в PlayerJoinListener).
     */
    public void applyRestored(@NotNull UUID uuid, boolean enabled) {
        if (enabled) {
            flying.add(uuid);
        }
    }

    public @NotNull Set<UUID> all() {
        return Collections.unmodifiableSet(flying);
    }

    public int size() {
        return flying.size();
    }
}
