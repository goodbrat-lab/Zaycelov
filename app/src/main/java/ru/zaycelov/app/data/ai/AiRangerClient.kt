package ru.zaycelov.app.data.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class AiReplyResult(
    val replyText: String,
    val modelUsed: String,
    val providerLabel: String,
)

/**
 * Multi-provider HTTP client for December 2026 Top-5 AI models + OAuth PKCE + live `/models` discovery:
 * - Google Gemini 4 (`gemini-4-neon`, `gemini-4-carbon`, `gemini-3.8-flash`)
 * - OpenAI GPT-6 (`gpt-6.2-sol`, `gpt-6.2-astra`)
 * - Anthropic Claude 5.5 (`claude-sonnet-5-5`, `claude-opus-5-5`)
 * - DeepSeek V3.2 (`deepseek-chat`, `deepseek-reasoner`)
 * - OpenRouter OAuth PKCE (`https://openrouter.ai/auth` -> `zaycelov://oauth`)
 * - Self-hosted OpenWebUI / LibreChat Login + Password JWT
 */
class AiRangerClient(
    private val baseHttpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) {
    private val httpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun clientFor(config: AiRangerConfig): OkHttpClient =
        if (config.proxy.isValidConfigured) {
            AiProxyHttpClientBuilder.buildClient(baseHttpClient, config.proxy)
        } else {
            httpClient
        }

    suspend fun testProxyConnection(proxyConfig: AiProxyConfig): ProxyDiagnosticsResult =
        AiProxyHttpClientBuilder.testProxyConnection(baseHttpClient, proxyConfig)

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Generates an official OAuth PKCE authorization URL so the hunter can log in with
     * Email/Password or Google account in the browser and return directly to `zaycelov://oauth`.
     */
    suspend fun prepareOpenRouterOAuthUrl(store: AiCredentialsStore): String {
        val verifierBytes = ByteArray(32)
        SecureRandom().nextBytes(verifierBytes)
        val verifier = Base64.encodeToString(
            verifierBytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        store.savePkceVerifier(verifier)
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(
            digest,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        return "https://openrouter.ai/auth?callback_url=zaycelov://oauth&code_challenge=$challenge&code_challenge_method=S256"
    }

    /**
     * Completes the OAuth PKCE callback (`zaycelov://oauth?code=...`) and persists the issued API key.
     */
    suspend fun completeOpenRouterOAuthCode(
        code: String,
        store: AiCredentialsStore,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val verifier = store.currentConfig().pkceVerifier
            val payload = buildJsonObject {
                put("code", code)
                if (verifier.isNotBlank()) {
                    put("code_verifier", verifier)
                    put("code_challenge_method", "S256")
                }
            }.toString()
            val req = Request.Builder()
                .url("https://openrouter.ai/api/v1/auth/keys")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            val cfg = store.currentConfig()
            clientFor(cfg).newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException("OAuth HTTP ${resp.code}: ${extractErrorMessage(raw)}"))
                }
                val key = json.parseToJsonElement(raw).jsonObject["key"]?.jsonPrimitive?.contentOrNull
                if (key.isNullOrBlank()) {
                    return@withContext Result.failure(IOException("Сервер OAuth не вернул ключ доступа"))
                }
                store.saveOAuthOpenRouterToken(key)
                Result.success(key)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Queries the provider's live `/models` endpoint so model IDs never become outdated.
     */
    suspend fun fetchLiveModels(config: AiRangerConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        val token = config.apiKeyOrToken.trim()
        val client = clientFor(config)
        try {
            if (config.provider == AiProviderFamily.GEMINI) {
                if (token.isBlank()) {
                    return@withContext Result.failure(IllegalArgumentException("Введите API-ключ для запроса списка моделей Gemini"))
                }
                val url = "${config.effectiveBaseUrl.trimEnd('/')}/v1beta/models?key=$token"
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IOException("HTTP ${resp.code}: ${extractErrorMessage(raw)}"))
                    }
                    val models = json.parseToJsonElement(raw).jsonObject["models"]?.jsonArray
                        ?.mapNotNull { el ->
                            val obj = el.jsonObject
                            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.removePrefix("models/")
                            val methods = obj["supportedGenerationMethods"]?.jsonArray
                                ?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                            if (name != null && ("generateContent" in methods || methods.isEmpty())) name else null
                        }
                        ?.filter { !it.contains("embedding") && !it.contains("aqa") }
                        ?.take(20)
                        .orEmpty()
                    return@withContext if (models.isNotEmpty()) {
                        Result.success(models)
                    } else {
                        Result.failure(IOException("Список моделей пуст"))
                    }
                }
            } else {
                val base = config.effectiveBaseUrl.trimEnd('/')
                val url = if (base.endsWith("/v1") || base.endsWith("/api")) "$base/models" else "$base/api/models"
                val reqBuilder = Request.Builder().url(url).get()
                if (token.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IOException("HTTP ${resp.code}: ${extractErrorMessage(raw)}"))
                    }
                    val root = json.parseToJsonElement(raw).jsonObject
                    val models = root["data"]?.jsonArray
                        ?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                        ?.take(25)
                        .orEmpty()
                    return@withContext if (models.isNotEmpty()) {
                        Result.success(models)
                    } else {
                        Result.failure(IOException("Список моделей пуст"))
                    }
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signInWithLoginPassword(
        serverBaseUrl: String,
        loginEmail: String,
        password: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanBase = serverBaseUrl.trim().trimEnd('/')
        if (!cleanBase.startsWith("http://") && !cleanBase.startsWith("https://")) {
            return@withContext Result.failure(
                IllegalArgumentException("Укажите корректный URL своего сервера (например, https://ai.myserver.ru)"),
            )
        }
        if (loginEmail.isBlank() || password.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Введите логин/email и пароль"),
            )
        }

        val endpoints = listOf(
            "$cleanBase/api/v1/auths/signin",
            "$cleanBase/api/auth/login",
        )

        val bodyJson = buildJsonObject {
            put("email", loginEmail.trim())
            put("password", password)
        }.toString()

        var lastError: String? = null
        for (url in endpoints) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .post(bodyJson.toRequestBody(jsonMediaType))
                    .header("Accept", "application/json")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val token = extractTokenFromAuthResponse(raw)
                        if (!token.isNullOrBlank()) {
                            return@withContext Result.success(token)
                        }
                        lastError = "Сервер ответил ${response.code}, но не выдал JWT токен."
                    } else {
                        lastError = "HTTP ${response.code}: ${extractErrorMessage(raw).ifBlank { response.message }}"
                    }
                }
            } catch (e: IOException) {
                lastError = "Сетевая ошибка ($url): ${e.message}"
            }
        }
        Result.failure(IOException(lastError ?: "Не удалось выполнить вход по логину и паролю"))
    }

    suspend fun sendChatCompletion(
        config: AiRangerConfig,
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String,
        enableWebSearch: Boolean = true,
    ): Result<AiReplyResult> = withContext(Dispatchers.IO) {
        val token = config.apiKeyOrToken.trim()
        if (token.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("ИИ не подключён — настройте ключ или OAuth в разделе «Настройки»."),
            )
        }

        val model = config.effectiveModel
        val recentHistory = history
            .filter { it.role == AiMessageRole.USER || it.role == AiMessageRole.ASSISTANT }
            .takeLast(8)

        val client = clientFor(config)
        try {
            val replyText = when (config.provider) {
                AiProviderFamily.GEMINI -> callGeminiNative(
                    client = client,
                    baseUrl = config.effectiveBaseUrl,
                    apiKey = token,
                    model = model,
                    systemPrompt = systemPrompt,
                    history = recentHistory,
                    userMessage = userMessage,
                    enableWebSearch = enableWebSearch,
                )

                AiProviderFamily.CLAUDE -> callAnthropicClaude(
                    client = client,
                    baseUrl = config.effectiveBaseUrl,
                    apiKey = token,
                    model = model,
                    systemPrompt = systemPrompt,
                    history = recentHistory,
                    userMessage = userMessage,
                )

                AiProviderFamily.CHATGPT,
                AiProviderFamily.DEEPSEEK,
                AiProviderFamily.QWEN_OPENROUTER,
                AiProviderFamily.GIGACHAT_YANDEX,
                AiProviderFamily.CUSTOM_LOGIN_SERVER -> callOpenAiCompatible(
                    client = client,
                    config = config,
                    token = token,
                    model = model,
                    systemPrompt = systemPrompt,
                    history = recentHistory,
                    userMessage = userMessage,
                )
            }
            Result.success(
                AiReplyResult(
                    replyText = replyText.trim(),
                    modelUsed = model,
                    providerLabel = "${config.provider.displayNameRu} ($model)",
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun callGeminiNative(
        client: OkHttpClient,
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String,
        enableWebSearch: Boolean = true,
    ): String {
        val url = "${baseUrl.trimEnd('/')}/v1beta/models/$model:generateContent?key=$apiKey"
        val payload = buildJsonObject {
            put(
                "system_instruction",
                buildJsonObject {
                    put(
                        "parts",
                        buildJsonArray {
                            addJsonObject { put("text", systemPrompt) }
                        },
                    )
                },
            )
            put(
                "contents",
                buildJsonArray {
                    for (msg in history) {
                        addJsonObject {
                            put("role", if (msg.role == AiMessageRole.ASSISTANT) "model" else "user")
                            put(
                                "parts",
                                buildJsonArray {
                                    addJsonObject { put("text", msg.content) }
                                },
                            )
                        }
                    }
                    addJsonObject {
                        put("role", "user")
                        put(
                            "parts",
                            buildJsonArray {
                                addJsonObject { put("text", userMessage) }
                            },
                        )
                    }
                },
            )
            if (enableWebSearch) {
                put(
                    "tools",
                    buildJsonArray {
                        addJsonObject {
                            put("google_search", buildJsonObject {})
                        }
                    },
                )
            }
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", 0.35)
                    put("maxOutputTokens", 1800)
                },
            )
        }.toString()

        val request = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Gemini HTTP ${response.code}: ${extractErrorMessage(raw)}")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val firstCandidate = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            val firstText = firstCandidate
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("\n")
            if (firstText.isNullOrBlank()) {
                throw IOException("Gemini вернул пустой ответ.")
            }
            // Append live Google Search grounding citations if Gemini used web search
            val sources = firstCandidate["groundingMetadata"]?.jsonObject
                ?.get("groundingChunks")?.jsonArray
                ?.mapNotNull { chunk ->
                    val web = chunk.jsonObject["web"]?.jsonObject ?: return@mapNotNull null
                    val title = web["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    val uri = web["uri"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    if (uri.startsWith("http")) {
                        if (title.isNotBlank()) "• $title ($uri)" else "• $uri"
                    } else null
                }
                ?.distinct()
                ?.take(4)
                .orEmpty()
            return if (sources.isNotEmpty()) {
                "$firstText\n\n🌐 Источники из интернета:\n${sources.joinToString("\n")}"
            } else {
                firstText
            }
        }
    }

    private fun callAnthropicClaude(
        client: OkHttpClient,
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String,
    ): String {
        val url = "${baseUrl.trimEnd('/')}/messages"
        val payload = buildJsonObject {
            put("model", model)
            put("max_tokens", 1600)
            put("temperature", 0.35)
            put("system", systemPrompt)
            put(
                "messages",
                buildJsonArray {
                    for (msg in history) {
                        addJsonObject {
                            put("role", if (msg.role == AiMessageRole.ASSISTANT) "assistant" else "user")
                            put("content", msg.content)
                        }
                    }
                    addJsonObject {
                        put("role", "user")
                        put("content", userMessage)
                    }
                },
            )
        }.toString()

        val request = Request.Builder()
            .url(url)
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Claude HTTP ${response.code}: ${extractErrorMessage(raw)}")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val text = root["content"]?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("\n")
            if (text.isNullOrBlank()) {
                throw IOException("Claude вернул пустой ответ.")
            }
            return text
        }
    }

    private fun callOpenAiCompatible(
        client: OkHttpClient,
        config: AiRangerConfig,
        token: String,
        model: String,
        systemPrompt: String,
        history: List<AiChatMessage>,
        userMessage: String,
    ): String {
        val url = resolveOpenAiEndpoint(config)
        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.35)
            put(
                "messages",
                buildJsonArray {
                    addJsonObject {
                        put("role", "system")
                        put("content", systemPrompt)
                    }
                    for (msg in history) {
                        addJsonObject {
                            put("role", if (msg.role == AiMessageRole.ASSISTANT) "assistant" else "user")
                            put("content", msg.content)
                        }
                    }
                    addJsonObject {
                        put("role", "user")
                        put("content", userMessage)
                    }
                },
            )
        }.toString()

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .post(payload.toRequestBody(jsonMediaType))

        if (config.provider == AiProviderFamily.QWEN_OPENROUTER) {
            reqBuilder.header("HTTP-Referer", "https://zaycelov.app")
            reqBuilder.header("X-Title", "Zaycelov Hunting Assistant")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("${config.provider.displayNameRu} HTTP ${response.code}: ${extractErrorMessage(raw)}")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val content = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
            if (content.isNullOrBlank()) {
                throw IOException("Модель вернула пустой ответ.")
            }
            return content
        }
    }

    internal fun resolveOpenAiEndpoint(config: AiRangerConfig): String {
        val base = config.effectiveBaseUrl.trimEnd('/')
        if (base.endsWith("/chat/completions")) return base
        return if (config.provider == AiProviderFamily.CUSTOM_LOGIN_SERVER &&
            !base.endsWith("/v1") && !base.endsWith("/api")
        ) {
            "$base/api/chat/completions"
        } else {
            "$base/chat/completions"
        }
    }

    internal fun extractTokenFromAuthResponse(rawJson: String): String? {
        return try {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            obj["token"]?.jsonPrimitive?.contentOrNull
                ?: obj["access_token"]?.jsonPrimitive?.contentOrNull
                ?: (obj["data"] as? JsonObject)?.get("token")?.jsonPrimitive?.contentOrNull
        } catch (_: Exception) {
            null
        }
    }

    private fun extractErrorMessage(raw: String): String {
        return try {
            val obj = json.parseToJsonElement(raw).jsonObject
            val err = obj["error"]
            when (err) {
                is JsonObject -> err["message"]?.jsonPrimitive?.contentOrNull ?: raw.take(180)
                is JsonPrimitive -> err.contentOrNull ?: raw.take(180)
                else -> obj["detail"]?.jsonPrimitive?.contentOrNull
                    ?: obj["message"]?.jsonPrimitive?.contentOrNull
                    ?: raw.take(180)
            }
        } catch (_: Exception) {
            raw.take(180)
        }
    }
}
