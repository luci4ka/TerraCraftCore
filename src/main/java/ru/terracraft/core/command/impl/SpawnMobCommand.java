package ru.terracraft.core.command.impl;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.config.AdminToolsConfig;
import ru.terracraft.core.config.CommandKey;
import ru.terracraft.core.lang.LangKey;
import ru.terracraft.core.command.core.Arg;
import ru.terracraft.core.command.core.Cmd;

import module java.base;

public class SpawnMobCommand {

    public static final String PERM = "terracraft.core.spawnmob";

    private final TerraCorePlugin plugin;

    public SpawnMobCommand(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        new Cmd("spawnmob")
                .aliases("sm")
                .permission(PERM)
                .arguments(Arg.greedy("args").suggests((ctx, builder) -> {
                    String current = builder.getRemainingLowerCase();
                    if (current.contains(" ")) {
                        return builder.buildFuture();
                    }
                    int count = 0;
                    for (EntityType t : EntityType.values()) {
                        if (!t.isSpawnable() || !t.isAlive()) continue;
                        String name = t.getKey().getKey().toLowerCase(Locale.ROOT);
                        if (name.startsWith(current)) {
                            builder.suggest(name);
                            if (++count >= 50) break;
                        }
                    }
                    return builder.buildFuture();
                }))
                .executesPlayer((player, args) -> {
                    String raw = (String) args.get("args");
                    if (raw == null || raw.isBlank()) {
                        plugin.msg().send(player, LangKey.USAGE,
                                "value", "/spawnmob <тип[:вариант]> [имя] [здоровье] [количество]");
                        return;
                    }

                    ParsedArgs p = parseArgs(raw);
                    if (p == null) {
                        plugin.msg().send(player, LangKey.SPAWNMOB_INVALID_TYPE, "value", raw);
                        plugin.msg().logAction(player, "/spawnmob",
                                "result", "invalid",
                                "input", raw);
                        return;
                    }

                    spawn(player, p);
                })
                .register();
    }

    // ============ Парсинг ============

    private record ParsedArgs(
            @NotNull EntityType type,
            @NotNull String variant,
            @Nullable String name,
            double health,
            int count
    ) {}

    private @Nullable ParsedArgs parseArgs(@NotNull String raw) {
        AdminToolsConfig.SpawnMob cfg = plugin.config().get().spawnMob();
        String[] parts = raw.trim().split("\\s+");

        String typePart = parts[0];
        String variant = "";
        int colon = typePart.indexOf(':');
        if (colon > 0) {
            variant = typePart.substring(colon + 1).toLowerCase(Locale.ROOT);
            typePart = typePart.substring(0, colon);
        }

        EntityType type = parseType(typePart);
        if (type == null || !type.isSpawnable() || !type.isAlive()) {
            return null;
        }

        if (parts.length == 1) {
            return new ParsedArgs(type, variant, null, -1, 1);
        }

        Integer secondAsNumber = tryParseInt(parts[1]);
        if (secondAsNumber != null) {
            int count = clampCount(secondAsNumber, cfg.maxCount());
            return new ParsedArgs(type, variant, null, -1, count);
        }

        List<String> nameWords = new ArrayList<>();
        int i = 1;
        while (i < parts.length && tryParseInt(parts[i]) == null) {
            nameWords.add(parts[i]);
            i++;
        }

        String name = nameWords.isEmpty() ? null : String.join(" ", nameWords);

        double health = -1;
        int count = 1;
        if (i < parts.length) {
            int remaining = parts.length - i;
            if (remaining == 1) {
                count = clampCount(tryParseInt(parts[i]), cfg.maxCount());
            } else if (remaining >= 2) {
                Integer h = tryParseInt(parts[i]);
                Integer c = tryParseInt(parts[i + 1]);
                if (h != null) health = clampHealth(h, cfg.maxHealth());
                if (c != null) count = clampCount(c, cfg.maxCount());
            }
        }

        return new ParsedArgs(type, variant, name, health, count);
    }

    private int clampCount(@Nullable Integer value, int maxCount) {
        if (value == null) return 1;
        return Math.clamp(value, 1, Math.max(1, maxCount));
    }

    private double clampHealth(@Nullable Integer value, int maxHealth) {
        if (value == null || value < 1) return -1;
        return Math.clamp(value, 1, Math.max(1, maxHealth));
    }

