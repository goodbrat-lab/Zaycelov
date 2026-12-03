package ru.zaycelov.app.ui.ai

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbCloudy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.zaycelov.app.data.ai.AiChatMessage
import ru.zaycelov.app.data.ai.AiHuntContextBuilder
import ru.zaycelov.app.data.ai.AiMessageRole
import ru.zaycelov.app.data.ai.AiProviderFamily
import ru.zaycelov.app.data.ai.AiProxyConfig
import ru.zaycelov.app.data.ai.AiProxyType
import ru.zaycelov.app.data.ai.SuggestedPoiCandidate
import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.ui.map.MapUiState

@Composable
fun AiRangerScreen(
    viewModel: AiRangerViewModel,
    mapUiState: MapUiState,
    language: AppLanguage,
    onAddSuggestedPoiToMap: (SuggestedPoiCandidate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isEn = language == AppLanguage.EN
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val species = remember(mapUiState.userSettings.targetSpeciesId) {
        GameSpeciesCatalog.byId(mapUiState.userSettings.targetSpeciesId)
    }

    // If hunter opened the embedded in-app account WebView (DeepSeek / Qwen / GigaChat / Custom Server)
    if (uiState.showEmbeddedWebView) {
        EmbeddedAccountChatWebView(
            provider = uiState.config.provider,
            customUrl = uiState.config.serverBaseUrl,
            mapUiState = mapUiState,
            language = language,
            onClose = { viewModel.setShowEmbeddedWebView(false) },
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Clean Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                    Text(
                        text = if (isEn) "AI Ranger (12.2026)" else "ИИ Егерь",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (uiState.config.isSignedIn) {
                            "✓ Подключён: ${uiState.config.effectiveModel}"
                        } else {
                            "${uiState.config.provider.displayNameRu} • ${uiState.config.effectiveModel}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { viewModel.toggleAdvancedConfig() }) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    val proxyTag = if (uiState.config.proxy.isValidConfigured) " • Прокси ✓" else ""
                    Text((if (isEn) "Model / Proxy" else "Модель / Прокси") + proxyTag)
                }
                if (uiState.messages.isNotEmpty()) {
                    IconButton(onClick = { viewModel.clearChat() }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null)
                    }
                }
            }
        }

        // Top-5 Provider Chips (Dec 2026 lineup)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(AiProviderFamily.entries) { provider ->
                FilterChip(
                    selected = uiState.config.provider == provider,
                    onClick = { viewModel.selectProvider(provider) },
                    label = {
                        Text(
                            text = if (isEn) provider.displayNameEn else provider.displayNameRu,
                            maxLines = 1,
                        )
                    },
                )
            }
        }

        // Primary Account Sign-In Card (works by Login & Password for ALL users!)
        if (!uiState.config.isSignedIn) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val prov = uiState.config.provider
                    Text(
                        text = if (prov == AiProviderFamily.GEMINI || prov == AiProviderFamily.CHATGPT || prov == AiProviderFamily.CLAUDE) {
                            "Вход в личный аккаунт ${prov.displayNameRu} по вашему Логину/Паролю или Google-аккаунту:"
                        } else {
                            "Вход по Логину и Паролю в ${prov.displayNameRu} прямо внутри приложения:"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val prompt = AiHuntContextBuilder.buildWebBridgePrompt(mapUiState, inputText, language)
                                copyToClipboard(context, prompt)
                                if (prov.supportsEmbeddedWebViewLogin && !prov.supportsDirectLoginPasswordJwt) {
                                    Toast.makeText(
                                        context,
                                        "Данные участка скопированы! Войдите в аккаунт и вставьте запрос.",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    viewModel.setShowEmbeddedWebView(true)
                                } else if (prov.supportsDirectLoginPasswordJwt) {
                                    viewModel.toggleAdvancedConfig()
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Участок скопирован! Открываю вход в ${prov.displayNameRu} (Custom Tab)...",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    openInAppCustomTab(context, prov.webChatUrl)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Войти в ${prov.displayNameRu}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                viewModel.startUnifiedOAuthSignIn { oauthUrl ->
                                    openInAppCustomTab(context, oauthUrl)
                                }
                            },
                        ) {
                            Text("OAuth Чат", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Collapsible Model, API & Proxy Settings Panel
        if (uiState.showAdvancedConfig) {
            AdvancedModelAndAuthCard(
                uiState = uiState,
                isEn = isEn,
                onSelectModel = viewModel::selectModel,
                onRefreshLiveModels = viewModel::refreshModelsFromServer,
                onSaveApiKey = viewModel::saveApiKey,
                onSignInJwt = viewModel::signInWithLoginPassword,
                onSaveProxy = viewModel::saveProxyConfig,
                onTestProxy = viewModel::testProxyConnection,
                onClearCredentials = viewModel::signOutAndClear,
                onGetApiKeyUrl = { url -> openInAppCustomTab(context, url) },
            )
        }

        // Quick 1-Tap Tactical Chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item {
                AssistChip(
                    onClick = {
                        val q = "Составь пошаговый план обхода участка «${mapUiState.selectedSpot.name}» на вид «${species.nameRu}» против ветра по топ-точкам с безопасным возвратом к машине."
                        viewModel.sendUserQuestion(q, mapUiState, language)
                    },
                    leadingIcon = { Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (isEn) "Hunt Route" else "План обхода") },
                )
            }
            item {
                AssistChip(
                    onClick = {
                        val q = "Проанализируй текущую погоду, ветер и сумерки для вида «${species.nameRu}». Где сейчас наиболее вероятна встреча?"
                        viewModel.sendUserQuestion(q, mapUiState, language)
                    },
                    leadingIcon = { Icon(Icons.Default.WbCloudy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (isEn) "Weather & Wind" else "Погода и ветер") },
                )
            }
            item {
                AssistChip(
                    onClick = { viewModel.generateOfflineTacticalBriefing(mapUiState, language) },
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (isEn) "Offline Briefing" else "Офлайн-расчёт") },
                )
            }
        }

        // Chat Feed
        if (uiState.messages.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Актуальный участок: ${mapUiState.selectedSpot.name} • ${species.nameRu}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "• Линейка моделей обновлена на 12.2026: Gemini 4 (Hydrogen / Neon / Carbon / Argon / 3.8 Flash), OpenAI GPT-6.2 (Sol / Astra), Claude 5.5, DeepSeek V3.2, Qwen 3.8 Max и GigaChat 2.\n" +
                            "• Для зарубежных ИИ (Gemini, ChatGPT, Claude) можно настроить SOCKS5/HTTP прокси в кнопке «Модель / Прокси» выше (российские карты и mpr26.ru прокси не затрагивает!).\n" +
                            "• Заметки на карту (офлайн): введите текст внизу и нажмите иконку метки 📍.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(uiState.messages, key = { it.id }) { msg ->
                    AiMessageCard(
                        message = msg,
                        isEn = isEn,
                        onCopy = {
                            copyToClipboard(context, msg.content)
                            Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                        },
                        onPinCandidate = { cand ->
                            onAddSuggestedPoiToMap(cand)
                            viewModel.markPoiAdded(msg.id, cand.id)
                        },
                    )
                }
                if (uiState.isSending) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Ответ от ${uiState.config.effectiveModel}...",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }

        // Input Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = if (isEn) "Question or field note..." else "Вопрос егерю или заметка для карты...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                maxLines = 3,
            )
            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        viewModel.parseFieldNoteToPois(inputText, mapUiState, language)
                        inputText = ""
                    }
                },
                enabled = inputText.isNotBlank(),
            ) {
                Icon(
                    imageVector = Icons.Default.AddLocationAlt,
                    contentDescription = "В точки на карте",
                    tint = MaterialTheme.colorScheme.secondary,
                )
            }
            IconButton(
                onClick = {
                    if (inputText.isNotBlank() && !uiState.isSending) {
                        viewModel.sendUserQuestion(inputText, mapUiState, language)
                        inputText = ""
                    }
                },
                enabled = inputText.isNotBlank() && !uiState.isSending,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Отправить",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EmbeddedAccountChatWebView(
    provider: AiProviderFamily,
    customUrl: String,
    mapUiState: MapUiState,
    language: AppLanguage,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val targetUrl = customUrl.takeIf { it.startsWith("http") } ?: provider.webChatUrl

    Column(modifier = modifier) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                    Text(
                        text = provider.displayNameRu,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                FilledTonalButton(
                    onClick = {
                        val prompt = AiHuntContextBuilder.buildWebBridgePrompt(mapUiState, "", language)
                        copyToClipboard(context, prompt)
                        Toast.makeText(
                            context,
                            "Контекст участка скопирован! Нажмите «Вставить» в поле ввода чата.",
                            Toast.LENGTH_LONG,
                        ).show()
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Скопировать участок", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        HorizontalDivider()
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    webViewClient = WebViewClient()
                    loadUrl(targetUrl)
                }
            },
        )
    }
}

