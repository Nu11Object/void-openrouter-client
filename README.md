**English** | [Русский](README.ru.md)

![Void banner logo](./assets/banner_logo.png)
![About Header](./assets/header_about.png)

Void is a chat client for the [OpenRouter](https://openrouter.ai) API: browse the full model
catalog, pin your favorites, and talk to any of them, all from a single app that runs on
**Android**, **iOS** and **Desktop** (Windows, macOS, Linux) from one shared codebase.

**[Download the latest release](https://github.com/Nu11Object/void-openrouter-client/releases/latest)** · [Build from source](#build-from-source)

<br>

![Important Header](./assets/header_important.png)
**This is a learning / portfolio project.** It is not an actively maintained product. You are very
welcome to **fork or clone** the repository and take it in your own direction.

<br>

![Features Header](./assets/header_features.png)

#### Chat

- Conversations and messages are stored locally
- Streaming responses
- Attach images to your prompts
- Thinking (reasoning) and web search support
- Tune panel: adjust generation parameters of the active model
- Regenerate the last response
- Graceful error handling: failed generations are kept in the conversation and can be retried
- Pin your favorite models and switch between them quickly

#### Model Catalog

- Loads all OpenRouter models: both **Chat** and **Image** models
- Search for a model, then use it right away or pin it for later
- Shows each model's name, context window and price per 1M tokens
- Filter models by price, context window, features and modalities

#### Settings

- Theme: **Light**, **Dark** or **System** (default)
- Change the API key
- Log out: wipes all chats, models and the API key from the device

#### Auth

The entry point on first launch. Two ways to sign in:

- **OAuth 2.0 with PKCE:** you authorize in the browser, no copy-pasting needed.
- **Manual API key:** paste your own key. It goes straight into secure storage and no third-party
  page is involved.

<details>
<summary><b>How the OAuth flow works (and why it's safe)</b></summary>

<br>

1. The app opens OpenRouter's authorization page in your browser.
2. After you approve, OpenRouter redirects to a tiny
   static [callback page](https://nu11object.github.io/void-oauth/oauth-callback.html) hosted on
   GitHub Pages. The redirect carries a one-time authorization `code`, **not** the API key.
3. That page immediately forwards the request to the app through a deep link
   (`voidapp://oauth/callback`).
4. The app exchanges the `code` (together with the PKCE `code_verifier`, which never leaves the app)
   for the API key and saves it to secure storage.

So the API key itself never passes through the callback page, and the code it does see is useless
without the verifier held by the app. The page is a single HTML file with a short script that only
forwards the query string to the deep link. It has no backend, stores nothing, and makes no network
requests. The source is public in [Nu11Object/void-oauth](https://github.com/Nu11Object/void-oauth),
so you can check it yourself.

Still not comfortable with it? Sign in with an API key instead. That path never touches the callback
page.

</details>

Either way, the key never leaves your device and is stored **encrypted** in the platform's secure
storage:

| Platform | Storage                       |
|----------|-------------------------------|
| Android  | Android Keystore (via Tink)   |
| iOS      | Keychain                      |
| Desktop  | System keyring (Java Keyring) |

<br>

![Mobile Showcase Header](./assets/header_mobile_showcase.png)
![Mobile Screenshots](./assets/screenshots_mobile.png)

<br>

![Desktop Showcase Header](./assets/header_desktop_showcase.png)
![Desktop Screenshots](./assets/screenshots_desktop.png)

<br>

![Build & Run Header](./assets/header_build_run.png)

#### Download

Prebuilt packages are attached to
every [GitHub release](https://github.com/Nu11Object/void-openrouter-client/releases/latest):

| Platform | File           | Notes                                                        |
|----------|----------------|--------------------------------------------------------------|
| Android  | `.apk`         | Allow installing apps from unknown sources                   |
| Windows  | `.msi`         | Unsigned: SmartScreen warns (More info → Run anyway)         |
| macOS    | `.dmg`         | Apple Silicon only. Unsigned: allow it in Privacy & Security |
| Linux    | `.deb`, `.rpm` | x64                                                          |
| iOS      | `.ipa`         | Unsigned: sideload with a tool like AltStore or Sideloadly   |

#### Build from source

Requirements: JDK 21, Android Studio (or another IDE with Kotlin Multiplatform support), and Xcode
for the iOS app (macOS only).

```
git clone https://github.com/Nu11Object/void-openrouter-client.git
```

Open the project in the IDE and pick the run configuration for the platform you want, or use Gradle:

| Target  | Debug                                | Release                                                                          |
|---------|--------------------------------------|----------------------------------------------------------------------------------|
| Android | `./gradlew :androidApp:installDebug` | `./gradlew :androidApp:assembleRelease`                                          |
| Desktop | `./gradlew :desktopApp:run`          | `./gradlew :desktopApp:packageMsi` (or `packageDmg`, `packageDeb`, `packageRpm`) |
| iOS     | Run the `iosApp` scheme in Xcode     | Archive the `iosApp` scheme in Xcode                                             |

Desktop installers can only be built on the OS they target; they end up in
`desktopApp/build/compose/binaries`. `assembleRelease` produces an unsigned APK unless the signing
variables described in [RELEASING.md](RELEASING.md#android-signing) are set. Versioning, CI and the
release process are covered in [RELEASING.md](RELEASING.md).

<details>
<summary><b>Build conventions</b></summary>

<br>

Shared Gradle configuration lives in `build-logic`.

| Plugin                        | Purpose                                                                                                  |
|-------------------------------|----------------------------------------------------------------------------------------------------------|
| `voidapp.kmp.library`         | KMP targets for Android, iOS and JVM; SDK versions                                                       |
| `voidapp.kmp.compose`         | Compose Multiplatform and resources                                                                      |
| `voidapp.kmp.serialization`   | kotlinx.serialization compiler plugin                                                                    |
| `voidapp.mvi`                 | MVIKotlin dependencies                                                                                   |
| `voidapp.decompose`           | Decompose dependencies                                                                                   |
| `voidapp.feature`             | Feature stack: Compose, MVI, Decompose, Koin and shared core modules                                     |
| `voidapp.room`                | Room and KSP for every target                                                                            |
| `voidapp.android.application` | Android app configuration, release R8/resource shrinking and optional signing from environment variables |
| `voidapp.desktop.application` | Compose Desktop application                                                                              |
| `voidapp.ios.framework`       | Static iOS framework                                                                                     |
| `voidapp.quality`             | ktlint checks for KMP libraries and applications                                                         |
| `voidapp.test.balloon`        | TestBalloon plugin and TestBalloon + Kotest assertions dependencies for `commonTest`                     |

</details>
<br>

![Tech Stack Header](./assets/header_tech_stack.png)

The project is written in **Kotlin Multiplatform** with **Compose Multiplatform** for the UI.

| Area                 | Technology                                                                                                                     |
|----------------------|--------------------------------------------------------------------------------------------------------------------------------|
| Language             | Kotlin 2.4, Coroutines                                                                                                         |
| UI                   | Compose Multiplatform, Material 3                                                                                              |
| Navigation           | [Decompose](https://github.com/arkivanov/Decompose)                                                                            |
| State management     | [MVIKotlin](https://github.com/arkivanov/MVIKotlin)                                                                            |
| Dependency injection | [Koin](https://insert-koin.io)                                                                                                 |
| Networking           | [Ktor](https://ktor.io) + kotlinx.serialization                                                                                |
| Local database       | [Room](https://developer.android.com/kotlin/multiplatform/room) (KMP) with bundled SQLite                                      |
| Preferences          | DataStore                                                                                                                      |
| Secure storage       | Tink (Android), Keychain (iOS), java-keyring (Desktop)                                                                         |
| Images               | [Coil 3](https://coil-kt.github.io/coil/)                                                                                      |
| Markdown rendering   | [multiplatform-markdown-renderer](https://github.com/mikepenz/multiplatform-markdown-renderer)                                 |
| File picking         | [FileKit](https://github.com/vinceglb/FileKit)                                                                                 |
| SVG to ImageVector   | [Valkyrie](https://github.com/ComposeGears/Valkyrie)                                                                           |
| Testing              | [TestBalloon](https://github.com/infix-de/testBalloon), [Kotest assertions](https://kotest.io/docs/assertions/assertions.html) |

Exact versions live in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

<br>

![Architecture Header](./assets/header_architecture.png)

Void is a Kotlin Multiplatform multi-module project with a strict `core` / `feature` split. `core`
modules provide domain models, storage, networking, the design system and repository/use-case APIs;
`feature` modules build screens on top of them, while `shared` registers every Koin module and
exposes `App()` to the Android, Desktop and iOS entry points. Decompose owns navigation and
component lifecycles, MVIKotlin owns screen state (State / Intent / Label), and Koin wires
components, stores, repositories and use cases together. Platform-specific implementations
(DataStore, Room database builder, secure storage, OAuth/PKCE) are provided through
`expect`/`actual` declarations.

Arrows point from a module to the modules it depends on. Common `core:utils` / `core:designsystem`
dependencies of feature modules, and `shared`'s direct dependency on every module for Koin
registration, are omitted for readability.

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
<summary><b>Module reference</b></summary>

<br>

#### Feature modules

| Module             | Description                                                                                                                           |
|--------------------|---------------------------------------------------------------------------------------------------------------------------------------|
| `feature:root`     | Application shell that owns the Decompose root, navigation stack, theme and startup routing between screens.                          |
| `feature:auth`     | Sign-in screen with browser-based OAuth 2.0 + PKCE and manual API key entry, plus platform-specific launchers.                        |
| `feature:chat`     | Conversation screen with streaming chat, model selection, per-model tuning panel, thinking/web search toggles and history management. |
| `feature:catalog`  | Model catalog with search, filtering, refresh, pinning and selection of chat or image models.                                         |
| `feature:settings` | Settings screen for theme, API key updates and sign-out with local data cleanup.                                                      |

#### Core modules

| Module               | Description                                                                                                   |
|----------------------|---------------------------------------------------------------------------------------------------------------|
| `core:utils`         | Shared `UiText` and localized-exception helpers, Compose/Decompose/MVIKotlin extensions and common resources. |
| `core:model`         | Immutable domain models for chat/image models, conversations, messages, pricing and tuning parameters.        |
| `core:designsystem`  | Material 3 theme, colors, typography, icons and reusable Compose components.                                  |
| `core:datastore`     | DataStore factory and qualifiers for settings, session and API key preferences.                               |
| `core:desktop`       | Desktop-only JVM utilities; resolves canonical app-data directories for Room and DataStore.                   |
| `core:security`      | API key storage contract with Tink, Keychain and Java Keyring platform implementations.                       |
| `core:network`       | Shared Ktor `HttpClient` with JSON, SSE, timeouts, bearer auth injection and logging.                         |
| `core:database`      | Room database, DAOs, entities and mappers for cached models, conversations and messages.                      |
| `core:auth`          | Auth API and repository for API key validation, OAuth code exchange and secure key persistence.               |
| `core:data:settings` | DataStore-backed settings repository for the selected app theme.                                              |
| `core:data:session`  | Persists the active model, tuning/image parameters and thinking/web search flags.                             |
| `core:data:catalog`  | Syncs the OpenRouter catalog into Room and exposes use cases to observe, refresh and pin models.              |
| `core:data:chat`     | Chat and conversation repositories, streaming response generation, attachment storage and image encoding.     |

#### Testing modules

| Module         | Description                                                                                                                                            |
|----------------|--------------------------------------------------------------------------------------------------------------------------------------------------------|
| `core:testing` | Shared test utilities: model builders (`chatModel()`, `imageModel()`), `FakeApiKeyStorage` and virtual-time / Main dispatcher helpers for store tests. |
| `core:fakes`   | In-memory fake repositories used by feature tests.                                                                                                     |

</details>

<br>

![Todo Header](./assets/header_todo.png)

- Tests, starting with unit tests
- ktlint check in CI
