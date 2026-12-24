package ru.terracraft.core.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.terracraft.core.TerraCorePlugin;
import ru.terracraft.core.config.AdminToolsConfig;

import module java.base;
import java.sql.Connection;
import java.sql.Statement;

/**
 * Единая точка работы с хранилищем: чистый JDBC + пул HikariCP.
 *
 * <p>Поддерживаются два бэкенда (секция {@code storage} в config.yml):
 * <ul>
 *   <li><b>mariadb</b> — внешний сервер MariaDB/MySQL (jdbc:mariadb);</li>
 *   <li><b>h2</b> — встроенная файловая БД (H2 в MySQL-режиме), работает без внешних сервисов.</li>
 * </ul>
 *
 * <p><b>Потоки:</b> все запросы из игрового потока должны выполняться через
 * {@link #queryAsync} / {@link #updateAsync} — они работают на пуле
 * <b>виртуальных потоков</b> (Java 25), а не на главном потоке.
 * Синхронный доступ ({@link #querySync}) — только из фоновых потоков и API.
 *
 * <p><b>Миграция:</b> DDL выполняется в фоне ({@link #attach}); асинхронные
 * операции автоматически ждут её завершения (CompletableFuture-цепочка),
 * синхронные — через {@link #querySync} (внутри тоже ждёт {@code ready}).
 */
public class StorageManager {

    /** Допустимый префикс таблиц: только буквы, цифры и подчёркивание. */
    private static final Pattern PREFIX_PATTERN = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final String DEFAULT_PREFIX = "tc_";

    private final TerraCorePlugin plugin;

    /**
     * Виртуальные потоки (Java 21+/25): блокирующий JDBC-вызов на каждый запрос
     * не занимает платформенный поток из пула. Потоки именуются для дампов.
     */
    private final ExecutorService dbExecutor = Executors.newThreadPerTaskExecutor(
            Thread.ofVirtual().name("TerraCore-DB-", 0).factory());

    private volatile HikariDataSource dataSource;
    private volatile boolean closed;

    /** Фоновая миграция; все запросы чейнятся на неё. */
    private volatile CompletableFuture<Void> ready = CompletableFuture.completedFuture(null);

    private volatile String prefixSource;
    private volatile String prefixCache;

    public StorageManager(@NotNull TerraCorePlugin plugin) {
        this.plugin = plugin;
    }

    // ============ Подключение ============

    /** Подключение по настройкам из config.yml. Ошибки не роняют плагин — только лог. */
    public void init() {
        AdminToolsConfig.Storage cfg = plugin.config().get().storage();

        if (cfg.isDisabled()) {
            plugin.getLogger().info("Storage disabled in config.yml (storage.type = " + cfg.type() + ").");
            return;
        }

        String jdbcUrl;
        String user;
        String password;
        String label;

        if (cfg.isH2()) {
            Path file = plugin.getDataFolder().toPath()
                    .resolve(cfg.h2File() == null || cfg.h2File().isBlank() ? "data/terracore" : cfg.h2File())
                    .toAbsolutePath();
            try {
                if (file.getParent() != null) Files.createDirectories(file.getParent());
            } catch (IOException e) {
                plugin.getLogger().warning("Не удалось создать папку для H2: " + e.getMessage());
            }
            // MODE=MySQL — единый диалект DDL с MariaDB (AUTO_INCREMENT и т.п.)
            jdbcUrl = "jdbc:h2:file:" + file + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE";
            user = "sa";
            password = "";
            label = "H2 (" + file.getFileName() + ")";
        } else {
            jdbcUrl = "jdbc:mariadb://" + cfg.host() + ":" + cfg.port() + "/" + cfg.database()
                    + "?useUnicode=true&characterEncoding=utf8&createDatabaseIfNotExist=true";
            user = cfg.username();
            password = cfg.password();
            label = "MariaDB (" + cfg.host() + ":" + cfg.port() + "/" + cfg.database() + ")";
        }

        try {
            attach(jdbcUrl, user, password,
                    cfg.poolSize(), cfg.connectionTimeoutSeconds());
            plugin.getLogger().info("Storage connected: " + label);
        } catch (Exception e) {
            plugin.getLogger().severe("Storage init failed — " + label + ": " + e.getMessage());
            plugin.getLogger().severe("Проверьте секцию storage в config.yml. "
                    + "Плагин продолжит работу без сохранения состояний.");
        }
    }

