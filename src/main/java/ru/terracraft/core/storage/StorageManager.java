package ru.terracraft.core.storage;

import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.plugin.minesql.MineSQL;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;

import module java.base;

/**
 * Единая точка работы с хранилищем через MineSQL.
 *
 * <p>Плагин получает {@link SQLManager} из {@link MineSQL#getRegistry()}
 * по имени источника {@link #SOURCE_NAME}.
 *
 * <p>Если MineSQL не установлен — {@link #init()} тихо пропускает инициализацию.
 * Все операции с БД в этом режиме кинут {@link IllegalStateException} при
 * попытке доступа к {@link #sql()}. Это позволяет запускать тесты в MockBukkit,
 * где MineSQL отсутствует.
 *
 * <p><b>Потоки:</b> все запросы из игрового потока должны выполняться через
 * {@link #queryAsync} / {@link #updateAsync} — они работают на пуле
 * <b>виртуальных потоков</b> (Java 25), а не на главном потоке.
 *
 * <p><b>Миграция:</b> DDL выполняется в фоне ({@link #attach(SQLManager)});
 * асинхронные операции автоматически ждут её завершения (CompletableFuture-цепочка),
 * синхронные — через {@link #sqlReadyOrNull()}.
 */
public class StorageManager {

    public static final String SOURCE_NAME = "terracore";

    /**
     * Виртуальные потоки (Java 21+/25): блокирующий JDBC-вызов на каждый запрос
     * не занимает платформенный поток из пула. Потоки именуются для дампов.
     */
    private final ExecutorService dbExecutor = Executors.newThreadPerTaskExecutor(
            Thread.ofVirtual().name("TerraCore-DB-", 0).factory());

    /** Допустимый префикс таблиц: только буквы, цифры и подчёркивание. */
    private static final Pattern PREFIX_PATTERN = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final String DEFAULT_PREFIX = "tc_";

    private final TerraCorePlugin plugin;

    private volatile SQLManager sqlManager;
    private volatile boolean closed;

    /** Фоновая миграция; все запросы чейнятся на неё. */
    private volatile CompletableFuture<Void> ready = CompletableFuture.completedFuture(null);

    private volatile String prefixSource;
    private volatile String prefixCache;

