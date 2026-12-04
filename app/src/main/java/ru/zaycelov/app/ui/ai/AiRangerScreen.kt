package ru.zaycelov.app.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WbCloudy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.zaycelov.app.data.ai.AiChatMessage
import ru.zaycelov.app.data.ai.AiMessageRole
import ru.zaycelov.app.data.ai.SuggestedPoiCandidate
import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.ui.map.MapUiState

/**
 * Clean, distraction-free in-app AI Ranger chat.
 * All AI provider, model, API key, OAuth and SOCKS5/HTTP Proxy settings live cleanly in the dedicated Settings tab.
 */
@Composable
fun AiRangerScreen(
    viewModel: AiRangerViewModel,
    mapUiState: MapUiState,
    language: AppLanguage,
    onAddSuggestedPoiToMap: (SuggestedPoiCandidate) -> Unit,
    onOpenAiSettings: () -> Unit,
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
        // Clean Chat Header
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
                        text = if (isEn) "AI Ranger" else "ИИ Егерь",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    val proxyBadge = if (uiState.config.proxy.isValidConfigured) " • Прокси ✓" else ""
                    Text(
                        text = if (uiState.config.isSignedIn) {
                            "✓ ${uiState.config.effectiveModel}$proxyBadge"
                        } else {
                            "${uiState.config.provider.displayNameRu} (не подключён)$proxyBadge"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uiState.config.isSignedIn) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (uiState.messages.isNotEmpty()) {
                    IconButton(onClick = { viewModel.clearChat() }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Очистить чат")
                    }
                }
                IconButton(onClick = onOpenAiSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "Настройки ИИ и прокси")
                }
            }
        }

        // Compact prompt to configure AI inside Settings (never kicks user out to external browser!)
        if (!uiState.config.isSignedIn) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Для работы с Gemini / ChatGPT / Claude прямо в этом чате (с данными угодья и поиском в интернете) подключите ключ и прокси в «Настройках».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = onOpenAiSettings,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(if (isEn) "Setup" else "Настроить")
                    }
                }
            }
        }

        // Quick 1-Tap Tactical Chips + Web Search Grounding toggle
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item {
                FilterChip(
                    selected = uiState.webSearchEnabled,
                    onClick = { viewModel.toggleWebSearch() },
                    leadingIcon = {
                        Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = {
                        Text(
                            if (uiState.webSearchEnabled) {
                                if (isEn) "Web Search: ON" else "Поиск в сети: ВКЛ"
                            } else {
                                if (isEn) "Web Search: OFF" else "Поиск в сети: ВЫКЛ"
                            },
                        )
                    },
                )
            }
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
                        text = "Активный участок: ${mapUiState.selectedSpot.name} • ${species.nameRu}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "• ИИ автоматически получает все данные вашего угодья: погоду, ветер, сумерки NOAA, лучшие точки лёжки и ваши метки POI на карте.\n" +
                            "• При включённом «Поиск в сети: ВКЛ» Google Gemini 4 также ищет свежую информацию в интернете (приказы по срокам охоты, баллистику, законы) и отвечает прямо здесь.\n" +
                            "• Заметки на карту (100% офлайн): введите текст внизу и нажмите иконку метки 📍.",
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