    /**
     * Подключиться к произвольному JDBC URL и запустить миграцию схемы.
     * Используется в {@link #init()} и в тестах (H2 in-memory).
     */
    public void attach(@NotNull String jdbcUrl,
                       @Nullable String username,
                       @Nullable String password) {
        attach(jdbcUrl, username, password, 8, 10);
    }

    public void attach(@NotNull String jdbcUrl,
                       @Nullable String username,
                       @Nullable String password,
                       int poolSize,
                       int timeoutSeconds) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(jdbcUrl);
        // Драйвер задаём явно: в fat-jar service-файл META-INF/services/java.sql.Driver
        // может содержать не все драйверы (сливается shadow-плагином).
        String driver = driverFor(jdbcUrl);
        if (driver != null) hc.setDriverClassName(driver);
        if (username != null) hc.setUsername(username);
        if (password != null) hc.setPassword(password);
        hc.setMaximumPoolSize(Math.max(2, poolSize));
        hc.setMinimumIdle(1);
        hc.setConnectionTimeout(Math.max(1, timeoutSeconds) * 1000L);
        hc.setInitializationFailTimeout(Math.max(1, timeoutSeconds) * 1000L);
        hc.setPoolName("TerraCore-Pool");

        HikariDataSource ds = new HikariDataSource(hc);

        // Повторный attach (например, в тестах после init()) — закрываем предыдущий пул,
        // иначе он утекает вместе с housekeeper-потоком HikariCP.
        HikariDataSource previous = this.dataSource;

