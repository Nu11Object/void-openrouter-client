package com.nullo.voidapp.feature.root.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.instancekeeper.InstanceKeeperDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.create
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.statekeeper.SerializableContainer
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import com.nullo.voidapp.core.designsystem.theme.AppTheme
import com.nullo.voidapp.core.fakes.FakeConversationRepository
import com.nullo.voidapp.core.fakes.FakeSettingsRepository
import com.nullo.voidapp.core.testing.FakeApiKeyStorage
import com.nullo.voidapp.core.testing.StoreTestScope
import com.nullo.voidapp.core.testing.withStoreTestScope
import com.nullo.voidapp.feature.auth.presentation.component.AuthComponent
import com.nullo.voidapp.feature.catalog.presentation.component.CatalogComponent
import com.nullo.voidapp.feature.chat.presentation.component.ChatComponent
import com.nullo.voidapp.feature.settings.presentation.component.SettingsComponent
import de.infix.testBalloon.framework.core.Test
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.matchers.shouldBe

private suspend fun Test.ExecutionScope.withRootEnv(
    env: RootComponentEnv,
    block: suspend StoreTestScope.() -> Unit,
) {
    withStoreTestScope {
        try {
            block()
        } finally {
            env.close()
            idle()
        }
    }
}

private class RootComponentEnv {
    private val lifecycles = mutableListOf<LifecycleRegistry>()
    private val instanceKeepers = mutableListOf<InstanceKeeperDispatcher>()
    private val lifecycle = newLifecycle()
    private val stateKeeper = StateKeeperDispatcher()
    private val instanceKeeper = newInstanceKeeper()
    val backDispatcher = BackDispatcher()
    val conversationRepository = FakeConversationRepository()
    val settingsRepository = FakeSettingsRepository()
    private val componentContext = DefaultComponentContext(
        lifecycle = lifecycle,
        stateKeeper = stateKeeper,
        instanceKeeper = instanceKeeper,
        backHandler = backDispatcher
    )
    private val authComponentFactory = FakeAuthComponentFactory()
    private val settingsComponentFactory = FakeSettingsComponentFactory()
    private val catalogComponentFactory = FakeCatalogComponentFactory()
    private val chatComponentFactory = FakeChatComponentFactory()

    fun createRoot(apiKey: String? = null): DefaultRootComponent =
        createRoot(context = componentContext, apiKey = apiKey)

    fun restoreRoot(savedState: SerializableContainer): DefaultRootComponent {
        lifecycle.destroy()
        instanceKeeper.destroy()
        return createRoot(
            context = createRestoredContext(savedState, newInstanceKeeper()),
            apiKey = null
        )
    }

    fun recreateRoot(): DefaultRootComponent {
        val savedState = saveState()
        lifecycle.destroy()
        return createRoot(context = createRestoredContext(savedState, instanceKeeper), apiKey = null)
    }

    fun saveState(): SerializableContainer = stateKeeper.save()

    fun authComponent(root: DefaultRootComponent): AuthComponent =
        when (val child = root.stack.value.active.instance) {
            is RootComponent.Child.Auth -> child.component
            else -> error("Expected Auth child, but was $child")
        }

    fun settingsComponent(root: DefaultRootComponent): SettingsComponent =
        when (val child = root.stack.value.active.instance) {
            is RootComponent.Child.Settings -> child.component
            else -> error("Expected Settings child, but was $child")
        }

    fun catalogComponent(root: DefaultRootComponent): CatalogComponent =
        when (val child = root.stack.value.active.instance) {
            is RootComponent.Child.Catalog -> child.component
            else -> error("Expected Catalog child, but was $child")
        }

    fun chatComponent(root: DefaultRootComponent): ChatComponent =
        when (val child = root.stack.value.active.instance) {
            is RootComponent.Child.Chat -> child.component
            else -> error("Expected Chat child, but was $child")
        }

    fun close() {
        lifecycles.forEach { it.destroy() }
        instanceKeepers.forEach { it.destroy() }
    }

    private fun createRestoredContext(
        savedState: SerializableContainer,
        instanceKeeper: InstanceKeeperDispatcher,
    ): ComponentContext =
        DefaultComponentContext(
            lifecycle = newLifecycle(),
            stateKeeper = StateKeeperDispatcher(savedState),
            instanceKeeper = instanceKeeper,
            backHandler = BackDispatcher()
        )

    private fun createRoot(context: ComponentContext, apiKey: String?): DefaultRootComponent =
        DefaultRootComponent(
            componentContext = context,
            authComponentFactory = authComponentFactory,
            settingsComponentFactory = settingsComponentFactory,
            catalogComponentFactory = catalogComponentFactory,
            chatComponentFactory = chatComponentFactory,
            settingsRepository = settingsRepository,
            conversationRepository = conversationRepository,
            apiKeyStorage = FakeApiKeyStorage(apiKey)
        )

    private fun newLifecycle(): LifecycleRegistry =
        LifecycleRegistry().also { it.create() }.also { lifecycles += it }

    private fun newInstanceKeeper(): InstanceKeeperDispatcher =
        InstanceKeeperDispatcher().also { instanceKeepers += it }
}

private data class BackNavigationCase(
    val destinationName: String,
    val destination: DefaultRootComponent.Config,
    val open: (ChatComponent) -> Unit,
)

