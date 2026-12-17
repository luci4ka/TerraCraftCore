package ru.terracraft.core.listener;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.jetbrains.annotations.NotNull;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.command.impl.FlyCommand;
import ru.terracraft.core.command.impl.GamemodeCommand;
import ru.terracraft.core.command.impl.GodCommand;
import ru.terracraft.core.command.impl.VanishCommand;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.util.Tasks;

import module java.base;

/**
 * Восстанавливает состояния god / fly / gamemode / vanish при входе.
 *
 * <p>Данные из БД читаются <b>асинхронно</b> (пул EasySQL), применение —
 * в главном потоке. На входе синхронных запросов к БД нет.
 *
 * <p>AFK не сохраняется в БД (сессионное), но сбрасываем {@code lastActivity},
 * чтобы таймер начался с момента входа.
 *
 * <p>Сохранение при выходе — в {@link PlayerQuitListener}.
 */
public class PlayerJoinListener implements Listener {

    private static final String KEY_GOD = "god";
    private static final String KEY_FLY = "fly";
    private static final String KEY_GAMEMODE = "gamemode";
    private static final String KEY_VANISH = "vanish";

    private final TerraCorePlugin plugin;

    public PlayerJoinListener(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(@NotNull PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();

        // ==== Снимок игрока в кэш (запись в БД — в фоне) ====
        plugin.playerCache().record(player);

        // ==== AFK + кулдауны ====
        plugin.afk().touch(player);
        plugin.cooldowns().preload(id);

        // ==== Скрыть уже vanished-игроков от новичка ====
        plugin.vanish().applyVisibilityForViewer(player);

        if (!plugin.storage().isAvailable()) {
            // Без БД восстанавливать нечего
            return;
        }

        // ==== Асинхронная загрузка состояний ====
        var store = plugin.states();
        CompletableFuture<Boolean> god    = store.getAsync(id, KEY_GOD);
        CompletableFuture<Boolean> fly    = store.getAsync(id, KEY_FLY);
        CompletableFuture<String>  gm     = store.getStringAsync(id, KEY_GAMEMODE);
        CompletableFuture<Boolean> vanish = store.getAsync(id, KEY_VANISH);
        CompletableFuture<Integer> mail   = plugin.mail().unreadCountAsync(id);

        CompletableFuture.allOf(god, fly, gm, vanish, mail).thenRun(() ->
                Tasks.forPlayer(plugin, player, () -> {
                    if (!player.isOnline()) return;
                    applyLoaded(player,
                            god.join(), fly.join(), gm.join(), vanish.join(), mail.join());
                }));
    }

    /** Применение состояний в главном потоке (после фоновой загрузки). */
    private void applyLoaded(@NotNull Player player,
                             boolean god,
                             boolean fly,
                             String gamemodeRaw,
                             boolean vanished,
                             int unread) {
        UUID id = player.getUniqueId();

        // ==== God ====
        if (god) {
            if (player.hasPermission(GodCommand.PERM_SELF)) {
                plugin.gods().applyRestored(id, true);
            } else {
                plugin.gods().clear(id);
            }
        }

        // ==== Fly ====
        if (fly) {
            if (player.hasPermission(FlyCommand.PERM_SELF)) {
                plugin.fly().applyRestored(id, true);
                player.setAllowFlight(true);
                player.setFlying(true);
            } else {
                plugin.fly().clear(id);
            }
        }

        // ==== Gamemode ====
        GameMode saved = plugin.gamemodes().applyRestored(player, gamemodeRaw);
        if (saved != null) {
            if (player.hasPermission(GamemodeCommand.PERM_SELF)) {
                player.setGameMode(saved);
            } else {
                plugin.gamemodes().clearCurrent(player);
            }
        }

        // ==== Vanish ====
        if (vanished) {
            if (player.hasPermission(VanishCommand.PERM_SELF)) {
                plugin.vanish().applyRestored(player, true);
            } else {
                plugin.vanish().clear(id);
            }
        }

        // ==== Mail ====
        if (unread > 0) {
            plugin.msg().send(player, LangKey.MAIL_RECEIVED, "value", unread);
        }
    }
}