    public StorageManager(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void init() {
        // MineSQL не установлен — тесты или отсутствующий плагин
        if (plugin.getServer().getPluginManager().getPlugin("MineSQL") == null) {
            plugin.getLogger().info("MineSQL not found — storage disabled.");
            return;
        }

        try {
            SQLManager sql = MineSQL.getRegistry().get(SOURCE_NAME);
            if (sql == null) {
                plugin.getLogger().severe("MineSQL source '" + SOURCE_NAME + "' not found!");
                plugin.getLogger().severe("Add it to plugins/MineSQL/config.yml");
                return;
            }
            plugin.getLogger().info("Storage connected: MineSQL (" + SOURCE_NAME + ")");
            attach(sql);
        } catch (Exception e) {
            plugin.getLogger().severe("Storage init failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Подключить готовый {@link SQLManager} (из MineSQL или тестовый)
     * и запустить миграцию схемы в фоне.
     */
    public void attach(@NotNull SQLManager sql) {
        this.sqlManager = sql;
        this.closed = false;
        this.ready = CompletableFuture.runAsync(() -> migrate(sql), dbExecutor)
                .exceptionally(err -> {
                    plugin.getLogger().severe("Storage migration failed: " + err.getMessage());
                    return null;
                });
    }

    /** Дождаться завершения фоновой миграции (для синхронных API-путей). */
    public void awaitReady() {
        try {
            ready.join();
        } catch (Exception ignored) {
            // миграция уже залогировала ошибку
        }
    }

    public @NotNull SQLManager sql() {
        SQLManager sql = sqlManager;
        if (sql == null || closed) {
            throw new IllegalStateException("StorageManager not initialized");
        }
        awaitReady();
        return sql;
    }

    public void close() {
        this.closed = true;
        this.sqlManager = null;
        dbExecutor.shutdown();
    }

    /**
     * Префикс таблиц из конфига. Недопустимые символы → fallback {@code tc_}
     * (защита от SQL-инъекции через конфиг).
     */
    public @NotNull String prefix() {
        String raw = plugin.config().get().storage().tablePrefix();
        if (Objects.equals(raw, prefixSource) && prefixCache != null) {
            return prefixCache;
        }

        String clean = (raw != null && PREFIX_PATTERN.matcher(raw).matches()) ? raw : DEFAULT_PREFIX;
        if (!clean.equals(raw)) {
            plugin.getLogger().warning("Invalid storage.tablePrefix '" + raw
                    + "' — using '" + DEFAULT_PREFIX + "' instead.");
        }
        prefixSource = raw;
        prefixCache = clean;
        return clean;
    }

    // ============ Асинхронные операции ============

    /** Задача чтения, выполняемая на виртуальном потоке. */
    @FunctionalInterface
    public interface SqlQueryTask<R> {
        R run(SQLManager sql) throws Exception;
    }

    /** Задача записи, выполняемая на виртуальном потоке. */
    @FunctionalInterface
    public interface SqlUpdateTask {
        void run(SQLManager sql) throws Exception;
    }

    /**
     * Асинхронное чтение. Ждёт окончания миграции, затем выполняет задачу.
     * Если хранилище недоступно — возвращает {@code fallback}.
     * Ошибки логируются, наружу не выбрасываются.
     */
    public <R> @NotNull CompletableFuture<R> queryAsync(@NotNull String logContext,
                                                        @Nullable R fallback,
                                                        @NotNull SqlQueryTask<R> task) {
        SQLManager sql = sqlOrNull();
        if (sql == null) return CompletableFuture.completedFuture(fallback);

        return ready.thenCompose(_ -> CompletableFuture.supplyAsync(() -> {
            try {
                return task.run(sql);
            } catch (Exception e) {
                plugin.getLogger().warning(logContext + ": " + e.getMessage());
                return fallback;
            }
        }, dbExecutor));
    }

    /**
     * Асинхронная запись. Ждёт окончания миграции. Возвращает {@code true} при успехе.
     */
    public @NotNull CompletableFuture<Boolean> updateAsync(@NotNull String logContext,
                                                           @NotNull SqlUpdateTask task) {
        SQLManager sql = sqlOrNull();
        if (sql == null) return CompletableFuture.completedFuture(false);

        return ready.thenCompose(_ -> CompletableFuture.supplyAsync(() -> {
            try {
                task.run(sql);
                return true;
            } catch (Exception e) {
                plugin.getLogger().warning(logContext + ": " + e.getMessage());
                return false;
            }
        }, dbExecutor));
    }

    // ============ Миграция ============

    private void migrate(@NotNull SQLManager sql) {
        String p = prefix();

        executeRaw(sql, """
                CREATE TABLE IF NOT EXISTS %scooldowns (
                    uuid        VARCHAR(36) NOT NULL,
                    command_key VARCHAR(32) NOT NULL,
                    expires_at  BIGINT      NOT NULL,
                    PRIMARY KEY (uuid, command_key)
                )
                """.formatted(p), "cooldowns");

        executeRaw(sql, """
                CREATE TABLE IF NOT EXISTS %sstates (
                    uuid        VARCHAR(36)  NOT NULL,
                    state_key   VARCHAR(32)  NOT NULL,
                    state_value VARCHAR(64)  NOT NULL,
                    updated_at  BIGINT       NOT NULL,
                    PRIMARY KEY (uuid, state_key)
                )
                """.formatted(p), "states");

        executeRaw(sql, """
                CREATE TABLE IF NOT EXISTS %sstats (
                    uuid        VARCHAR(36) NOT NULL,
                    command_key VARCHAR(32) NOT NULL,
                    uses        BIGINT      NOT NULL DEFAULT 0,
                    last_used   BIGINT      NOT NULL,
                    PRIMARY KEY (uuid, command_key)
                )
                """.formatted(p), "stats");

        executeRaw(sql, """
                CREATE TABLE IF NOT EXISTS %splayers (
                    uuid          VARCHAR(36) NOT NULL PRIMARY KEY,
                    name          VARCHAR(16) NOT NULL,
                    first_join    BIGINT      NOT NULL,
                    last_seen     BIGINT      NOT NULL,
                    last_ip       VARCHAR(45) NULL,
                    last_world    VARCHAR(64) NULL,
                    last_x        DOUBLE      NULL,
                    last_y        DOUBLE      NULL,
                    last_z        DOUBLE      NULL,
                    last_gamemode VARCHAR(16) NULL
                )
                """.formatted(p), "players");

        executeRaw(sql, """
                CREATE TABLE IF NOT EXISTS %smail (
                    id          BIGINT       NOT NULL AUTO_INCREMENT,
                    recipient   VARCHAR(36)  NOT NULL,
                    sender      VARCHAR(36)  NOT NULL,
                    sender_name VARCHAR(16)  NOT NULL,
                    message     VARCHAR(512) NOT NULL,
                    sent_at     BIGINT       NOT NULL,
                    is_read     BOOLEAN      NOT NULL DEFAULT FALSE,
                    PRIMARY KEY (id)
                )
                """.formatted(p), "mail");

        createIndex(sql, "idx_" + p + "cooldowns_expires", p + "cooldowns", "expires_at");
        createIndex(sql, "idx_" + p + "players_name", p + "players", "name");
        createIndex(sql, "idx_" + p + "mail_recipient", p + "mail", "recipient");
    }

    private void executeRaw(@NotNull SQLManager sql, @NotNull String ddl, @NotNull String name) {
        try {
            sql.executeSQL(ddl);
            plugin.getLogger().info("Table ready: " + name);
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to create table " + name + ": " + e.getMessage());
        }
    }

    private void createIndex(@NotNull SQLManager sql,
                             @NotNull String indexName,
                             @NotNull String table,
                             @NotNull String column) {
        try {
            sql.executeSQL("CREATE INDEX " + indexName + " ON " + table + "(" + column + ")");
        } catch (Exception _) {
            // Индекс уже существует — ок
        }
    }

    /**
     * @return {@link SQLManager} или {@code null}, если MineSQL не загружен / плагин выключен.
     * Не блокирует и не ждёт миграцию — для синхронных чтений используйте {@link #sqlReadyOrNull()}.
     */
    public @Nullable SQLManager sqlOrNull() {
        return closed ? null : sqlManager;
    }

    /**
     * Синхронный доступ: ждёт окончания миграции (для API-методов и тестов).
     * Из игрового потока не вызывать — только {@link #queryAsync}/{@link #updateAsync}.
     */
    public @Nullable SQLManager sqlReadyOrNull() {
        SQLManager sql = sqlOrNull();
        if (sql != null) awaitReady();
        return sql;
    }

    /** Доступно ли хранилище прямо сейчас. */
    public boolean isAvailable() {
        return sqlOrNull() != null;
    }
}
