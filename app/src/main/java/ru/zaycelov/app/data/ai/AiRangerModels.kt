package ru.zaycelov.app.data.ai

import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.domain.model.LandCoverType

/**
 * Top-5 global AI model families updated for December 2026 (`12.2026`) + Russian & self-hosted servers.
 * Also supports live `GET /models` auto-discovery so model lists never go stale.
 */
enum class AiProviderFamily(
    val id: String,
    val displayNameRu: String,
    val displayNameEn: String,
    val defaultModel: String,
    val availableModels: List<String>,
    val webChatUrl: String,
    val oauthPortalUrl: String?,
    val apiBaseUrl: String,
    val supportsEmbeddedWebViewLogin: Boolean = false,
    val supportsDirectLoginPasswordJwt: Boolean = false,
) {
    GEMINI(
        id = "gemini",
        displayNameRu = "Google Gemini 4",
        displayNameEn = "Google Gemini 4",
        defaultModel = "gemini-4-hydrogen",
        availableModels = listOf(
            "gemini-4-hydrogen",
            "gemini-4-neon",
            "gemini-4-carbon",
            "gemini-4-argon",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
        ),
        webChatUrl = "https://gemini.google.com/app",
        oauthPortalUrl = "https://aistudio.google.com/apikey",
        apiBaseUrl = "https://generativelanguage.googleapis.com",
        supportsEmbeddedWebViewLogin = false, // Google OAuth requires Chrome Custom Tab, never embedded WebView
    ),
    CHATGPT(
        id = "chatgpt",
        displayNameRu = "OpenAI GPT-6",
        displayNameEn = "OpenAI GPT-6",
        defaultModel = "gpt-6.2-sol",
        availableModels = listOf(
            "gpt-6.2-sol",
            "gpt-6.2-astra",
            "gpt-6.1-terra",
            "gpt-6-luna",
            "gpt-5.6",
        ),
        webChatUrl = "https://chatgpt.com/",
        oauthPortalUrl = "https://platform.openai.com/api-keys",
        apiBaseUrl = "https://api.openai.com/v1",
        supportsEmbeddedWebViewLogin = false,
    ),
    CLAUDE(
        id = "claude",
        displayNameRu = "Anthropic Claude 5.5",
        displayNameEn = "Anthropic Claude 5.5",
        defaultModel = "claude-sonnet-5-5",
        availableModels = listOf(
            "claude-sonnet-5-5",
            "claude-opus-5-5",
            "claude-fable-5-2",
            "claude-haiku-5-5",
        ),
        webChatUrl = "https://claude.ai/new",
        oauthPortalUrl = "https://console.anthropic.com/settings/keys",
        apiBaseUrl = "https://api.anthropic.com/v1",
        supportsEmbeddedWebViewLogin = false,
    ),
    DEEPSEEK(
        id = "deepseek",
        displayNameRu = "DeepSeek V3.2",
        displayNameEn = "DeepSeek V3.2",
        defaultModel = "deepseek-chat",
        availableModels = listOf(
            "deepseek-chat",
            "deepseek-reasoner",
        ),
        webChatUrl = "https://chat.deepseek.com/",
        oauthPortalUrl = "https://platform.deepseek.com/api_keys",
        apiBaseUrl = "https://api.deepseek.com/v1",
        supportsEmbeddedWebViewLogin = true,
    ),
    QWEN_OPENROUTER(
        id = "qwen_openrouter",
        displayNameRu = "Все Топ-5 (OAuth Вход)",
        displayNameEn = "All Top-5 (OAuth Login)",
        defaultModel = "google/gemini-4-hydrogen",
        availableModels = listOf(
            "google/gemini-4-hydrogen",
            "google/gemini-4-neon",
            "google/gemini-4-carbon",
            "openai/gpt-6.2-sol",
            "anthropic/claude-sonnet-5-5",
            "deepseek/deepseek-v3.2",
            "qwen/qwen3.8-max",
        ),
        webChatUrl = "https://chat.qwen.ai/",
        oauthPortalUrl = "https://openrouter.ai/auth",
        apiBaseUrl = "https://openrouter.ai/api/v1",
        supportsEmbeddedWebViewLogin = true,
    ),
    GIGACHAT_YANDEX(
        id = "gigachat_yandex",
        displayNameRu = "GigaChat 2 / Yandex 5",
        displayNameEn = "GigaChat 2 / Yandex 5",
        defaultModel = "GigaChat-2-Max",
        availableModels = listOf("GigaChat-2-Max", "GigaChat-2-Pro", "yandexgpt-5-pro"),
        webChatUrl = "https://giga.chat/",
        oauthPortalUrl = "https://developers.sber.ru/studio",
        apiBaseUrl = "https://gigachat.devices.sberbank.ru/api/v1",
        supportsEmbeddedWebViewLogin = true,
    ),
    CUSTOM_LOGIN_SERVER(
        id = "custom_login_server",
        displayNameRu = "Свой сервер (Логин/Пароль)",
        displayNameEn = "Self-Hosted (Login/Pass)",
        defaultModel = "qwen3:32b",
        availableModels = listOf("qwen3:32b", "deepseek-v3.2", "llama4:scout", "gemini-4-neon"),
        webChatUrl = "https://docs.openwebui.com/",
        oauthPortalUrl = null,
        apiBaseUrl = "https://chat.example.com",
        supportsEmbeddedWebViewLogin = true,
        supportsDirectLoginPasswordJwt = true,
    );

    companion object {
        fun fromId(id: String): AiProviderFamily =
            entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

enum class AiAuthMode(
    val id: String,
    val titleRu: String,
    val titleEn: String,
) {
    WEB_SESSION_BRIDGE(
        id = "web_bridge",
        titleRu = "Вход в аккаунт",
        titleEn = "Account Sign-In",
    ),
    API_KEY(
        id = "api_key",
        titleRu = "API-ключ",
        titleEn = "API Key",
    ),
    LOGIN_PASSWORD(
        id = "login_password",
        titleRu = "Свой сервер (JWT)",
        titleEn = "Custom Server (JWT)",
    );

    companion object {
        fun fromId(id: String): AiAuthMode =
            entries.firstOrNull { it.id == id } ?: WEB_SESSION_BRIDGE
    }
}

enum class AiProxyType(val id: String, val label: String) {
    SOCKS5("socks5", "SOCKS5"),
    HTTP("http", "HTTP / HTTPS");

    companion object {
        fun fromId(id: String): AiProxyType = entries.firstOrNull { it.id == id } ?: SOCKS5
    }
}

data class AiProxyConfig(
    val enabled: Boolean = false,
    val type: AiProxyType = AiProxyType.SOCKS5,
    val host: String = "",
    val port: Int = 1080,
    val username: String = "",
    val password: String = "",
    val onlyForForeignAi: Boolean = true,
) {
    val isValidConfigured: Boolean
        get() = enabled && host.trim().isNotEmpty() && port in 1..65535
}

data class AiRangerConfig(
    val provider: AiProviderFamily = AiProviderFamily.GEMINI,
    val authMode: AiAuthMode = AiAuthMode.WEB_SESSION_BRIDGE,
    val modelName: String = AiProviderFamily.GEMINI.defaultModel,
    val apiKeyOrToken: String = "",
    val serverBaseUrl: String = "",
    val loginEmail: String = "",
    val isSignedIn: Boolean = false,
    val pkceVerifier: String = "",
    val proxy: AiProxyConfig = AiProxyConfig(),
) {
    val effectiveBaseUrl: String
        get() = serverBaseUrl.trim().trimEnd('/').ifBlank { provider.apiBaseUrl }

    val effectiveModel: String
        get() = modelName.trim().ifBlank { provider.defaultModel }
}

data class SuggestedPoiCandidate(
    val id: String,
    val type: FieldWaypointType,
    val title: String,
    val speciesId: String?,
    val fieldCropOverride: LandCoverType?,
    val notes: String,
    val addedToMap: Boolean = false,
)

enum class AiMessageRole {
    USER,
    ASSISTANT,
    SYSTEM,
}

data class AiChatMessage(
    val id: String,
    val role: AiMessageRole,
    val content: String,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val providerLabel: String = "",
    val suggestedPois: List<SuggestedPoiCandidate> = emptyList(),
)
