package ru.terracraft.core.autotest;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import ru.terracraft.core.TerraCorePlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Регрессионные тесты на исправленные баги команд и UI-улучшения.
 */
class CommandFixesTest {

    private ServerMock server;
    private TerraCorePlugin plugin;
    private PlayerMock player;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(TerraCorePlugin.class);
        player = server.addPlayer();
        // MockBukkit исполняет LifecycleEvents.COMMANDS лениво — при первом dispatch
        server.dispatchCommand(server.getConsoleSender(), "terracore info");
        drainMessages();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    // ============ Инфраструктура ============

    private void grant(String... permissions) {
        var attachment = player.addAttachment(plugin);
        for (String p : permissions) {
            attachment.setPermission(p, true);
        }
    }

    private void drainMessages() {
        while (player.nextMessage() != null) { /* drain */ }
    }

    private List<String> messages() {
        List<String> out = new ArrayList<>();
        String msg;
        while ((msg = player.nextMessage()) != null) {
            out.add(msg);
        }
        return out;
    }

    private void setConfigLine(String from, String to) throws IOException {
        Path path = plugin.config().path();
        String text = Files.readString(path, StandardCharsets.UTF_8);
        assertTrue(text.contains(from),
                "config.yml не содержит ожидаемую строку '" + from + "':\n" + text);
        Files.writeString(path, text.replace(from, to), StandardCharsets.UTF_8);
        plugin.config().reload();
    }

    // ============ /hat: returnOldHelmet ============

    @Test
    void hat_oldHelmetIsDestroyed_whenReturnOldHelmetDisabled() throws IOException {
        setConfigLine("returnOldHelmet: true", "returnOldHelmet: false");
        grant("terracraft.core.hat");

        player.getInventory().setHelmet(new ItemStack(Material.DIAMOND_HELMET));
        player.getInventory().setItemInMainHand(new ItemStack(Material.STONE));

        server.dispatchCommand(player, "hat");

        assertEquals(Material.STONE, player.getInventory().getHelmet().getType(),
                "новый шлем должен надеться");
        assertFalse(containsMaterial(player, Material.DIAMOND_HELMET),
                "старый шлем должен исчезнуть при returnOldHelmet=false");
    }

    @Test
    void hat_oldHelmetIsReturned_whenReturnOldHelmetEnabled() throws IOException {
        grant("terracraft.core.hat");

        player.getInventory().setHelmet(new ItemStack(Material.DIAMOND_HELMET));
        player.getInventory().setItemInMainHand(new ItemStack(Material.STONE));

        server.dispatchCommand(player, "hat");

        assertEquals(Material.STONE, player.getInventory().getHelmet().getType());
        assertTrue(containsMaterial(player, Material.DIAMOND_HELMET),
                "старый шлем должен вернуться в инвентарь при returnOldHelmet=true");
    }

    private boolean containsMaterial(PlayerMock p, Material material) {
        for (ItemStack item : p.getInventory().getContents()) {
            if (item != null && item.getType() == material) return true;
        }
        return false;
    }

    // ============ /weather lock sun ============

    @Test
    void weather_lockSun_setsClearWeatherDuration() {
        grant("terracraft.core.weather", "terracraft.core.weather.lock");
        World world = player.getWorld();

        server.dispatchCommand(player, "weather lock sun");

        assertEquals(Integer.MAX_VALUE, world.getClearWeatherDuration(),
                "для фиксации ясной погоды нужен clearWeatherDuration");
        assertFalse(world.hasStorm());
    }

    // ============ /enchant на зачарованную книгу ============

    @Test
    void enchant_enchantedBook_allowedWithoutUnsafe() {
        grant("terracraft.core.enchant");
        player.getInventory().setItemInMainHand(new ItemStack(Material.ENCHANTED_BOOK));

        server.dispatchCommand(player, "enchant sharpness 3");

        ItemStack hand = player.getInventory().getItemInMainHand();
        assertEquals(Material.ENCHANTED_BOOK, hand.getType());
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) hand.getItemMeta();
        assertNotNull(meta);
        int level = meta.getStoredEnchants().values().stream().findFirst().orElse(0);
        assertEquals(3, level, "книга должна зачароваться без права enchant.unsafe: "
                + messages());
    }

    // ============ /mail: право mail.others ============
    // Примечание: зарегистрировать /mail в MockBukkit нельзя — ArgumentTypes.playerProfiles()
    // не реализован (UnimplementedOperationException при регистрации команды), поэтому
    // проверка права покрыта только кодом (MailCommand.sendCmd → PERM_OTHERS).

    // ============ /terracore help ============

    @Test
    void terracore_root_showsClickableHelp() {
        grant("terracraft.core.use", "terracraft.core.reload",
                "terracraft.core.info", "terracraft.core.lang");

        server.dispatchCommand(player, "terracore");

        List<String> out = messages();
        assertTrue(out.stream().anyMatch(m -> m.contains("/terracore reload")),
                "help должен содержать /terracore reload, вывод: " + out);
        assertTrue(out.stream().anyMatch(m -> m.contains("/terracore info")),
                "help должен содержать /terracore info, вывод: " + out);
        assertTrue(out.stream().anyMatch(m -> m.contains("/terracore lang")),
                "help должен содержать /terracore lang, вывод: " + out);
    }

    @Test
    void terracore_help_hidesForbiddenSubcommands() {
        grant("terracraft.core.use");   // без reload/info/lang

        server.dispatchCommand(player, "terracore help");

        List<String> out = messages();
        assertTrue(out.stream().noneMatch(m -> m.contains("/terracore reload")),
                "недоступные подкоманды не должны показываться: " + out);
    }

    // ============ /list hover ============

    @Test
    void list_showsPlayers() {
        grant("terracraft.core.list");
        server.addPlayer("Alice");

        server.dispatchCommand(player, "list");

        List<String> out = messages();
        assertTrue(out.stream().anyMatch(m -> m.contains("Alice")),
                "в /list должен быть игрок Alice, вывод: " + out);
    }

    // ============ /getpos ============

    @Test
    void getpos_sendsCoordinates() {
        grant("terracraft.core.getpos");

        server.dispatchCommand(player, "getpos");

        List<String> out = messages();
        assertTrue(out.stream().anyMatch(m -> m.matches(".*-?\\d+[.,]\\d.*")),
                "в /getpos должны быть координаты, вывод: " + out);
    }

    // ============ /gc ============

    @Test
    void gc_showsMemoryBar() {
        grant("terracraft.core.gc");

        server.dispatchCommand(player, "gc");

        List<String> out = messages();
        assertTrue(out.stream().anyMatch(m -> m.contains("█") || m.contains("░")),
                "/gc должен рисовать полоску памяти, вывод: " + out);
    }

    // ============ защита от регрессии: сообщения — это Component, не сырые теги ============

    @Test
    void messages_arePlainTextWithoutRawMiniMessageTags() {
        // /terracore info шлёт сообщения в чат (в отличие от /god, который пишет в action bar)
        grant("terracraft.core.use", "terracraft.core.info");
        server.dispatchCommand(player, "terracore info");

        List<String> out = messages();
        assertFalse(out.isEmpty(), "info должен что-то отправить в чат");
        for (String msg : out) {
            assertFalse(msg.contains("<white>") || msg.contains("<gray>") || msg.contains("</"),
                    "в сообщении не должно быть сырых MiniMessage-тегов: " + msg);
        }
    }
}