private val backNavigationCases = listOf(
    BackNavigationCase(
        destinationName = "Catalog",
        destination = DefaultRootComponent.Config.Catalog,
        open = ChatComponent::onFullModelCatalogOpened
    ),
    BackNavigationCase(
        destinationName = "Settings",
        destination = DefaultRootComponent.Config.Settings,
        open = ChatComponent::onAppSettingsOpened
    )
)

val DefaultRootComponentTest by testSuite {
    testFixture { RootComponentEnv() } asParameterForEach {
        test("stack starts with Initial before the scheduler runs") { env ->
            withRootEnv(env) {
                val root = env.createRoot()
                root.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Initial
                )
            }
        }

        test("no API key navigates to Auth after the scheduler runs") { env ->
            withRootEnv(env) {
                val root = env.createRoot()
                idle()
                root.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Auth
                )
            }
        }

        test("an API key navigates to Chat after the scheduler runs") { env ->
            withRootEnv(env) {
                val root = env.createRoot(apiKey = "test-api-key")
                idle()
                root.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Chat
                )
            }
        }

        test("auth finished replaces Auth with Chat") { env ->
            withRootEnv(env) {
                val root = env.createRoot()
                idle()
                env.authComponent(root).onAuthFinished()
                root.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Chat
                )
            }
        }

        test("Chat opens Catalog and Catalog navigates back to Chat") { env ->
            withRootEnv(env) {
                val root = env.createRoot(apiKey = "test-api-key")
                idle()
                env.chatComponent(root).onFullModelCatalogOpened()
                root.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Chat,
                    DefaultRootComponent.Config.Catalog
                )
                env.catalogComponent(root).onBackClicked()
                root.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Chat
                )
            }
        }

        test("Chat opens Settings and Settings navigates back to Chat") { env ->
            withRootEnv(env) {
                val root = env.createRoot(apiKey = "test-api-key")
                idle()
                env.chatComponent(root).onAppSettingsOpened()
                root.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Chat,
                    DefaultRootComponent.Config.Settings
                )
                env.settingsComponent(root).onBackClicked()
                root.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Chat
                )
            }
        }

        test("Settings signed out replaces the stack with Auth") { env ->
            withRootEnv(env) {
                val root = env.createRoot(apiKey = "test-api-key")
                idle()
                env.chatComponent(root).onAppSettingsOpened()
                env.settingsComponent(root).onConfirmSignOutClicked()
                root.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Auth
                )
            }
        }

        backNavigationCases.forEach { case ->
            test("system back pops ${case.destinationName}") { env ->
                withRootEnv(env) {
                    val root = env.createRoot(apiKey = "test-api-key")
                    idle()
                    case.open(env.chatComponent(root))
                    root.stack.value.items.map { it.configuration } shouldBe listOf(
                        DefaultRootComponent.Config.Chat,
                        case.destination
                    )
                    env.backDispatcher.back() shouldBe true
                    root.stack.value.items.map { it.configuration } shouldBe listOf(
                        DefaultRootComponent.Config.Chat
                    )
                }
            }
        }

        test("appTheme is null before the scheduler runs and follows repository updates") { env ->
            withRootEnv(env) {
                env.settingsRepository.changeThemeExternally(AppTheme.DARK)
                val root = env.createRoot()
                root.appTheme.value shouldBe null
                idle()
                root.appTheme.value shouldBe AppTheme.DARK
                env.settingsRepository.changeThemeExternally(AppTheme.LIGHT)
                idle()
                root.appTheme.value shouldBe AppTheme.LIGHT
            }
        }

        test("cleanup of the previous session is requested once on creation") { env ->
            withRootEnv(env) {
                env.createRoot()
                idle()
                env.conversationRepository.calls.count { it == "cleanUpAfterPreviousSession" } shouldBe 1
            }
        }

        test("recreation after the scheduler is idle requests cleanup once") { env ->
            withRootEnv(env) {
                env.createRoot()
                idle()
                env.recreateRoot()
                idle()
                env.conversationRepository.calls.count { it == "cleanUpAfterPreviousSession" } shouldBe 1
            }
        }

        test("recreation before the scheduler runs requests cleanup once") { env ->
            withRootEnv(env) {
                env.createRoot()
                env.recreateRoot()
                idle()
                env.conversationRepository.calls.count { it == "cleanUpAfterPreviousSession" } shouldBe 1
            }
        }

        test("after process death cleanup is requested again") { env ->
            withRootEnv(env) {
                env.createRoot()
                idle()
                val savedState = env.saveState()
                env.restoreRoot(savedState = savedState)
                idle()
                env.conversationRepository.calls.count { it == "cleanUpAfterPreviousSession" } shouldBe 2
            }
        }

        test("restored non-Initial stack is not redirected") { env ->
            withRootEnv(env) {
                val firstRoot = env.createRoot(apiKey = "test-api-key")
                idle()
                firstRoot.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Chat
                )
                val savedState = env.saveState()
                val restoredRoot = env.restoreRoot(savedState = savedState)
                idle()
                restoredRoot.stack.value.items.map { it.configuration } shouldBe listOf(
                    DefaultRootComponent.Config.Chat
                )
            }
        }
    }
}
