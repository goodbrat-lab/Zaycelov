package ru.zaycelov.app.data.ai

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.aiRangerDataStore: DataStore<Preferences> by preferencesDataStore(name = "zaycelov_ai_ranger_prefs")

class AiCredentialsStore(
    private val context: Context,
) {
    private object Keys {
        val PROVIDER_ID = stringPreferencesKey("ai_provider_id")
        val AUTH_MODE = stringPreferencesKey("ai_auth_mode")
        val MODEL_NAME = stringPreferencesKey("ai_model_name")
        val API_KEY_OR_TOKEN = stringPreferencesKey("ai_api_key_or_token")
        val SERVER_BASE_URL = stringPreferencesKey("ai_server_base_url")
        val LOGIN_EMAIL = stringPreferencesKey("ai_login_email")
        val IS_SIGNED_IN = booleanPreferencesKey("ai_is_signed_in")
        val PKCE_VERIFIER = stringPreferencesKey("ai_pkce_verifier")
        val PROXY_ENABLED = booleanPreferencesKey("ai_proxy_enabled")
        val PROXY_TYPE = stringPreferencesKey("ai_proxy_type")
        val PROXY_HOST = stringPreferencesKey("ai_proxy_host")
        val PROXY_PORT = intPreferencesKey("ai_proxy_port")
        val PROXY_USER = stringPreferencesKey("ai_proxy_user")
        val PROXY_PASS = stringPreferencesKey("ai_proxy_pass")
        val PROXY_FOREIGN_ONLY = booleanPreferencesKey("ai_proxy_foreign_only")
    }

    val configFlow: Flow<AiRangerConfig> = context.aiRangerDataStore.data.map { prefs ->
        val provider = AiProviderFamily.fromId(prefs[Keys.PROVIDER_ID] ?: AiProviderFamily.GEMINI.id)
        val authMode = AiAuthMode.fromId(prefs[Keys.AUTH_MODE] ?: AiAuthMode.WEB_SESSION_BRIDGE.id)
        val token = prefs[Keys.API_KEY_OR_TOKEN].orEmpty()
        val savedModel = prefs[Keys.MODEL_NAME]?.takeIf { it.isNotBlank() }
        // Migrate legacy pre-12.2026 default model IDs automatically if still set to old 2.5/4o defaults
        val resolvedModel = if (savedModel == null || savedModel in LEGACY_MODEL_IDS) {
            provider.defaultModel
        } else {
            savedModel
        }
        AiRangerConfig(
            provider = provider,
            authMode = authMode,
            modelName = resolvedModel,
            apiKeyOrToken = token,
            serverBaseUrl = prefs[Keys.SERVER_BASE_URL].orEmpty(),
            loginEmail = prefs[Keys.LOGIN_EMAIL].orEmpty(),
            isSignedIn = prefs[Keys.IS_SIGNED_IN] ?: token.isNotBlank(),
            pkceVerifier = prefs[Keys.PKCE_VERIFIER].orEmpty(),
            proxy = AiProxyConfig(
                enabled = prefs[Keys.PROXY_ENABLED] ?: false,
                type = AiProxyType.fromId(prefs[Keys.PROXY_TYPE] ?: AiProxyType.SOCKS5.id),
                host = prefs[Keys.PROXY_HOST].orEmpty(),
                port = prefs[Keys.PROXY_PORT] ?: 1080,
                username = prefs[Keys.PROXY_USER].orEmpty(),
                password = prefs[Keys.PROXY_PASS].orEmpty(),
                onlyForForeignAi = prefs[Keys.PROXY_FOREIGN_ONLY] ?: true,
            ),
        )
    }

    suspend fun currentConfig(): AiRangerConfig = configFlow.first()

    suspend fun setProvider(provider: AiProviderFamily) {
        context.aiRangerDataStore.edit { prefs ->
            prefs[Keys.PROVIDER_ID] = provider.id
            prefs[Keys.MODEL_NAME] = provider.defaultModel
            if (provider.supportsDirectLoginPasswordJwt) {
                prefs[Keys.AUTH_MODE] = AiAuthMode.LOGIN_PASSWORD.id
            } else if (prefs[Keys.AUTH_MODE] == AiAuthMode.LOGIN_PASSWORD.id) {
                prefs[Keys.AUTH_MODE] = AiAuthMode.WEB_SESSION_BRIDGE.id
            }
        }
    }

    suspend fun setAuthMode(mode: AiAuthMode) {
        context.aiRangerDataStore.edit { prefs ->
            prefs[Keys.AUTH_MODE] = mode.id
        }
    }

    suspend fun setModelName(model: String) {
        context.aiRangerDataStore.edit { prefs ->
            prefs[Keys.MODEL_NAME] = model.trim()
        }
    }

    suspend fun savePkceVerifier(verifier: String) {
        context.aiRangerDataStore.edit { prefs ->
            prefs[Keys.PKCE_VERIFIER] = verifier
        }
    }

    suspend fun saveOAuthOpenRouterToken(token: String) {
        val clean = token.trim()
        context.aiRangerDataStore.edit { prefs ->
            prefs[Keys.PROVIDER_ID] = AiProviderFamily.QWEN_OPENROUTER.id
            prefs[Keys.MODEL_NAME] = AiProviderFamily.QWEN_OPENROUTER.defaultModel
            prefs[Keys.AUTH_MODE] = AiAuthMode.API_KEY.id
            prefs[Keys.API_KEY_OR_TOKEN] = clean
            prefs[Keys.IS_SIGNED_IN] = clean.isNotBlank()
            prefs.remove(Keys.PKCE_VERIFIER)
        }
    }

    suspend fun saveApiKeyOrToken(token: String, serverBaseUrl: String? = null) {
        val clean = token.trim()
        context.aiRangerDataStore.edit { prefs ->
            prefs[Keys.API_KEY_OR_TOKEN] = clean
            if (serverBaseUrl != null) {
                prefs[Keys.SERVER_BASE_URL] = serverBaseUrl.trim()
            }
            prefs[Keys.IS_SIGNED_IN] = clean.isNotBlank()
            if (clean.isNotBlank()) {
                prefs[Keys.AUTH_MODE] = AiAuthMode.API_KEY.id
            }
        }
    }

    suspend fun saveLoginSession(serverBaseUrl: String, loginEmail: String, jwtToken: String) {
        context.aiRangerDataStore.edit { prefs ->
            prefs[Keys.SERVER_BASE_URL] = serverBaseUrl.trim()
            prefs[Keys.LOGIN_EMAIL] = loginEmail.trim()
            prefs[Keys.API_KEY_OR_TOKEN] = jwtToken.trim()
            prefs[Keys.IS_SIGNED_IN] = jwtToken.isNotBlank()
            prefs[Keys.AUTH_MODE] = AiAuthMode.LOGIN_PASSWORD.id
        }
    }

    suspend fun saveProxyConfig(proxy: AiProxyConfig) {
        context.aiRangerDataStore.edit { prefs ->
            prefs[Keys.PROXY_ENABLED] = proxy.enabled
            prefs[Keys.PROXY_TYPE] = proxy.type.id
            prefs[Keys.PROXY_HOST] = proxy.host.trim()
            prefs[Keys.PROXY_PORT] = proxy.port.coerceIn(1, 65535)
            prefs[Keys.PROXY_USER] = proxy.username.trim()
            prefs[Keys.PROXY_PASS] = proxy.password
            prefs[Keys.PROXY_FOREIGN_ONLY] = proxy.onlyForForeignAi
        }
    }

    suspend fun clearCredentials() {
        context.aiRangerDataStore.edit { prefs ->
            prefs.remove(Keys.API_KEY_OR_TOKEN)
            prefs[Keys.IS_SIGNED_IN] = false
        }
    }

    companion object {
        private val LEGACY_MODEL_IDS = setOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash",
            "gpt-4o-mini",
            "gpt-4o",
            "gpt-4.1-mini",
            "claude-sonnet-4-20250514",
            "claude-3-7-sonnet-latest",
            "claude-3-5-haiku-latest",
            "qwen/qwen-2.5-72b-instruct",
            "GigaChat",
        )
    }
}
