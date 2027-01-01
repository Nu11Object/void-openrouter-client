package com.nullo.voidapp.feature.root.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.nullo.voidapp.core.designsystem.theme.AppTheme
import com.nullo.voidapp.core.model.ActiveModelRef
import com.nullo.voidapp.core.model.ImageAttachment
import com.nullo.voidapp.core.model.ModelType
import com.nullo.voidapp.core.model.chatmodel.TuningParameter
import com.nullo.voidapp.core.model.imagemodel.ImageModel
import com.nullo.voidapp.core.model.imagemodel.ImageParameter
import com.nullo.voidapp.feature.auth.presentation.component.AuthComponent
import com.nullo.voidapp.feature.auth.presentation.store.AuthStore
import com.nullo.voidapp.feature.catalog.domain.ChatModelFilters
import com.nullo.voidapp.feature.catalog.domain.ImageModelFilters
import com.nullo.voidapp.feature.catalog.presentation.component.CatalogComponent
import com.nullo.voidapp.feature.catalog.presentation.store.CatalogStore
import com.nullo.voidapp.feature.chat.presentation.component.ChatComponent
import com.nullo.voidapp.feature.chat.presentation.store.ChatStore
import com.nullo.voidapp.feature.chat.presentation.store.ModelSelectorStore
import com.nullo.voidapp.feature.chat.presentation.store.SideMenuStore
import com.nullo.voidapp.feature.chat.presentation.store.TuneStore
import com.nullo.voidapp.feature.settings.presentation.component.SettingsComponent
import com.nullo.voidapp.feature.settings.presentation.store.SettingsStore
import io.github.vinceglb.filekit.PlatformFile

internal class FakeAuthComponentFactory : AuthComponent.Factory {
    override fun create(
        onAuthFinished: () -> Unit,
        componentContext: ComponentContext,
    ): AuthComponent = FakeAuthComponent(onAuthFinished = onAuthFinished)
}

internal class FakeSettingsComponentFactory : SettingsComponent.Factory {
    override fun create(
        onNavigateBack: () -> Unit,
        onSignedOut: () -> Unit,
        componentContext: ComponentContext,
    ): SettingsComponent = FakeSettingsComponent(
        onNavigateBack = onNavigateBack,
        onSignedOut = onSignedOut
    )
}

internal class FakeCatalogComponentFactory : CatalogComponent.Factory {
    override fun create(
        onNavigateBack: () -> Unit,
        componentContext: ComponentContext,
    ): CatalogComponent = FakeCatalogComponent(onNavigateBack = onNavigateBack)
}

internal class FakeChatComponentFactory : ChatComponent.Factory {
    override fun create(
        onNavigateToModelCatalog: () -> Unit,
        onNavigateToAppSettings: () -> Unit,
        componentContext: ComponentContext,
    ): ChatComponent = FakeChatComponent(
        onNavigateToModelCatalog = onNavigateToModelCatalog,
        onNavigateToAppSettings = onNavigateToAppSettings
    )
}

private class FakeAuthComponent(private val onAuthFinished: () -> Unit) : AuthComponent {
    override val model: Value<AuthStore.State> = MutableValue(AuthStore.State())

    override fun onOAuthClicked() = Unit

    override fun onCancelOAuthClicked() = Unit

    override fun onApiKeyInputChanged(apiKey: String) = Unit

    override fun onSubmitApiKeyClicked() = Unit

    override fun onDismissErrorClicked() = Unit

    override fun onAuthFinished() {
        onAuthFinished.invoke()
    }
}

private class FakeSettingsComponent(
    private val onNavigateBack: () -> Unit,
    private val onSignedOut: () -> Unit,
) : SettingsComponent {
    override val model: Value<SettingsStore.State> = MutableValue(SettingsStore.State())

    override fun onBackClicked() {
        onNavigateBack.invoke()
    }

    override fun onApiKeyChanged(input: String) = Unit

    override fun onSubmitApiKeyClicked() = Unit

    override fun onThemeClicked(theme: AppTheme) = Unit

    override fun onRequestSignOutClicked() = Unit

    override fun onConfirmSignOutClicked() {
        onSignedOut.invoke()
    }

    override fun onDialogDismissed() = Unit
}

private class FakeCatalogComponent(private val onNavigateBack: () -> Unit) : CatalogComponent {
    override val model: Value<CatalogStore.State> = MutableValue(CatalogStore.State())

