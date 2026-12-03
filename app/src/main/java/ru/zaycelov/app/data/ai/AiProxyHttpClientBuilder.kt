package ru.zaycelov.app.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit

data class ProxyDiagnosticsResult(
    val ok: Boolean,
    val latencyMs: Long,
    val messageRu: String,
)

/**
 * Builds an OkHttpClient configured with optional SOCKS5 or HTTP/HTTPS proxy + authentication,
 * selectively routing ONLY foreign AI domains when [AiProxyConfig.onlyForForeignAi] is enabled
 * so Russian hunting maps (`mpr26.ru`), weather, and GigaChat remain fast and unaffected.
 */
object AiProxyHttpClientBuilder {

    private val foreignAiDomainSuffixes = listOf(
        "googleapis.com",
        "google.com",
        "openai.com",
        "anthropic.com",
        "openrouter.ai",
        "deepseek.com",
        "dashscope.aliyuncs.com",
    )

    internal fun shouldProxyHost(host: String, onlyForForeignAi: Boolean): Boolean {
        val h = host.trim().lowercase()
        if (h.isEmpty() || h == "localhost" || h == "127.0.0.1") return false
        // Never proxy Russian hunting ministry map or local virtual tile host
        if (h.endsWith("mpr26.ru") || h == "local.zaycelov.map") return false
        if (!onlyForForeignAi) return true
        return foreignAiDomainSuffixes.any { suffix -> h == suffix || h.endsWith(".$suffix") }
    }

    fun buildClient(baseClient: OkHttpClient, proxyConfig: AiProxyConfig): OkHttpClient {
        val builder = baseClient.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(55, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)

        if (!proxyConfig.isValidConfigured) {
            return builder.build()
        }

        val proxyType = when (proxyConfig.type) {
            AiProxyType.SOCKS5 -> Proxy.Type.SOCKS
            AiProxyType.HTTP -> Proxy.Type.HTTP
        }
        val proxy = Proxy(proxyType, InetSocketAddress.createUnresolved(proxyConfig.host.trim(), proxyConfig.port))

        // Selective proxy selector: routes foreign AI hosts through proxy, everything else direct
        builder.proxySelector(
            object : ProxySelector() {
                override fun select(uri: URI?): List<Proxy> {
                    val host = uri?.host.orEmpty()
                    return if (shouldProxyHost(host, proxyConfig.onlyForForeignAi)) {
                        listOf(proxy)
                    } else {
                        listOf(Proxy.NO_PROXY)
                    }
                }

                override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
                    // Handled by OkHttp call error reporting
                }
            },
        )

        if (proxyConfig.username.isNotBlank()) {
            if (proxyConfig.type == AiProxyType.HTTP) {
                val credential = Credentials.basic(proxyConfig.username.trim(), proxyConfig.password)
                builder.proxyAuthenticator { _, response ->
                    if (response.request.header("Proxy-Authorization") != null) {
                        null
                    } else {
                        response.request.newBuilder()
                            .header("Proxy-Authorization", credential)
                            .build()
                    }
                }
            } else {
                // Standard Java Authenticator for SOCKS5 username/password auth
                val user = proxyConfig.username.trim()
                val pass = proxyConfig.password.toCharArray()
                Authenticator.setDefault(
                    object : Authenticator() {
                        override fun getPasswordAuthentication(): PasswordAuthentication? {
                            return if (requestorType == RequestorType.PROXY) {
                                PasswordAuthentication(user, pass)
                            } else {
                                null
                            }
                        }
                    },
                )
            }
        }

        return builder.build()
    }

    suspend fun testProxyConnection(
        baseClient: OkHttpClient,
        proxyConfig: AiProxyConfig,
    ): ProxyDiagnosticsResult = withContext(Dispatchers.IO) {
        if (!proxyConfig.isValidConfigured) {
            return@withContext ProxyDiagnosticsResult(
                ok = false,
                latencyMs = 0L,
                messageRu = "Укажите корректный хост и порт прокси (например, 1..65535).",
            )
        }
        val testClient = buildClient(baseClient, proxyConfig).newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
        val t0 = System.currentTimeMillis()
        try {
            // Lightweight reachability probe to Google Gemini API endpoint (400/401/403 still proves network/TLS reachability!)
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models")
                .get()
                .build()
            testClient.newCall(req).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - t0
                ProxyDiagnosticsResult(
                    ok = true,
                    latencyMs = elapsed,
                    messageRu = "✓ Прокси работает! Доступ к Gemini API подтверждён (${elapsed} мс, HTTP ${resp.code}).",
                )
            }
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - t0
            ProxyDiagnosticsResult(
                ok = false,
                latencyMs = elapsed,
                messageRu = "Ошибка прокси (${elapsed} мс): ${e.message ?: "нет ответа"}",
            )
        }
    }
}
