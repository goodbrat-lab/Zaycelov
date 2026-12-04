package ru.zaycelov.app.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.zaycelov.app.AppContainer
import ru.zaycelov.app.data.ai.AiAuthMode
import ru.zaycelov.app.data.ai.AiChatMessage
import ru.zaycelov.app.data.ai.AiCredentialsStore
import ru.zaycelov.app.data.ai.AiHuntContextBuilder
import ru.zaycelov.app.data.ai.AiMessageRole
import ru.zaycelov.app.data.ai.AiProviderFamily
import ru.zaycelov.app.data.ai.AiProxyConfig
import ru.zaycelov.app.data.ai.AiRangerClient
import ru.zaycelov.app.data.ai.AiRangerConfig
import ru.zaycelov.app.data.ai.FieldNotePoiParser
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.ui.map.MapUiState
import java.util.UUID

data class AiRangerUiState(
    val config: AiRangerConfig = AiRangerConfig(),
    val liveServerModels: List<String> = emptyList(),
    val isFetchingModels: Boolean = false,
    val showEmbeddedWebView: Boolean = false,
    val messages: List<AiChatMessage> = emptyList(),
    val isSending: Boolean = false,
    val isSigningIn: Boolean = false,
    val isTestingProxy: Boolean = false,
    val proxyStatusMessage: String? = null,
    val authFeedbackMessage: String? = null,
    val showAdvancedConfig: Boolean = false,
    val webSearchEnabled: Boolean = true,
)

