# Changelog

Все заметные изменения в TerraCraftCore.

Формат — [Keep a Changelog](https://keepachangelog.com/ru/1.1.0/).
Версионирование — [Semantic Versioning](https://semver.org/lang/ru/).

---

## [Unreleased]

### Added
- **Spotless** (`google-java-format 2.0.0`) — форматирование Java запускается перед каждой компиляцией
  (`spotlessApply` → `compileJava`), проверка — в `check`.
- **Licenser** — MIT-заголовок из `LICENSE_HEADER` во всех `.java` (добавлен в 99 файлов),
  `updateLicenses` работает перед `spotlessApply`, `checkLicenses` — в `check`.
- **SpotBugs** (`effort = MAX`, `confidence = MEDIUM`, `ignoreFailures = true`) — HTML/XML-отчёты
  в `build/reports/spotbugs/`.
- CI `build.yml` — сборка/тесты на каждый пуш и PR, выгрузка jar-ов и отчётов; `dependabot.yml` —
  еженедельные PR на обновления Gradle-зависимостей и GitHub Actions.

### Changed
- Зависимости: `HikariCP` 6.3.0 → **7.0.2**, `mariadb-java-client` 3.5.3 → **3.5.11**,
  `snakeyaml` 2.2 → **2.5**.
- Весь Java-код приведён к google-java-format (2 пробела, порядок импортов).
- `README.md` — бейдж CI ведёт на `build.yml`, новый раздел «Качество кода»;
  `CONTRIBUTING.md` — актуальные правила стиля (форматирование и лицензии — автоматом).

### Fixed
- (пусто)

---

## [1.2.0] — 2026-12-24

### Added
- **Хранилище на чистом JDBC**: `HikariCP` + драйверы `org.mariadb.jdbc` и `org.h2` в fat-jar.
  Бэкенды: `storage.type: h2` (встроенная файловая БД, по умолчанию), `mariadb`, `none`.
  EasySQL и плагин MineSQL больше не нужны.
- **`/terracore` без аргументов** и `/terracore help` — справка с кликабельными подкомандами
  (клик — выполнить, наведение — подсказка); недоступные по правам подкоманды скрыты.
- `/getpos` — координаты кликабельны (копируют всю тройку `x y z` в буфер обмена).
- `/gc` — визуальная полоска заполнения памяти (10 сегментов, цвет по порогам).
- `/list` — при наведении на имя показываются мир и пинг игрока.
- `afk.kickAfterSeconds` наконец работает: AFK-игроки кикаются после N секунд AFK
  (кроме `terracraft.core.afk.bypass`). Новый ключ локализации `afk.kicked`.
- Новые ключи локализации: `storage.unavailable`, `help.*`, `gc.bar`, `getpos.copy.hover`, `list.hover`.
- `Sql` — маленькая JDBC-обёртка (`update`/`queryOne`/`queryList`, только `PreparedStatement`).

### Changed
- `StorageManager` переписан: `attach(jdbcUrl, user, password)` + `queryAsync`/`updateAsync`/`querySync`,
  `close()` дожидается очереди записей (quit-сохранения не теряются при выключении).
- `StateStore`, `StatsService`, `MailService`, `PlayerCacheService`, `CooldownManager` — на JDBC.
  Инкремент статистики — переносимый `UPDATE` → `INSERT` → `UPDATE` (без `ON DUPLICATE KEY`).
- `paper-plugin.yml`: зависимость MineSQL удалена; `storage` в `config.yml` расширена
  (`type`, хост/порт/база/логин/пароль, `h2-file`, `pool-size`, `connection-timeout-seconds`).
- `StartupBanner` и bStats-график `storage` показывают реальный бэкенд (H2/MariaDB/disabled).

### Fixed
- `/hat`: `hat.returnOldHelmet: false` теперь реально уничтожает старый шлем (раньше только молчал).
- `/weather lock sun`: фиксирует ясную погоду через `clearWeatherDuration` (раньше дождь возвращался сам).
- `/mail send`: право `terracraft.core.mail.others` проверяется; ошибки хранилища показывают `storage.unavailable`
  вместо `reload.failed`.
- `/enderchest <игрок>`: инвентарь открывается в потоке смотрящего (Folia-safe).
- `/compass`: скрытие BossBar и таймер окончания выполняются в потоке игрока (Folia-safe).
- `/enchant`: зачарованные книги можно зачаровать без права `enchant.unsafe`.
- `/itemlore list`: строки показываются как компоненты, а не сырые MiniMessage-теги.
- Кулдауны `god` и `spawnmob` (были мёртвой настройкой), а также `fly`/`vanish` для целей `/fly <игрок>`,
  `/vanish <игрок>` теперь учитываются.
- `/time smooth`, `/burn`, `/ice`, `/near` читают лимиты/значения по умолчанию из конфига в рантайме — `/tc reload` работает.
- `CooldownManager`: гонка фонового `preload` (устаревший результат после quit больше не блокирует загрузку).
- Алиасы `extinguish` (`/ext`) и `kill` (`/suicide`) убраны — конфликтовали с ванильными командами.
- `Cmd`: статика (`ROOTS`, ссылка на плагин) очищается при выключении (`Cmd.clear()`).
- `build.gradle`: убраны предупреждения Groovy-синтаксиса (совместимость с Gradle 10).

### Compatibility
- **Paper 26.x / Folia 26.x**: `api-version` понижен до `26.1`, сборка идёт против `paper-api:26.1.2.build.74-stable`
  (код также проверен компиляцией против `dev.folia:folia-api:26.1.2.build.8-stable`) — плагин грузится на 26.1, 26.2, 26.3.
- **Folia-безопасность**: все сообщения/звуки/титры/диалоги игрокам отправляются через `EntityScheduler`
  (`Tasks.forPlayer`), AFK-проверка каждого игрока — в его потоке, `AfkListener` чат-событие — в поток игрока;
  `/tree` выполняет `place feature` через `RegionScheduler` и `execute in <измерение>` (корректный мир на Paper и Folia).
- `Tasks.detectFolia()` — запасное определение по имени сервера, если внутренний класс Folia переименуют.
- **JitPack**: `jitpack.yml` → `./gradlew publishToMavenLocal -x test`, `gradle.properties` (`-Xmx2g`);
  проверить сборку из чистого клона: `./gradlew publishToMavenLocal -x test`.

---

## [1.1.0] — 2026-12-17

### Added
- **Нативные команды (Paper Brigadier)**: команды переведены с CommandAPI на `LifecycleEvents.COMMANDS`
  и внутренний каркас `Cmd`/`Arg`/`CmdArgs`; CommandAPI удалён из зависимостей и `paper-plugin.yml`.
  Одинаковые корни (`/heal`, `/time`, `/vanish`, ...) сливаются в одно дерево; права — Brigadier `requires`;
  добавлен ключ локализации `player.only`.
- **Folia**: `folia-supported: true`; действия над игроками — через `EntityScheduler` (`Tasks.forPlayer`),
  мутации миров (`/time`, `/weather`) — через глобальный регион, vanish-видимость — в потоках зрителей,
  `/near` читает позиции в потоках игроков, `/gc`-обход миров отключён на Folia.
- **`TreeCommand`**: вместо устаревшего `World#generateTree` — ванильный `/place feature`
  (22 типа деревьев/грибов, включая cherry, mangrove, pale_oak, crimson/warped).
- **Фоновая миграция БД**: `StorageManager.attach(SQLManager)` запускает DDL на виртуальных потоках;
  все `queryAsync`/`updateAsync` автоматически ждут её (`ready`-future), синхронные API-пути — `sqlReadyOrNull()`.
- **`TerraCoreAPI#gamemodeAsync(UUID)`** — асинхронное чтение сохранённого GameMode (память → БД).
- **`ServerMetrics`** — общий кэш серверных метрик (TPS/память/чанки/сущности, TTL 5 c) для `/gc` и PAPI.
- **`PlaceholderHookTest`** + `me.clip:placeholderapi` в тестовых зависимостях (41 тест в наборе).
- `paper-plugin.yml`: описания для всех 83 прав, `folia-supported: true`.
- `StorageManager.attach(...)` как тестовая точка подключения SQLManager (H2 и т.п.).
- **Java 25 в коде**: `import module java.base;` (JEP 511) в 39 файлах, unnamed variables `_`
  (JEP 456), `List.getFirst()` (SequencedCollection), `Files.writeString`, `Math.clamp`, `Locale.of`,
  pattern matching / record patterns в `switch`.
- **Виртуальные потоки для БД** (`Thread.ofVirtual().name("TerraCore-DB-", 0)`): блокирующие JDBC-вызовы
  не занимают платформенные потоки; executor закрывается в `StorageManager#close()`.
- **Paper 26.2 / Java 25**: сборка переведена на `paper-api:26.2.build.135-stable`, `api-version: '26.2'`,
  MockBukkit `v26.2`, JUnit 6.1.3, `-Xlint:all` и `-parameters` в компиляторе.
- Нативные диалоги подтверждения (`io.papermc.paper.dialog.Dialog`) для `/repair all`, `/heal`, `/feed`;
  при недоступности — прежние кнопки в чате.
- `TerraCoreAdminAPI#cacheAsync(...)` — асинхронное чтение офлайн-кэша.
- Публичный `TerraCoreAPI` без изменений; добавлены тесты на менеджеры, кулдауны и плейсхолдеры.
- bStats: кастомные графики (хранилище, команды, число локалей).
- Секция `permissions:` в `paper-plugin.yml` (все ноды с `default: op`).

### Changed
- `PlaceholderHook` — `switch`-диспетчер вместо цепочки `if (key.equals(...))`; `/gc`-команда использует `ServerMetrics`.
- `LangManager`: новые ключи локализации дописываются в конец файла (append-only) — комментарии пользователя сохраняются.
- `StatsService`: upsert без deprecated `VALUES(col)` (портабельно, совместимо с H2 MySQL-режимом).
- CI: `gradle/actions/setup-gradle@v4` в обоих workflow; Gradle wrapper обновлён до 9.4.1 (jar + distributionUrl).
- **Планировщики**: `BukkitScheduler`/`BukkitRunnable` заменены на `GlobalRegionScheduler`,
  `AsyncScheduler` и `EntityScheduler` (`Tasks`-хелпер). BossBar `/compass` привязан к сущности игрока,
  задачи корректно отменяются в `onDisable`.
- **Все обращения к БД — вне главного потока**: чтение состояний на входе (god/fly/gamemode/vanish/mail),
  кулдауны (фоновый `preload`), почта, `/whois`, `/seen`, статистика. Запись идёт на пуле EasySQL.
- `MailService#unreadCount` — неблокирующий кэш с TTL (важно для PAPI-плейсхолдеров).
- `CooldownManager#remaining` больше не ходит в БД (память + фоновый preload).
- Кэш `/gc`-метрик в PAPI (чанки/сущности — не чаще раза в 5 c и только в главном потоке).
- `LangManager` парсит YAML через SnakeYAML (с откатом на построчный парсер), детерминированный
  индекс локалей, единый статический `MiniMessage`.
- `StartupBanner` и `/tc info` — Adventure-компоненты и `ServerBuildInfo` вместо ANSI-escape и `Bukkit.getVersion()`.
- `SkullCommand` — Data Components (`CUSTOM_NAME`, `PROFILE`) вместо `SkullMeta#setOwningPlayer`.
- `SpawnMobCommand` — `switch`-паттерны, `ThreadLocalRandom`, `Math.clamp`, изоляция ошибок спавна.
- `/enchant` и `/give` читают лимиты из конфига на каждый вызов — `/tc reload` применяется сразу.
- `AfkListener` троттлит обновление активности при движении (не чаще раза в секунду).

### Fixed
- `ServerMetrics`: при недоступном API TPS (тестовое окружение) возвращаются нейтральные 20.0 вместо исключения.
- `MailService.forget(uuid)` вызывается при выходе игрока — кэш unread не растёт бесконечно.
- Убраны неиспользуемые импорты (9 файлов).
- **MiniMessage-инъекция**: строковые значения плейсхолдеров подставляются как `unparsed`
  (текст писем `/mail`, имена, аргументы больше не могут внедрять `<click:...>` / `<hover:...>`).
  Локализованные значения передаются как готовые `Component`.
- Удалена мёртвая Bukkit-metadata `vanished` (пакет `org.bukkit.metadata` устарел в 26.2).
- `PlayerCacheService#record` больше не читает состояние игрока из асинхронного потока
  (снимок формируется в главном потоке).
- Префикс таблиц из конфига валидируется (`[A-Za-z0-9_]{1,16}`) — защита от SQL-инъекции.
- `VanishManager.toggle()` возвращает явное новое состояние; видимость применяется через
  `restoreVisibility()` (без дублирования кода в `PlayerQuitListener`).
- `StorageManager#close()` вызывается в `onDisable`, bStats корректно останавливается.

### Deprecated / Removed
- `GodManager/FlyManager/GamemodeManager/VanishManager#restore(Player)` (синхронные) —
  заменены на `applyRestored(...)` с заранее загруженным значением.
- `FlyManager#isFlying(Player)` (deprecated) — удалён, используйте `isFlying(UUID)`.
- `VanishManager.VANISH_METADATA` — удалён.

---

## [1.0.3] — 2026-10-22

### Added

**Публичный API**
- `TerraCoreAPI` — безопасные данные о состоянии игрока (god/fly/vanish/afk/mail/cooldown).
- `TerraCoreAdminAPI` — чувствительные данные (IP, координаты, first/last join) с проверкой права `terracraft.core.api.sensitive`.
- `PlayerSnapshot` DTO — снимок офлайн-игрока (`ru.terracraft.api.dto`).
- События: `TerraGodChangeEvent`, `TerraFlyChangeEvent`, `TerraVanishChangeEvent`, `TerraAfkChangeEvent` (наследуют `TerraStateChangeEvent`).
- Регистрация обоих API в `ServicesManager` при `onEnable()`.
- Методы `TerraCoreAPI`: `level`, `exp`, `saturation`, `walkSpeed`, `flySpeed`, `canSee`.
- Методы для офлайн-игроков: `isFlying(UUID)`, `gamemode(UUID)` — читают память или БД.

**AFK-детект**
- `AfkManager` — AFK-статус с `lastActivity`, `touch`, `set`, `toggle`, `clear`.
- `AfkTask` — авто-детект по таймауту (`afk.timeout-seconds`).
- `AfkListener` — трекинг активности (join/move/chat/command/interact).
- `/afk [player]` — toggle себе или другому (право `terracraft.core.afk.others`).
- `afk.bypass` — не помечать игрока AFK автоматически.
- PAPI: `%terracore_afk%`, `%terracore_afk_count%`.

**Почта**
- `/mail send|inbox|read|clear|unread` — внутренняя почта (offline-сообщения).
- `MailService` — таблица `tc_mail`, методы `send`, `inbox`, `find`, `unreadCount`, `markRead`, `clearRead`.
- Уведомление о непрочитанных при входе.
- PAPI: `%terracore_mail_unread%`.

**Локализация**
- `/tc lang` — список локалей, % заполнения, missing-ключи.
- Per-locale валидация: `LangManager.validateAllKeys()` проверяет **каждую** локаль.
- Метод `missingKeys(Locale)` — для команды и валидации.
- `LocaleStats` record — статистика для `/tc lang`.
- Логи: `Loaded built-in locale` vs `Loaded custom locale` + количество ключей.

**Команды**
- `/compass` — BossBar-компас с настраиваемым цветом, стилем, периодом.
- `/time smooth` — плавная смена времени с настраиваемой длительностью.
- `/hat` — только блоки, `hat.others` для других игроков.
- `/skull` — поддержка офлайн-игроков.
- `/burn`, `/ice` — права `.others`, `default-seconds` / `max-seconds` в конфиге.
- `/near` — `default-radius` в конфиге.
- `/ping` — цветовые пороги (`good-threshold`, `bad-threshold`).
- `/enchant` — `enchant.unsafe` для обхода ограничений (книги, топоры).
- `/give` — `give.max-amount` в конфиге.
- `/spawnmob` — `spawn-mob.max-count`, `max-health`, `spread-radius`.
- `/weather unlock` — длительности из конфига.
- `/speed 0` — сброс на `speed.walk-default` / `fly-default`.

**PAPI**
- `%terracore_gc_*%` — 17 плейсхолдеров для `/gc` (TPS, память, чанки, сущности, аптайм).
- `%terracore_ping_color%`, `%terracore_ping_colored%` — цвет по порогам.
- `%terracore_compass%`, `%terracore_compass_localized%`, `%terracore_compass_sector%`.
- `%terracore_world_time%`, `%terracore_world_time_name%`, `%terracore_world_weather%`, `%terracore_world_weather_name%`.
- `%terracore_fire_ticks%`, `%terracore_freeze_ticks%`, `%terracore_burning%`, `%terracore_frozen%`.
- `%terracore_walk_speed%`, `%terracore_fly_speed%`.
- `%terracore_vanished_list%` — имена vanished через запятую.
- `%terracore_enchant_max%`, `%terracore_give_max%`, `%terracore_spawnmob_max%`, `%terracore_near_radius%`, `%terracore_compass_duration%` — лимиты из конфига.

**Конфиг**
- 14 новых разделов: `afk`, `compass`, `spawn-mob`, `time`, `weather`, `speed`, `burn`, `ice`, `near`, `ping`, `enchant`, `give`, `cooldowns.cleanup-period-minutes`, `vanish.reapply-period-ticks`.

**Инфраструктура**
- `VanishTask` — период из `vanish.reapply-period-ticks`.
- `CooldownManager` — период очистки из `cooldowns.cleanup-period-minutes`.
- `StartupBanner` — реальная проверка Storage/Languages, статус «with warnings».
- `CHANGELOG.md`, `CONTRIBUTING.md`, `.gitignore`.
- GitHub Actions: авто-релиз JAR при пуше тега `v*`.
- `docs/API.md`, `docs/PAPI.md`, `docs/EXAMPLES.md` — полная документация для разработчиков.

### Changed
- **Переименование:** `Core` → `TerraCraftCore`.
  - `paper-plugin.yml`: `name: TerraCraftCore`.
  - `settings.gradle`: `rootProject.name = 'TerraCraftCore'`.
  - JAR: `TerraCraftCore-<version>.jar` (толстый) + `TerraCraftCore-<version>-api.jar` (API).
  - JitPack: `com.github.luci4ka:TerraCraftCore`.
- **JitPack-классификатор:** `thin` → `api`.
  - `compileOnly 'com.github.luci4ka:TerraCraftCore:v1.0.3:api'`
  - `docs/API.md`, `docs/EXAMPLES.md`, `README.md` обновлены.
- `WeatherCommand` — читает `weather.*` из конфига (раньше — жёсткие константы).
- `TerraCorePlugin` — `reloadAll()` перезапускает `VanishTask`, `CooldownManager`, `AfkTask` с новыми периодами.
- `TerraCorePlugin` — `onEnable()` использует единый `PluginManager` (`pm`) вместо повторных `getServer().getPluginManager()`.
- `GcCommand` — красивый вывод: блоки «Сервер / Память / Мир», TPS с цветом, память с процентом.
- `PlaceholderHook` — 30+ плейсхолдеров (было 19).
- `LangKey` — ~200 ключей (было ~150) + `AFK_*`, `MAIL_*`.
- `.lang` → `.yml` — плоский YAML, ключи с точками в кавычках.
- `StatsService` — `INSERT ... ON DUPLICATE KEY UPDATE` (атомарный upsert, без гонки).
- `MailService.inbox` — `.setLimit(limit)` в SQL вместо ручной обрезки.
- `MessageService.confirm` — fallback на дефолтные `[✔ Да]` / `[✘ Нет]` вместо тихого warning.
- `LangManager` — `readFromJar` логирует `Created` / `Updated` для встроенных локалей.

### Fixed
- `PlayerJoinListener` — vanish без права: флаг снимается при `restore()`.
- `PlayerQuitListener` — `clearMemoryOnly` для fly/god (утечка памяти).
- `PlayerQuitListener` — `afk().clear(id)` при выходе.
- `VanishTask` — `firstError` вместо `started` (стектрейс один раз).
- `LangManager` — `resolver()` поддерживает `Component` (для `Component.translatable`).
- `ConfirmManager` — `start()` идемпотентен, `stop()` для `onDisable`.
- `CompassCommand` — убран мёртвый код `sector`.
- `EnchantCommand` — ключ `enchantment.minecraft.*` вместо `minecraft.*`.
- `TerraCoreCommand` — `getPluginMeta()` вместо `getDescription()`.
- `GamemodeManager` — `clear()` чистит `current` (утечка памяти).
- `AfkListener.onMove` — защита от `IllegalArgumentException` при смене мира.
- `AfkListener.onChat` — `AsyncChatEvent` + `runTask` (не вызывать `callEvent` из async).
- `LangManager` — `getSavedGamemode(UUID)` для офлайн-игроков (API).
- **JitPack** — `compileOnly` теперь видит `ru.terracraft.api.*` (артефакт `-api.jar` публикуется корректно).
- `playerstatsnew` — добавлен `metadataSources { gradleMetadata(); mavenPom() }` для JitPack.

### Removed
- `H2`, `HikariCP`, `MariaDB` из релоцированных (MineSQL — внешний плагин).
- `ParsedLang` — не используется.
- `MemoryLeakTest`, `IntegrationTest` — не работают без MockBukkit.
- `storage.type`, `storage.h2-file`, `storage.mariadb-*` — заменено на MineSQL.
- `vanish.announce-on-vanish`, `general.show-usage-on-error` — не используются.
- Дублирующийся комментарий в `en_us.yml` (секция 12).

---

## [1.0.2] — 2026-10-21

### Added
- (без изменений — только тесты в этой версии)

### Changed
- (без изменений)

### Fixed
- (без изменений)

> **Примечание:** версия `1.0.2` была промежуточной — основные изменения вошли в `1.0.3`.

---

## [1.0.0] — 2026-04-04

### Added
- Первый релиз.
- 40+ команд: `/god`, `/fly`, `/vanish`, `/gamemode`, `/heal`, `/feed`, `/speed`, `/burn`, `/ice`, `/ext`, `/suicide`, `/repair`, `/enchant`, `/give`, `/hat`, `/more`, `/skull`, `/tree`, `/itemname`, `/itemlore`, `/spawnmob`, `/workbench`, `/anvil`, `/loom`, `/grindstone`, `/stonecutter`, `/smithingtable`, `/enderchest`, `/weather`, `/time`, `/ptime`, `/pweather`, `/top`, `/jump`, `/compass`, `/gc`, `/getpos`, `/depth`, `/whois`, `/seen`, `/near`, `/list`, `/ping`, `/terracore`.
- Локализация RU/EN, каскад локалей.
- Конфиг на 8 разделов (configlib).
- Storage через MineSQL (MariaDB).
- Persistent state: god/fly/vanish/gamemode.
- Статистика команд.
- Офлайн-кэш для `/seen` и `/whois`.
- PAPI: 19 плейсхолдеров.
- bStats, updater.
- Тесты на MockBukkit.

---

## Ссылки

- [Keep a Changelog](https://keepachangelog.com/ru/1.1.0/)
- [Semantic Versioning](https://semver.org/lang/ru/)
- [Conventional Commits](https://www.conventionalcommits.org/ru/)
- [JitPack — TerraCraftCore](https://jitpack.io/#luci4ka/TerraCraftCore)