    override fun onBackClicked() {
        onNavigateBack.invoke()
    }

    override fun onSearchQueryChanged(query: String) = Unit

    override fun onChatFiltersChanged(filters: ChatModelFilters) = Unit

    override fun onImageFiltersChanged(filters: ImageModelFilters) = Unit

    override fun onImagePriceRequested(model: ImageModel) = Unit

    override fun onFiltersReset() = Unit

    override fun onSearchQueryCleared() = Unit

    override fun onRefreshCatalogClicked() = Unit

    override fun onVerboseInfoToggled(enabled: Boolean) = Unit

    override fun onUseModelClicked(modelRef: ActiveModelRef) = Unit

    override fun onPinModelClicked(modelId: String, modelType: ModelType, pin: Boolean) = Unit

    override fun onTabSelected(tab: CatalogStore.State.CatalogTab) = Unit

    override fun onErrorDismissed() = Unit

    override fun onMessageDismissed() = Unit
}

private class FakeChatComponent(
    private val onNavigateToModelCatalog: () -> Unit,
    private val onNavigateToAppSettings: () -> Unit,
) : ChatComponent {
    override val model: Value<ChatStore.State> = MutableValue(ChatStore.State())
    override val sideMenuModel: Value<SideMenuStore.State> = MutableValue(SideMenuStore.State())
    override val modelSelectorModel: Value<ModelSelectorStore.State> = MutableValue(ModelSelectorStore.State())
    override val tuneModel: Value<TuneStore.State> = MutableValue(TuneStore.State())

    override fun onOpenModelSelectorClicked() = Unit

    override fun onCloseModelSelectorRequested() = Unit

    override fun onChangeModelSelectorTab(tab: ModelSelectorStore.State.SelectorTab) = Unit

    override fun onModelSearchQueryChanged(query: String) = Unit

    override fun onModelSelected(modelRef: ActiveModelRef) = Unit

    override fun onModelUnpinned(modelId: String, modelType: ModelType) = Unit

    override fun onTuningPanelOpened() = Unit

    override fun onTuningPanelClosed() = Unit

    override fun onTuningHintsVisibilityChanged(visible: Boolean) = Unit

    override fun onTuningResetClicked() = Unit

    override fun onChatTuningValueChanged(parameter: TuningParameter, raw: String) = Unit

    override fun onChatTuningSliderChanged(parameter: TuningParameter, value: Double) = Unit

    override fun onMaxTokensSetToLimit() = Unit

    override fun onChatSeedRandomized() = Unit

    override fun onImageOptionSelected(parameter: ImageParameter, option: String) = Unit

    override fun onImageValueChanged(parameter: ImageParameter, raw: String) = Unit

    override fun onImageSliderChanged(parameter: ImageParameter, value: Double) = Unit

    override fun onImageSeedRandomized() = Unit

    override fun onImagesAttached(files: List<PlatformFile>) = Unit

    override fun onImageAttachmentDeleted(image: ImageAttachment) = Unit

    override fun onImageSaved(image: ImageAttachment, destination: PlatformFile) = Unit

    override fun onThinkingToggled() = Unit

    override fun onWebSearchToggled() = Unit

    override fun onPromptChanged(prompt: String) = Unit

    override fun onPromptSent() = Unit

    override fun onLastResponseRegenerateRequested() = Unit

    override fun onGenerationStopped() = Unit

    override fun onChatErrorDismissed(messageId: Long) = Unit

    override fun onErrorDialogDismissed() = Unit

    override fun onNewConversationStarted() = Unit

    override fun onConversationOpened(conversationId: Long) = Unit

    override fun onSearchConversationQueryChanged(query: String) = Unit

    override fun onRenameConversationDialogOpened(conversationId: Long) = Unit

    override fun onRenameConversationDialogClosed() = Unit

    override fun onConversationNameInputChange(input: String) = Unit

    override fun onConversationRenameConfirmed() = Unit

    override fun onConversationDeleted(conversationId: Long) = Unit

    override fun onSideMenuErrorDialogDismissed() = Unit

    override fun onFullModelCatalogOpened() {
        onNavigateToModelCatalog.invoke()
    }

    override fun onAppSettingsOpened() {
        onNavigateToAppSettings.invoke()
    }
}
