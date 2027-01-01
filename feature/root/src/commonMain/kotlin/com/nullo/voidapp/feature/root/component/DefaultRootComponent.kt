package com.nullo.voidapp.feature.root.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.pushNew
import com.arkivanov.decompose.router.stack.replaceAll
import com.arkivanov.decompose.router.stack.replaceCurrent
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.instancekeeper.InstanceKeeper
import com.arkivanov.essenty.instancekeeper.getOrCreate
import com.nullo.voidapp.core.data.chat.domain.ConversationRepository
import com.nullo.voidapp.core.data.settings.domain.SettingsRepository
import com.nullo.voidapp.core.designsystem.theme.AppTheme
import com.nullo.voidapp.core.security.ApiKeyStorage
import com.nullo.voidapp.core.utils.decompose.componentScope
import com.nullo.voidapp.feature.auth.presentation.component.AuthComponent
import com.nullo.voidapp.feature.catalog.presentation.component.CatalogComponent
import com.nullo.voidapp.feature.chat.presentation.component.ChatComponent
import com.nullo.voidapp.feature.settings.presentation.component.SettingsComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

internal class DefaultRootComponent(
    private val componentContext: ComponentContext,
    private val authComponentFactory: AuthComponent.Factory,
    private val settingsComponentFactory: SettingsComponent.Factory,
    private val catalogComponentFactory: CatalogComponent.Factory,
    private val chatComponentFactory: ChatComponent.Factory,
    private val settingsRepository: SettingsRepository,
    private val conversationRepository: ConversationRepository,
    private val apiKeyStorage: ApiKeyStorage,
) : RootComponent,
    ComponentContext by componentContext {

    private val scope = componentScope()

    override val appTheme: StateFlow<AppTheme?> = settingsRepository.appTheme
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    val navigation = StackNavigation<Config>()

    override val stack: Value<ChildStack<*, RootComponent.Child>> = childStack(
        source = navigation,
        serializer = Config.serializer(),
        initialConfiguration = Config.Initial,
        handleBackButton = true,
        childFactory = ::child
    )

    init {
        cleanUpAfterPreviousSession()
        navigateToStartDestination()
    }

    fun child(
        config: Config,
        componentContext: ComponentContext,
    ): RootComponent.Child = when (config) {
        Config.Auth -> {
            val component = authComponentFactory.create(
                onAuthFinished = { navigation.replaceCurrent(Config.Chat) },
                componentContext = componentContext
            )
            RootComponent.Child.Auth(component)
        }

        Config.Settings -> {
            val component = settingsComponentFactory.create(
                onNavigateBack = navigation::pop,
                onSignedOut = { navigation.replaceAll(Config.Auth) },
                componentContext = componentContext
            )
            RootComponent.Child.Settings(component)
        }

        Config.Catalog -> {
            val component = catalogComponentFactory.create(
                onNavigateBack = navigation::pop,
                componentContext = componentContext
            )
            RootComponent.Child.Catalog(component)
        }

        Config.Chat -> {
            val component = chatComponentFactory.create(
                onNavigateToModelCatalog = { navigation.pushNew(Config.Catalog) },
                onNavigateToAppSettings = { navigation.pushNew(Config.Settings) },
                componentContext = componentContext
            )
            RootComponent.Child.Chat(component)
        }

        Config.Initial -> RootComponent.Child.Initial
    }

    @Serializable
    sealed interface Config {

        @Serializable
        data object Initial : Config

        @Serializable
        data object Auth : Config

        @Serializable
        data object Settings : Config

        @Serializable
        data object Catalog : Config

        @Serializable
        data object Chat : Config
    }

    private fun cleanUpAfterPreviousSession() {
        instanceKeeper.getOrCreate {
            RetainedPreviousSessionCleanup(conversationRepository)
        }
    }

    private fun navigateToStartDestination() {
        if (stack.value.active.configuration == Config.Initial) {
            scope.launch {
                val hasKey = apiKeyStorage.hasApiKey().first()
                val target = if (hasKey) Config.Chat else Config.Auth
                navigation.replaceCurrent(target)
            }
        }
    }

    private class RetainedPreviousSessionCleanup(private val conversationRepository: ConversationRepository) :
        InstanceKeeper.Instance {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        init {
            scope.launch { conversationRepository.cleanUpAfterPreviousSession() }
        }

        override fun onDestroy() {
            scope.cancel()
        }
    }
}