@Composable
private fun AdvancedModelAndAuthCard(
    uiState: AiRangerUiState,
    isEn: Boolean,
    onSelectModel: (String) -> Unit,
    onRefreshLiveModels: () -> Unit,
    onSaveApiKey: (String, String?) -> Unit,
    onSignInJwt: (String, String, String) -> Unit,
    onSaveProxy: (AiProxyConfig) -> Unit,
    onTestProxy: (AiProxyConfig) -> Unit,
    onClearCredentials: () -> Unit,
    onGetApiKeyUrl: (String) -> Unit,
) {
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

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isEn) "Active Model (12.2026)" else "Выбор модели (12.2026)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(
                    onClick = onRefreshLiveModels,
                    enabled = !uiState.isFetchingModels,
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (uiState.isFetchingModels) "..." else "Обновить список с сервера", style = MaterialTheme.typography.labelSmall)
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(modelsToShow) { model ->
                    FilterChip(
                        selected = cfg.effectiveModel == model,
                        onClick = {
                            customModelText = model
                            onSelectModel(model)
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
                    label = { Text("ID модели (можно вписать любую)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(onClick = { onSelectModel(customModelText) }) {
                    Text("ОК")
                }
            }

            HorizontalDivider()

            if (cfg.provider.supportsDirectLoginPasswordJwt) {
                Text(
                    text = "Вход по Логину и Паролю на свой сервер (OpenWebUI / LibreChat):",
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
                    onClick = { onSignInJwt(serverUrl, loginEmail, password) },
                    enabled = !uiState.isSigningIn,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (uiState.isSigningIn) "Вход..." else "Войти по логину и паролю")
                }
            } else {
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("API-ключ ${cfg.provider.displayNameRu} (опционально)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { onSaveApiKey(apiKeyInput, null) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Сохранить ключ")
                    }
                    cfg.provider.oauthPortalUrl?.let { portal ->
                        OutlinedButton(onClick = { onGetApiKeyUrl(portal) }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Получить")
                        }
                    }
                }
            }

            HorizontalDivider()

            // ==================== PROXY FOR FOREIGN AI ====================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🌐 Прокси для зарубежных ИИ (SOCKS5 / HTTP)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Для Gemini, ChatGPT, Claude и OpenRouter",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = proxyEnabled,
                    onCheckedChange = {
                        proxyEnabled = it
                        onSaveProxy(buildCurrentProxy().copy(enabled = it))
                    },
                )
            }

            if (proxyEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiProxyType.entries.forEach { t ->
                        FilterChip(
                            selected = proxyType == t,
                            onClick = { proxyType = t },
                            label = { Text(t.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = proxyHost,
                        onValueChange = { proxyHost = it },
                        label = { Text("IP / Хост") },
                        placeholder = { Text("185.x.x.x") },
                        singleLine = true,
                        modifier = Modifier.weight(2f),
                    )
                    OutlinedTextField(
                        value = proxyPort,
                        onValueChange = { proxyPort = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Порт") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = proxyUser,
                        onValueChange = { proxyUser = it },
                        label = { Text("Логин (опц.)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = proxyPass,
                        onValueChange = { proxyPass = it },
                        label = { Text("Пароль (опц.)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Только зарубежные ИИ (не проксировать карты РФ и mpr26.ru)",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = proxyForeignOnly, onCheckedChange = { proxyForeignOnly = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { onSaveProxy(buildCurrentProxy()) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Сохранить прокси", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onTestProxy(buildCurrentProxy()) },
                        enabled = !uiState.isTestingProxy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (uiState.isTestingProxy) "Проверка..." else "Проверить связь", style = MaterialTheme.typography.labelSmall)
                    }
                }
                uiState.proxyStatusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (cfg.isSignedIn) {
                TextButton(onClick = onClearCredentials) {
                    Text("Выйти и удалить сохранённый токен")
                }
            }

            uiState.authFeedbackMessage?.let { feedback ->
                Text(
                    text = feedback,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun AiMessageCard(
    message: AiChatMessage,
    isEn: Boolean,
    onCopy: () -> Unit,
    onPinCandidate: (SuggestedPoiCandidate) -> Unit,
) {
    val isUser = message.role == AiMessageRole.USER
    val containerColor = if (isUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isUser) "Охотник" else message.providerLabel.ifBlank { "ИИ Егерь" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                IconButton(onClick = onCopy, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                }
            }

            Text(text = message.content, style = MaterialTheme.typography.bodyMedium)

            if (message.suggestedPois.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    message.suggestedPois.forEach { cand ->
                        val typeLabel = when (cand.type) {
                            FieldWaypointType.GAME_HARVESTED -> "🏆 Добыл"
                            FieldWaypointType.HARE_FLUSH -> "👀 Видел"
                            FieldWaypointType.TRACKS_FEEDING -> "🐾 Следы"
                            FieldWaypointType.CAR_PARKING -> "🚗 Авто"
                            FieldWaypointType.PREDATOR_DEN -> "⚠ Хищник"
                            FieldWaypointType.FIELD_NOTE -> "📝 Поле"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$typeLabel: ${cand.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (cand.addedToMap) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isEn) "On map" else "На карте", style = MaterialTheme.typography.labelSmall)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onPinCandidate(cand) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(if (isEn) "+ To Map" else "+ На карту", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Zaycelov Hunting Sector", text))
}

/**
 * Opens URL in an in-app Chrome Custom Tab (sharing the user's real Google/OpenAI/Claude login session!)
 * without adding external SDK bloat.
 */
private fun openInAppCustomTab(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            val extras = Bundle().apply {
                putBinder("android.support.customtabs.extra.SESSION", null)
                putInt("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF1B2E20.toInt())
            }
            putExtras(extras)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Не удалось открыть: $url", Toast.LENGTH_SHORT).show()
    }
}