class AiRangerViewModel(
    private val credentialsStore: AiCredentialsStore,
    private val aiClient: AiRangerClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiRangerUiState())
    val uiState: StateFlow<AiRangerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            credentialsStore.configFlow.collectLatest { cfg ->
                _uiState.update {
                    it.copy(
                        config = cfg,
                        liveServerModels = emptyList(),
                    )
                }
            }
        }
    }

    fun toggleAdvancedConfig() {
        _uiState.update { it.copy(showAdvancedConfig = !it.showAdvancedConfig, authFeedbackMessage = null) }
    }

    fun toggleWebSearch() {
        _uiState.update { it.copy(webSearchEnabled = !it.webSearchEnabled) }
    }

    fun setShowEmbeddedWebView(visible: Boolean) {
        _uiState.update { it.copy(showEmbeddedWebView = visible) }
    }

    fun selectProvider(provider: AiProviderFamily) {
        viewModelScope.launch {
            credentialsStore.setProvider(provider)
            _uiState.update { it.copy(authFeedbackMessage = null, showEmbeddedWebView = false) }
        }
    }

    fun selectAuthMode(mode: AiAuthMode) {
        viewModelScope.launch {
            credentialsStore.setAuthMode(mode)
            _uiState.update { it.copy(authFeedbackMessage = null) }
        }
    }

    fun selectModel(model: String) {
        viewModelScope.launch {
            credentialsStore.setModelName(model)
        }
    }

    fun refreshModelsFromServer() {
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingModels = true, authFeedbackMessage = null) }
            val result = aiClient.fetchLiveModels(_uiState.value.config)
            result.fold(
                onSuccess = { models ->
                    _uiState.update {
                        it.copy(
                            isFetchingModels = false,
                            liveServerModels = models,
                            authFeedbackMessage = "Загружено актуальных моделей с сервера: ${models.size}",
                        )
                    }
                    models.firstOrNull()?.let { firstModel ->
                        credentialsStore.setModelName(firstModel)
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isFetchingModels = false,
                            authFeedbackMessage = err.message ?: "Не удалось загрузить список моделей",
                        )
                    }
                },
            )
        }
    }

    fun startUnifiedOAuthSignIn(onLaunchUrl: (String) -> Unit) {
        viewModelScope.launch {
            val url = aiClient.prepareOpenRouterOAuthUrl(credentialsStore)
            onLaunchUrl(url)
        }
    }

    fun saveApiKey(token: String, customBaseUrl: String?) {
        viewModelScope.launch {
            credentialsStore.saveApiKeyOrToken(token, customBaseUrl)
            _uiState.update {
                it.copy(
                    authFeedbackMessage = if (token.isNotBlank()) "Ключ сохранён на устройстве." else "Ключ удалён.",
                    showAdvancedConfig = token.isBlank(),
                )
            }
        }
    }

    fun signInWithLoginPassword(serverUrl: String, loginEmail: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSigningIn = true, authFeedbackMessage = null) }
            val result = aiClient.signInWithLoginPassword(serverUrl, loginEmail, password)
            result.fold(
                onSuccess = { jwt ->
                    credentialsStore.saveLoginSession(serverUrl, loginEmail, jwt)
                    _uiState.update {
                        it.copy(
                            isSigningIn = false,
                            showAdvancedConfig = false,
                            authFeedbackMessage = "Вход выполнен ($loginEmail).",
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSigningIn = false,
                            authFeedbackMessage = err.message ?: "Ошибка входа",
                        )
                    }
                },
            )
        }
    }

    fun saveProxyConfig(proxy: AiProxyConfig) {
        viewModelScope.launch {
            credentialsStore.saveProxyConfig(proxy)
            _uiState.update {
                it.copy(
                    proxyStatusMessage = if (proxy.enabled) {
                        "Прокси ${proxy.type.label} (${proxy.host}:${proxy.port}) сохранён."
                    } else {
                        "Прокси отключён (прямое соединение)."
                    },
                )
            }
        }
    }

    fun testProxyConnection(proxy: AiProxyConfig) {
        viewModelScope.launch {
            credentialsStore.saveProxyConfig(proxy)
            _uiState.update { it.copy(isTestingProxy = true, proxyStatusMessage = "Проверка связи через прокси...") }
            val res = aiClient.testProxyConnection(proxy)
            _uiState.update {
                it.copy(
                    isTestingProxy = false,
                    proxyStatusMessage = res.messageRu,
                )
            }
        }
    }

    fun signOutAndClear() {
        viewModelScope.launch {
            credentialsStore.clearCredentials()
            _uiState.update {
                it.copy(authFeedbackMessage = "Сессия очищена.")
            }
        }
    }

    fun clearChat() {
        _uiState.update { it.copy(messages = emptyList()) }
    }

    fun parseFieldNoteToPois(noteText: String, mapUiState: MapUiState, language: AppLanguage) {
        val clean = noteText.trim()
        if (clean.isBlank()) return
        val candidates = FieldNotePoiParser.parseNoteToCandidates(
            rawText = clean,
            defaultSpeciesId = mapUiState.userSettings.targetSpeciesId,
        )
        val userMsg = AiChatMessage(
            id = "u_${UUID.randomUUID().toString().take(8)}",
            role = AiMessageRole.USER,
            content = clean,
        )
        val isEn = language == AppLanguage.EN
        val replyText = if (candidates.isEmpty()) {
            if (isEn) "Could not extract map points from this note." else "Не удалось выделить точки интереса из заметки."
        } else {
            if (isEn) {
                "Extracted ${candidates.size} field point(s) offline. Tap '+ To Map' to place pin at map crosshair:"
            } else {
                "Распознано точек интереса: ${candidates.size}. Нажмите «+ На карту», чтобы поставить значок в перекрестие карты:"
            }
        }
        val assistantMsg = AiChatMessage(
            id = "a_${UUID.randomUUID().toString().take(8)}",
            role = AiMessageRole.ASSISTANT,
            content = replyText,
            providerLabel = if (isEn) "Offline Field Parser" else "Офлайн-разбор заметок",
            suggestedPois = candidates,
        )
        _uiState.update { it.copy(messages = it.messages + userMsg + assistantMsg) }
    }

    fun markPoiAdded(messageId: String, candidateId: String) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.id != messageId) {
                        msg
                    } else {
                        msg.copy(
                            suggestedPois = msg.suggestedPois.map { c ->
                                if (c.id == candidateId) c.copy(addedToMap = true) else c
                            },
                        )
                    }
                },
            )
        }
    }

    fun generateOfflineTacticalBriefing(mapUiState: MapUiState, language: AppLanguage) {
        val briefing = AiHuntContextBuilder.buildOfflineTacticalBriefing(mapUiState, language)
        val msg = AiChatMessage(
            id = "off_${UUID.randomUUID().toString().take(8)}",
            role = AiMessageRole.ASSISTANT,
            content = briefing,
            providerLabel = if (language == AppLanguage.EN) "Offline Tactical Engine" else "Офлайн-егерь (расчёт без сети)",
        )
        _uiState.update { it.copy(messages = it.messages + msg) }
    }

    fun sendUserQuestion(
        question: String,
        mapUiState: MapUiState,
        language: AppLanguage,
    ) {
        val clean = question.trim()
        if (clean.isBlank()) return
        val currentState = _uiState.value
        val config = currentState.config

        val autoPois = if (looksLikeFieldObservation(clean)) {
            FieldNotePoiParser.parseNoteToCandidates(clean, mapUiState.userSettings.targetSpeciesId)
        } else {
            emptyList()
        }

        val userMsg = AiChatMessage(
            id = "u_${UUID.randomUUID().toString().take(8)}",
            role = AiMessageRole.USER,
            content = clean,
        )

        if (config.apiKeyOrToken.isBlank()) {
            val offlineBrief = AiHuntContextBuilder.buildOfflineTacticalBriefing(mapUiState, language)
            val webHint = if (language == AppLanguage.EN) {
                "Connect ${config.provider.displayNameEn} (API Key / OAuth) & Proxy in the «Settings» tab to chat with AI directly inside the app.\n\nInstant local briefing:\n$offlineBrief"
            } else {
                "Подключите ${config.provider.displayNameRu} (API-ключ или OAuth) и при необходимости прокси во вкладке «Настройки», чтобы общаться с ИИ прямо в этом окне.\n\nМгновенный локальный расчёт по вашему участку:\n$offlineBrief"
            }
            val reply = AiChatMessage(
                id = "a_${UUID.randomUUID().toString().take(8)}",
                role = AiMessageRole.ASSISTANT,
                content = webHint,
                providerLabel = if (language == AppLanguage.EN) "Local Tactical Engine" else "Локальный расчёт",
                suggestedPois = autoPois,
            )
            _uiState.update { it.copy(messages = it.messages + userMsg + reply) }
            return
        }

        val historyBefore = currentState.messages
        _uiState.update { it.copy(messages = it.messages + userMsg, isSending = true) }

        viewModelScope.launch {
            val systemPrompt = AiHuntContextBuilder.buildSystemPrompt(mapUiState, language)
            val result = aiClient.sendChatCompletion(
                config = config,
                systemPrompt = systemPrompt,
                history = historyBefore,
                userMessage = clean,
                enableWebSearch = currentState.webSearchEnabled,
            )
            result.fold(
                onSuccess = { reply ->
                    val assistantMsg = AiChatMessage(
                        id = "a_${UUID.randomUUID().toString().take(8)}",
                        role = AiMessageRole.ASSISTANT,
                        content = reply.replyText,
                        providerLabel = reply.providerLabel,
                        suggestedPois = autoPois,
                    )
                    _uiState.update { it.copy(messages = it.messages + assistantMsg, isSending = false) }
                },
                onFailure = { err ->
                    val offlineFallback = AiHuntContextBuilder.buildOfflineTacticalBriefing(mapUiState, language)
                    val errText = "Ошибка ответа ${config.provider.displayNameRu} (${config.effectiveModel}): ${err.message}\n\nРезервный офлайн-расчёт:\n$offlineFallback"
                    val assistantMsg = AiChatMessage(
                        id = "e_${UUID.randomUUID().toString().take(8)}",
                        role = AiMessageRole.ASSISTANT,
                        content = errText,
                        providerLabel = "Резерв (Офлайн)",
                        suggestedPois = autoPois,
                    )
                    _uiState.update { it.copy(messages = it.messages + assistantMsg, isSending = false) }
                },
            )
        }
    }

    private fun looksLikeFieldObservation(text: String): Boolean {
        val l = text.lowercase()
        return listOf("видел", "добыл", "поднял", "след", "малик", "нора", "машин", "стоянк", "озим", "пашн", "стерн")
            .any { l.contains(it) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AiRangerViewModel(
                        credentialsStore = container.aiCredentialsStore,
                        aiClient = container.aiRangerClient,
                    ) as T
                }
            }
    }
}
