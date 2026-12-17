package ru.terracraft.core.manager;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.api.event.TerraGodChangeEvent;
import ru.terracraft.core.storage.StateStore;

import module java.base;

public class GodManager {

    private static final String KEY = "god";

    private final Set<UUID> gods = ConcurrentHashMap.newKeySet();
    private final StateStore store;

    public GodManager(@NotNull StateStore store) {
        this.store = store;
    }

    public boolean isGod(@NotNull Player player) {
        return isGod(player.getUniqueId());
    }

    public boolean isGod(@NotNull UUID uuid) {
        return gods.contains(uuid);
    }

    public boolean enable(@NotNull Player player) {
        UUID id = player.getUniqueId();
        if (!gods.add(id)) return false;
        store.set(id, KEY, true);
        Bukkit.getPluginManager().callEvent(new TerraGodChangeEvent(player, true));
        return true;
    }

    public boolean disable(@NotNull Player player) {
        UUID id = player.getUniqueId();
        if (!gods.remove(id)) return false;
        store.clear(id, KEY);
        Bukkit.getPluginManager().callEvent(new TerraGodChangeEvent(player, false));
        return true;
    }

    public boolean toggle(@NotNull Player player) {
        return isGod(player) ? !disable(player) : enable(player);
    }

    public void clear(@NotNull UUID uuid) {
        gods.remove(uuid);
        store.clear(uuid, KEY);
    }

    public void clearMemoryOnly(@NotNull UUID uuid) {
        gods.remove(uuid);
    }

    /**
     * Применить состояние, заранее прочитанное из БД (фоновая загрузка в PlayerJoinListener).
     */
    public void applyRestored(@NotNull UUID uuid, boolean enabled) {
        if (enabled) {
            gods.add(uuid);
        }
    }

    public @NotNull Set<UUID> all() {
        return Collections.unmodifiableSet(gods);
    }

    public int size() {
        return gods.size();
    }
}
