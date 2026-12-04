package ru.zaycelov.app.ui.ai

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.zaycelov.app.data.ai.AiProviderFamily
import ru.zaycelov.app.data.ai.AiProxyConfig
import ru.zaycelov.app.data.ai.AiProxyType

/**
 * Full-width, spacious AI Provider, Model, Authorization & SOCKS5/HTTP Proxy configuration section
 * hosted inside the scrollable Settings screen so every text field is comfortable to type in.
 */
@Composable
fun AiAndProxySettingsSection(
    aiViewModel: AiRangerViewModel,
    isEn: Boolean,
    modifier: Modifier = Modifier,
) {
    val uiState by aiViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val cfg = uiState.config

    var customModelText by rememberSaveable(cfg.effectiveModel) { mutableStateOf(cfg.effectiveModel) }
    var apiKeyInput by remember(cfg.apiKeyOrToken) { mutableStateOf(cfg.apiKeyOrToken) }
    var serverUrl by rememberSaveable(cfg.provider.id) {
        mutableStateOf(cfg.serverBaseUrl.ifBlank { cfg.provider.apiBaseUrl })
    }
    var loginEmail by rememberSaveable { mutableStateOf(cfg.loginEmail) }
    var password by remember { mutableStateOf("") }

    var proxyEnabled by rememberSaveable(cfg.proxy.enabled) { mutableStateOf(cfg.proxy.enabled) }
    var proxyType by rememberSaveable(cfg.proxy.type.id) { mutableStateOf(cfg.proxy.type) }
    var proxyHost by rememberSaveable(cfg.proxy.host) { mutableStateOf(cfg.proxy.host) }
    var proxyPort by rememberSaveable(cfg.proxy.port) { mutableStateOf(cfg.proxy.port.toString()) }
    var proxyUser by rememberSaveable(cfg.proxy.username) { mutableStateOf(cfg.proxy.username) }
    var proxyPass by remember(cfg.proxy.password) { mutableStateOf(cfg.proxy.password) }
    var proxyForeignOnly by rememberSaveable(cfg.proxy.onlyForForeignAi) { mutableStateOf(cfg.proxy.onlyForForeignAi) }

    fun buildCurrentProxy(): AiProxyConfig = AiProxyConfig(
        enabled = proxyEnabled,
        type = proxyType,
        host = proxyHost.trim(),
        port = proxyPort.toIntOrNull()?.coerceIn(1, 65535) ?: 1080,
        username = proxyUser.trim(),
        password = proxyPass,
        onlyForForeignAi = proxyForeignOnly,
    )

    val modelsToShow = uiState.liveServerModels.ifEmpty { cfg.provider.availableModels }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // ==================== 1. AI PROVIDER & MODEL AUTH CARD ====================
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (isEn) "🤖 AI Ranger: Provider & Model" else "🤖 ИИ Егерь: провайдер и авторизация",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (cfg.isSignedIn) {
                        "✓ Подключён в приложении: ${cfg.provider.displayNameRu} (${cfg.effectiveModel})"
                    } else {
                        "Подключите API-ключ (или OAuth в 1 клик) — ИИ будет работать прямо внутри приложения с данными угодья и поиском в интернете."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (cfg.isSignedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Provider chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AiProviderFamily.entries) { provider ->
                        FilterChip(
                            selected = cfg.provider == provider,
                            onClick = { aiViewModel.selectProvider(provider) },
                            label = {
                                Text(
                                    text = if (isEn) provider.displayNameEn else provider.displayNameRu,
                                    maxLines = 1,
                                )
                            },
                        )
                    }
                }

                // Model chips + live refresh
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Модель (линейка 12.2026):",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton(
                        onClick = aiViewModel::refreshModelsFromServer,
                        enabled = !uiState.isFetchingModels,
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (uiState.isFetchingModels) "..." else "С сервера", style = MaterialTheme.typography.labelSmall)
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(modelsToShow) { model ->
                        FilterChip(
                            selected = cfg.effectiveModel == model,
                            onClick = {
                                customModelText = model
                                aiViewModel.selectModel(model)
                            },
                            label = { Text(model, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = customModelText,
                        onValueChange = { customModelText = it },
                        label = { Text("ID модели") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(onClick = { aiViewModel.selectModel(customModelText) }) {
                        Text("ОК")
                    }
                }

                HorizontalDivider()

                if (cfg.provider.supportsDirectLoginPasswordJwt) {
                    Text(
                        text = "Вход по логину и паролю (OpenWebUI / LibreChat):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("URL сервера (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = loginEmail,
                        onValueChange = { loginEmail = it },
                        label = { Text("Логин / Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Пароль") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { aiViewModel.signInWithLoginPassword(serverUrl, loginEmail, password) },
                        enabled = !uiState.isSigningIn,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (uiState.isSigningIn) "Вход..." else "Войти на сервер")
                    }
                } else {
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("API-ключ ${cfg.provider.displayNameRu}") },
                        placeholder = { Text("Вставьте ключ (например AIza... или sk-...)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clipText = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                    if (clipText.isNotBlank()) {
                                        apiKeyInput = clipText
                                        Toast.makeText(context, "Ключ вставлен из буфера", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "Буфер обмена пуст", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Вставить из буфера")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { aiViewModel.saveApiKey(apiKeyInput, null) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Сохранить ключ")
                        }
                        cfg.provider.oauthPortalUrl?.let { portal ->
                            OutlinedButton(
                                onClick = { openExternalUrl(context, portal) },
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Получить")
                            }
                        }
                    }

                    // 1-click unified OAuth PKCE (returns directly back into the app via OAuthCallbackActivity!)
                    FilledTonalButton(
                        onClick = {
                            aiViewModel.startUnifiedOAuthSignIn { oauthUrl ->
                                openExternalUrl(context, oauthUrl)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Быстрый OAuth-вход (OpenRouter → Gemini 4 / GPT-6 / Claude)")
                    }
                }

                if (cfg.isSignedIn) {
                    TextButton(onClick = aiViewModel::signOutAndClear) {
                        Text("Выйти и удалить сохранённый ключ")
                    }
                }

                uiState.authFeedbackMessage?.let { feedback ->
                    Text(
                        text = feedback,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // ==================== 2. DEDICATED PROXY SETTINGS CARD ====================
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "🌐 Прокси для зарубежных ИИ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "SOCKS5 / HTTP для Gemini, ChatGPT, Claude и OpenRouter",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = proxyEnabled,
                        onCheckedChange = {
                            proxyEnabled = it
                            aiViewModel.saveProxyConfig(buildCurrentProxy().copy(enabled = it))
                        },
                    )
                }

                if (proxyEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiProxyType.entries.forEach { t ->
                            FilterChip(
                                selected = proxyType == t,
                                onClick = { proxyType = t },
                                label = { Text(t.label) },
                            )
                        }
                    }

                    // Full-width comfortable inputs so nothing is ever squished!
                    OutlinedTextField(
                        value = proxyHost,
                        onValueChange = { proxyHost = it },
                        label = { Text("IP-адрес или домен прокси") },
                        placeholder = { Text("например, 185.100.10.20 или proxy.example.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = proxyPort,
                        onValueChange = { proxyPort = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Порт (1–65535)") },
                        placeholder = { Text("например, 1080 или 8080") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = proxyUser,
                        onValueChange = { proxyUser = it },
                        label = { Text("Логин прокси (если требуется)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = proxyPass,
                        onValueChange = { proxyPass = it },
                        label = { Text("Пароль прокси (если требуется)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Только зарубежные ИИ (не проксировать mpr26.ru, карты РФ и GigaChat)",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = proxyForeignOnly, onCheckedChange = { proxyForeignOnly = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { aiViewModel.saveProxyConfig(buildCurrentProxy()) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Сохранить")
                        }
                        OutlinedButton(
                            onClick = { aiViewModel.testProxyConnection(buildCurrentProxy()) },
                            enabled = !uiState.isTestingProxy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (uiState.isTestingProxy) "Проверка..." else "Проверить связь")
                        }
                    }

                    uiState.proxyStatusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