        this.closed = false;
        this.dataSource = ds;
        if (previous != null && previous != ds) {
            try {
                previous.close();
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Не удалось закрыть предыдущий пул: " + e.getMessage());
            }
        }
        this.ready = CompletableFuture.runAsync(() -> migrate(ds), dbExecutor)
                .exceptionally(err -> {
                    plugin.getLogger().severe("Storage migration failed: " + err.getMessage());
                    return null;
                });
    }

    /** Драйвер по JDBC-URL (оба входят в fat-jar). */
    private static @Nullable String driverFor(@NotNull String jdbcUrl) {
        if (jdbcUrl.startsWith("jdbc:h2:")) return "org.h2.Driver";
        if (jdbcUrl.startsWith("jdbc:mariadb:")) return "org.mariadb.jdbc.Driver";
        return null;
    }

    /** Дождаться завершения фоновой миграции. */
    public void awaitReady() {
        try {
            ready.join();
        } catch (Exception ignored) {
            // миграция уже залогировала ошибку
        }
    }

    public void close() {
        this.closed = true;
        awaitReady();

        // Даём уже поставленным в очередь записям (quit-сохранения и т.п.) доиграть,
        // пока пул ещё открыт.
        dbExecutor.shutdown();
        try {
            if (!dbExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                dbExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            dbExecutor.shutdownNow();
        }

        HikariDataSource ds = dataSource;
        dataSource = null;
        if (ds != null) ds.close();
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

    // ============ Операции ============

    /** Задача чтения/записи, выполняемая на выделенном соединении. */
    @FunctionalInterface
    public interface SqlQueryTask<R> {
        R run(Connection connection) throws Exception;
    }

    /** Задача записи, выполняемая на выделенном соединении. */
    @FunctionalInterface
    public interface SqlUpdateTask {
        void run(Connection connection) throws Exception;
    }

    /**
     * Асинхронное чтение. Ждёт окончания миграции, затем выполняет задачу.
     * Если хранилище недоступно — возвращает {@code fallback}.
     * Ошибки логируются, наружу не выбрасываются.
     */
    public <R> @NotNull CompletableFuture<R> queryAsync(@NotNull String logContext,
                                                        @Nullable R fallback,
                                                        @NotNull SqlQueryTask<R> task) {
        HikariDataSource ds = dataSource;
        if (ds == null || closed) return CompletableFuture.completedFuture(fallback);

        return ready.thenCompose(_ -> CompletableFuture.supplyAsync(() -> {
            try (Connection c = ds.getConnection()) {
                return task.run(c);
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
        HikariDataSource ds = dataSource;
        if (ds == null || closed) return CompletableFuture.completedFuture(false);

        return ready.thenCompose(_ -> CompletableFuture.supplyAsync(() -> {
            try (Connection c = ds.getConnection()) {
                task.run(c);
                return true;
            } catch (Exception e) {
                plugin.getLogger().warning(logContext + ": " + e.getMessage());
                return false;
            }
        }, dbExecutor));
    }

    /**
     * Синхронное выполнение (блокирует поток!). Только для фоновых потоков
     * и публичного API — не вызывать из игрового потока.
     */
    public <R> @Nullable R querySync(@NotNull String logContext,
                                     @Nullable R fallback,
                                     @NotNull SqlQueryTask<R> task) {
        HikariDataSource ds = dataSource;
        if (ds == null || closed) return fallback;

        awaitReady();
        try (Connection c = ds.getConnection()) {
            return task.run(c);
        } catch (Exception e) {
            plugin.getLogger().warning(logContext + ": " + e.getMessage());
            return fallback;
        }
    }

    /** Доступно ли хранилище прямо сейчас. */
    public boolean isAvailable() {
        return !closed && dataSource != null;
    }

    /** Человекочитаемое описание бэкенда для баннера/логов. */
    public @NotNull String backendName() {
        AdminToolsConfig.Storage cfg = plugin.config().get().storage();
        if (cfg.isDisabled()) return "disabled";
        return cfg.isH2() ? "H2" : "MariaDB";
    }

    // ============ Миграция ============

    private void migrate(@NotNull HikariDataSource ds) {
        String p = prefix();

        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            execute(st, """
                    CREATE TABLE IF NOT EXISTS %scooldowns (
                        uuid        VARCHAR(36) NOT NULL,
                        command_key VARCHAR(32) NOT NULL,
                        expires_at  BIGINT      NOT NULL,
                        PRIMARY KEY (uuid, command_key)
                    )
                    """.formatted(p), "cooldowns");

            execute(st, """
                    CREATE TABLE IF NOT EXISTS %sstates (
                        uuid        VARCHAR(36)  NOT NULL,
                        state_key   VARCHAR(32)  NOT NULL,
                        state_value VARCHAR(64)  NOT NULL,
                        updated_at  BIGINT       NOT NULL,
                        PRIMARY KEY (uuid, state_key)
                    )
                    """.formatted(p), "states");

            execute(st, """
                    CREATE TABLE IF NOT EXISTS %sstats (
                        uuid        VARCHAR(36) NOT NULL,
                        command_key VARCHAR(32) NOT NULL,
                        uses        BIGINT      NOT NULL DEFAULT 0,
                        last_used   BIGINT      NOT NULL,
                        PRIMARY KEY (uuid, command_key)
                    )
                    """.formatted(p), "stats");

            execute(st, """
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

            execute(st, """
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

            createIndex(st, "idx_" + p + "cooldowns_expires", p + "cooldowns", "expires_at");
            createIndex(st, "idx_" + p + "players_name", p + "players", "name");
            createIndex(st, "idx_" + p + "mail_recipient", p + "mail", "recipient");
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    private void execute(@NotNull Statement st, @NotNull String ddl, @NotNull String name) {
        try {
            st.executeUpdate(ddl);
            plugin.getLogger().info("Table ready: " + name);
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to create table " + name + ": " + e.getMessage());
        }
    }

    private void createIndex(@NotNull Statement st,
                             @NotNull String indexName,
                             @NotNull String table,
                             @NotNull String column) {
        try {
            // Поддерживается и MariaDB, и H2
            st.executeUpdate("CREATE INDEX IF NOT EXISTS " + indexName + " ON " + table + "(" + column + ")");
        } catch (Exception e) {
            plugin.getLogger().warning("Index " + indexName + " skipped: " + e.getMessage());
        }
    }
}