    private @Nullable Integer tryParseInt(@NotNull String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private @Nullable EntityType parseType(@NotNull String input) {
        String key = input.toLowerCase(Locale.ROOT);
        for (EntityType t : EntityType.values()) {
            if (t.name().equalsIgnoreCase(key)) return t;
            if (t.getKey().getKey().equalsIgnoreCase(key)) return t;
        }
        return null;
    }

    // ============ Спавн ============

    private void spawn(@NotNull Player player, @NotNull ParsedArgs p) {
        if (!plugin.cooldowns().check(player, CommandKey.SPAWNMOB)) return;

        AdminToolsConfig.SpawnMob cfg = plugin.config().get().spawnMob();
        double spread = Math.max(0, cfg.spreadRadius());

        Location base = player.getLocation();
        int spawned = 0;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        for (int i = 0; i < p.count(); i++) {
            Location loc = base.clone().add(
                    rnd.nextDouble(-spread, spread),
                    0,
                    rnd.nextDouble(-spread, spread)
            );

            try {
                Entity entity = player.getWorld().spawnEntity(loc, p.type());
                if (entity instanceof LivingEntity living) {
                    setup(living, base, p);
                }
                spawned++;
            } catch (Exception e) {
                plugin.getLogger().warning("spawnmob: не удалось заспавнить "
                        + p.type().getKey().getKey() + ": " + e.getMessage());
            }
        }

        if (spawned == 0) {
            plugin.msg().send(player, LangKey.SPAWNMOB_INVALID_TYPE, "value", p.type().getKey().getKey());
            return;
        }

        Component typeName = Component.translatable(p.type().translationKey());

        plugin.msg().send(player, LangKey.SPAWNMOB_SUCCESS,
                "value", typeName,
                "amount", spawned);
        plugin.msg().sound(player, Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.5f);

        plugin.msg().logAction(player, "/spawnmob",
                "type", p.type().getKey().getKey(),
                "count", spawned);
        plugin.stats().increment(player, "spawnmob");
    }

    private void setup(@NotNull LivingEntity living, @NotNull Location base, @NotNull ParsedArgs p) {
        living.setRotation(base.getYaw(), 0);

        if (p.name() != null && !p.name().isBlank()) {
            Component custom;
            try {
                custom = plugin.msg().mini().deserialize(p.name());
            } catch (Exception e) {
                custom = Component.text(p.name());
            }
            living.customName(custom);
            living.setCustomNameVisible(true);
        }

        if (p.health() > 0) {
            AttributeInstance maxHp = living.getAttribute(Attribute.MAX_HEALTH);
            if (maxHp != null) {
                maxHp.setBaseValue(p.health());
                living.setHealth(p.health());
            }
        }

        if (!p.variant().isEmpty()) {
            applyVariant(living, p.variant());
        }
    }

    // ============ Варианты ============

    private void applyVariant(@NotNull LivingEntity living, @NotNull String variant) {
        if (variant.equals("baby") && living instanceof Ageable ageable) {
            ageable.setBaby();
            return;
        }

        switch (living) {
            case Sheep sheep -> {
                DyeColor color = parseEnum(DyeColor.class, variant);
                if (color != null) sheep.setColor(color);
            }
            case Creeper creeper when variant.equals("powered") -> creeper.setPowered(true);
            case Wolf wolf when variant.equals("angry") -> wolf.setAngry(true);
            case Cat cat -> {
                Cat.Type type = parseCatType(variant);
                if (type != null) cat.setCatType(type);
            }
            case Horse horse -> {
                Horse.Color color = parseEnum(Horse.Color.class, variant);
                if (color != null) {
                    horse.setColor(color);
                    return;
                }
                Horse.Style style = parseEnum(Horse.Style.class, variant);
                if (style != null) horse.setStyle(style);
            }
            case Fox fox -> {
                if (variant.equals("snow")) fox.setFoxType(Fox.Type.SNOW);
                else if (variant.equals("red")) fox.setFoxType(Fox.Type.RED);
            }
            case Rabbit rabbit -> {
                try {
                    rabbit.setRabbitType(Rabbit.Type.valueOf(variant.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException _) {
                    // Неизвестный вариант
                }
            }
            case Bee bee when variant.equals("angry") -> bee.setAnger(400);
            default -> {
                // Вариант не поддерживается для этого типа
            }
        }
    }

    private @Nullable <E extends Enum<E>> E parseEnum(
            @NotNull Class<E> cls,
            @NotNull String name) {
        try {
            return Enum.valueOf(cls, name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private @Nullable Cat.Type parseCatType(@NotNull String input) {
        String key = input.toLowerCase(Locale.ROOT);
        NamespacedKey nk;
        try {
            nk = NamespacedKey.minecraft(key);
        } catch (IllegalArgumentException e) {
            return null;
        }
        Registry<Cat.Type> registry = RegistryAccess.registryAccess()
                .getRegistry(RegistryKey.CAT_VARIANT);
        return registry.get(nk);
    }
}
