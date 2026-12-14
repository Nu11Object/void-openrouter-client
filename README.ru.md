[English](README.md) | **Русский**

![Void banner logo](./assets/banner_logo.png)
![About Header](./assets/header_about.png)

Void - это чат-клиент для API [OpenRouter](https://openrouter.ai): просматривайте каталог
моделей, закрепляйте любимые и общайтесь с ними в одном приложении, которое работает на **Android**,
**iOS** и **Desktop** (Windows, macOS, Linux).

**[Скачать последний релиз](https://github.com/Nu11Object/void-openrouter-client/releases/latest)** · [Сборка из исходников](#сборка-из-исходников)

> **Для пользователей из России.** OpenRouter ограничивает доступ из РФ.
> Используйте VPN в режиме **TUN**.

<br>

![Important Header](./assets/header_important.png)
**Это учебный / портфолио-проект.** Он не является активно поддерживаемым продуктом. Вы можете
**форкнуть или склонировать** репозиторий и развивать его в своём направлении.

<br>

![Features Header](./assets/header_features.png)

#### Чат

- Диалоги и сообщения хранятся локально
- Потоковая генерация ответов
- Прикрепление изображений к запросам
- Поддержка thinking (рассуждений) и веб-поиска
- Панель Tune: настройка параметров генерации активной модели
- Повторная генерация последнего ответа
- Аккуратная обработка ошибок: неудачные генерации сохраняются в диалоге, и их можно повторить
- Закрепляйте любимые модели и быстро переключайтесь между ними

#### Каталог моделей

- Загружает все модели OpenRouter: и **Chat**, и **Image**
- Найдите модель и сразу начните ей пользоваться или закрепите на потом
- Показывает название модели, размер контекстного окна и цену за 1M токенов
- Фильтрация моделей по цене, контекстному окну, возможностям и модальностям

#### Настройки

- Тема: **Light**, **Dark** или **System** (по умолчанию)
- Смена API-ключа
- Выход из аккаунта: удаляет с устройства все чаты, модели и API-ключ

#### Авторизация

Точка входа при первом запуске. Два способа авторизации:

- **OAuth 2.0 с PKCE:** вы авторизуетесь в браузере, копировать ничего не нужно.
- **API-ключ:** вставьте собственный ключ OpenRouter. Он сразу попадает в защищённое хранилище.

<details>
<summary><b>Как работает OAuth-поток (и почему это безопасно)</b></summary>

<br>

1. Приложение открывает в браузере страницу авторизации OpenRouter.
2. После вашего подтверждения OpenRouter перенаправляет на
   статическую [callback-страницу](https://nu11object.github.io/void-oauth/oauth-callback.html),
   размещённую на GitHub Pages. Редирект несёт одноразовый код авторизации `code`, а **не**
   API-ключ.
3. Эта страница сразу передаёт запрос в приложение через deep link (`voidapp://oauth/callback`).
4. Приложение обменивает `code` (вместе с PKCE-`code_verifier`, который никогда не покидает
   приложение) на API-ключ и сохраняет его в защищённое хранилище.

API-ключ не проходит через callback-страницу, а код, который она видит, бесполезен без verifier,
который хранится в приложении. Страница представляет собой один HTML-файл
с коротким скриптом, который лишь пересылает query-строку в deep link. У неё нет бэкенда, она
ничего не хранит и не делает сетевых запросов. Исходный код открыт:
[Nu11Object/void-oauth](https://github.com/Nu11Object/void-oauth), так что вы можете проверить его
самостоятельно.

Остались сомнения? Войдите по API-ключу. Этот путь не затрагивает callback-страницу.

</details>

В любом случае ключ не покидает устройство и хранится **в зашифрованном виде**:

| Платформа | Хранилище                        |
|-----------|----------------------------------|
| Android   | Android Keystore (через Tink)    |
| iOS       | Keychain                         |
| Desktop   | Системный keyring (Java Keyring) |

<br>

![Mobile Showcase Header](./assets/header_mobile_showcase.png)
![Mobile Screenshots](./assets/screenshots_mobile.png)

<br>

![Desktop Showcase Header](./assets/header_desktop_showcase.png)
![Desktop Screenshots](./assets/screenshots_desktop.png)

<br>

![Build & Run Header](./assets/header_build_run.png)

#### Скачать

Готовые пакеты прикреплены к каждому
[релизу на GitHub](https://github.com/Nu11Object/void-openrouter-client/releases/latest):

| Платформа | Файл           | Примечания                                                                                |
|-----------|----------------|-------------------------------------------------------------------------------------------|
| Android   | `.apk`         | Разрешите установку приложений из неизвестных источников                                  |
| Windows   | `.msi`         | Без подписи: SmartScreen покажет предупреждение (Подробнее → Выполнить в любом случае)    |
| macOS     | `.dmg`         | Только Apple Silicon. Без подписи: разрешите запуск в «Конфиденциальность и безопасность» |
| Linux     | `.deb`, `.rpm` | x64                                                                                       |
| iOS       | `.ipa`         | Без подписи: установите через sideload, например с помощью AltStore или Sideloadly        |

#### Сборка из исходников

Требования: JDK 21, Android Studio (или другая IDE с поддержкой Kotlin Multiplatform) и Xcode
для iOS-приложения.

```
git clone https://github.com/Nu11Object/void-openrouter-client.git
```

Откройте проект в IDE и выберите конфигурацию запуска для нужной платформы либо используйте Gradle:

| Цель    | Debug                                | Release                                                                           |
|---------|--------------------------------------|-----------------------------------------------------------------------------------|
| Android | `./gradlew :androidApp:installDebug` | `./gradlew :androidApp:assembleRelease`                                           |
| Desktop | `./gradlew :desktopApp:run`          | `./gradlew :desktopApp:packageMsi` (или `packageDmg`, `packageDeb`, `packageRpm`) |
| iOS     | Запустите схему `iosApp` в Xcode     | Выполните Archive для схемы `iosApp` в Xcode                                      |

Установщики для Desktop можно собрать только на той ОС, для которой они предназначены; результат
лежит в `desktopApp/build/compose/binaries`. `assembleRelease` создаёт неподписанный APK, если не
заданы переменные подписи, описанные в [RELEASING.md](RELEASING.md#android-signing).
Версионирование, CI и процесс релиза описаны в [RELEASING.md](RELEASING.md).

<details>
<summary><b>Build conventions</b></summary>

<br>

Общая конфигурация Gradle находится в `build-logic`.

| Плагин                        | Назначение                                                                                                     |
|-------------------------------|----------------------------------------------------------------------------------------------------------------|
| `voidapp.kmp.library`         | KMP-таргеты для Android, iOS и JVM; версии SDK                                                                 |
| `voidapp.kmp.compose`         | Compose Multiplatform и ресурсы                                                                                |
| `voidapp.kmp.serialization`   | Compiler-плагин kotlinx.serialization                                                                          |
| `voidapp.mvi`                 | Зависимости MVIKotlin                                                                                          |
| `voidapp.decompose`           | Зависимости Decompose                                                                                          |
| `voidapp.feature`             | Стек фичи: Compose, MVI, Decompose, Koin и общие core-модули                                                   |
| `voidapp.room`                | Room и KSP для каждого таргета                                                                                 |
| `voidapp.android.application` | Конфигурация Android-приложения, R8/сжатие ресурсов в релизе и опциональная подпись через переменные окружения |
| `voidapp.desktop.application` | Приложение Compose Desktop                                                                                     |
| `voidapp.ios.framework`       | Статический iOS-фреймворк                                                                                      |
| `voidapp.quality`             | Проверки ktlint для KMP-библиотек и приложений                                                                 |
| `voidapp.test.balloon`        | Плагин TestBalloon и зависимости TestBalloon + Kotest assertions для `commonTest`                              |

</details>
<br>

![Tech Stack Header](./assets/header_tech_stack.png)

Проект написан на **Kotlin Multiplatform**, для UI используется **Compose Multiplatform**.

| Область                | Технология                                                                                                                     |
|------------------------|--------------------------------------------------------------------------------------------------------------------------------|
| Язык                   | Kotlin 2.4, Coroutines                                                                                                         |
| UI                     | Compose Multiplatform, Material 3                                                                                              |
| Навигация              | [Decompose](https://github.com/arkivanov/Decompose)                                                                            |
| Управление состоянием  | [MVIKotlin](https://github.com/arkivanov/MVIKotlin)                                                                            |
| Внедрение зависимостей | [Koin](https://insert-koin.io)                                                                                                 |
| Сеть                   | [Ktor](https://ktor.io) + kotlinx.serialization                                                                                |
| Локальная база данных  | [Room](https://developer.android.com/kotlin/multiplatform/room) (KMP) со встроенным SQLite                                     |
| Настройки              | DataStore                                                                                                                      |
| Защищённое хранилище   | Tink (Android), Keychain (iOS), java-keyring (Desktop)                                                                         |
| Изображения            | [Coil 3](https://coil-kt.github.io/coil/)                                                                                      |
| Рендеринг Markdown     | [multiplatform-markdown-renderer](https://github.com/mikepenz/multiplatform-markdown-renderer)                                 |
| Выбор файлов           | [FileKit](https://github.com/vinceglb/FileKit)                                                                                 |
| SVG в ImageVector      | [Valkyrie](https://github.com/ComposeGears/Valkyrie)                                                                           |
| Тестирование           | [TestBalloon](https://github.com/infix-de/testBalloon), [Kotest assertions](https://kotest.io/docs/assertions/assertions.html) |

Версии указаны в [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

<br>

![Architecture Header](./assets/header_architecture.png)

Void - это многомодульный проект на Kotlin Multiplatform с разделением на `core` и
`feature`. Модули `core` предоставляют доменные модели, хранилище, сеть, дизайн-систему, API
репозиториев и use case'ов; модули `feature` строят экраны поверх них, а `shared` регистрирует
модули Koin и предоставляет `App()` для точек входа Android, Desktop и iOS. Decompose отвечает за
навигацию и жизненный цикл компонентов, MVIKotlin управляет состоянием экранов (State / Intent /
Label), а Koin связывает компоненты, сторы, репозитории и use case'ы. Платформенные реализации
(DataStore, билдер базы Room, защищённое хранилище, OAuth/PKCE) предоставляются через `expect`/
`actual`.

Ниже представлен граф зависимостей. Общие зависимости feature-модулей
от `core:utils` / `core:designsystem` и прямая зависимость `shared` от каждого модуля для
регистрации в Koin опущены для читаемости.

```mermaid
graph TD
    subgraph Apps
        androidApp[androidApp]
        desktopApp[desktopApp]
        iosApp[iosApp]
    end

    shared[shared]

    subgraph Features
        root[feature:root]
        auth[feature:auth]
        chat[feature:chat]
        catalog[feature:catalog]
        settings[feature:settings]
    end

    subgraph Data["Data layer"]
        dataSettings[core:data:settings]
        dataSession[core:data:session]
        dataCatalog[core:data:catalog]
        dataChat[core:data:chat]
        coreAuth[core:auth]
    end

    subgraph Platform
        network[core:network]
        database[core:database]
        security[core:security]
        datastore[core:datastore]
        desktop[core:desktop]
    end

    subgraph Foundation
        model[core:model]
        designsystem[core:designsystem]
        utils[core:utils]
    end

    androidApp --> shared
    desktopApp --> shared
    iosApp --> shared
    shared --> root
    shared --> auth
    shared --> chat
    shared --> catalog
    shared --> settings
    root --> auth
    root --> chat
    root --> catalog
    root --> settings
    root --> dataSettings
    root --> dataChat
    root --> security
    auth --> coreAuth
    auth --> security
    catalog --> dataCatalog
    chat --> dataChat
    chat --> dataCatalog
    chat --> dataSession
    chat --> model
    settings --> dataSettings
    settings --> dataSession
    settings --> dataCatalog
    settings --> dataChat
    settings --> coreAuth
    settings --> security
    dataChat --> database
    dataChat --> dataSession
    dataChat --> model
    dataCatalog --> network
    dataCatalog --> database
    dataCatalog --> dataSession
    dataCatalog --> model
    dataSession --> datastore
    dataSession --> model
    dataSettings --> datastore
    dataSettings --> designsystem
    coreAuth --> security
    network --> security
    database --> model
    database --> desktop
    datastore --> desktop
    security --> datastore
    designsystem --> utils
```

<details>
<summary><b>Подробнее о модулях</b></summary>

<br>

#### Feature-модули

| Модуль             | Описание                                                                                                                                            |
|--------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------|
| `feature:root`     | Оболочка приложения: владеет корнем Decompose, стеком навигации, темой и стартовой маршрутизацией между экранами.                                   |
| `feature:auth`     | Экран входа с OAuth 2.0 + PKCE через браузер и ручным вводом API-ключа, а также платформенные лаунчеры.                                             |
| `feature:chat`     | Экран диалога: потоковый чат, выбор модели, панель настройки параметров для каждой модели, переключатели thinking/веб-поиска и управление историей. |
| `feature:catalog`  | Каталог моделей с поиском, фильтрацией, обновлением, закреплением и выбором chat- или image-моделей.                                                |
| `feature:settings` | Экран настроек: тема, обновление API-ключа и выход из аккаунта с очисткой локальных данных.                                                         |

#### Core-модули

| Модуль               | Описание                                                                                                              |
|----------------------|-----------------------------------------------------------------------------------------------------------------------|
| `core:utils`         | Общие `UiText` и хелперы локализованных исключений, расширения для Compose/Decompose/MVIKotlin и общие ресурсы.       |
| `core:model`         | Доменные модели chat/image-моделей, диалогов, сообщений, цен и параметров настройки.                                  |
| `core:designsystem`  | Тема Material 3, цвета, типографика, иконки и переиспользуемые Compose-компоненты.                                    |
| `core:datastore`     | Фабрика DataStore и квалификаторы для настроек, сессии и API-ключа.                                                   |
| `core:desktop`       | JVM-утилиты только для Desktop; определяют канонические каталоги данных приложения для Room и DataStore.              |
| `core:security`      | Контракт хранилища API-ключа с платформенными реализациями на Tink, Keychain и Java Keyring.                          |
| `core:network`       | Общий Ktor `HttpClient` с JSON, SSE, тайм-аутами, подстановкой bearer-авторизации и логированием.                     |
| `core:database`      | База Room, DAO, сущности и мапперы для кэшированных моделей, диалогов и сообщений.                                    |
| `core:auth`          | Auth API и репозиторий для проверки API-ключа, обмена OAuth-кода и сохранения ключа в защищённом хранилище.           |
| `core:data:settings` | Репозиторий настроек на DataStore для выбранной темы приложения.                                                      |
| `core:data:session`  | Хранит активную модель, tune-параметры и флаги thinking/веб-поиска.                                                   |
| `core:data:catalog`  | Синхронизирует каталог OpenRouter в Room и предоставляет use case'ы для наблюдения, обновления и закрепления моделей. |
| `core:data:chat`     | Репозитории чатов и диалогов, потоковая генерация ответов, хранение вложений и кодирование изображений.               |

#### Модули для тестирования

| Модуль         | Описание                                                                                                                                                                   |
|----------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `core:testing` | Общие утилиты для тестов: билдеры моделей (`chatModel()`, `imageModel()`), `FakeApiKeyStorage` и хелперы виртуального времени / подмены Main-диспетчера для тестов сторов. |
| `core:fakes`   | In-memory фейки репозиториев для тестов фич.                                                                                                                               |

</details>

<br>

![Todo Header](./assets/header_todo.png)

- Тесты, начиная с unit-тестов
- Запуск ktlint в CI
