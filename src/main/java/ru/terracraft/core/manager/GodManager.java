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

package ru.terracraft.core.manager;

import module java.base;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.api.event.TerraGodChangeEvent;
import ru.terracraft.core.storage.StateStore;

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

  /** Применить состояние, заранее прочитанное из БД (фоновая загрузка в PlayerJoinListener). */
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
