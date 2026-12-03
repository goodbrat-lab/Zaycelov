package ru.zaycelov.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.data.local.HuntingMethod
import ru.zaycelov.app.data.maps.SouthCaucasusRegionsCatalog
import ru.zaycelov.app.data.spots.OfficialHuntingGroundsRegistry

/**
 * Friendly 3-step first-launch Hunter Onboarding Wizard:
 * 1. Знакомство (Имя / позывной + домашний регион)
 * 2. Выбор «Угодья по умолчанию» из официального реестра (ОДОУ 26:XX:10 или СКОООР/Частные)
 * 3. Любимый вид дичи и способ охоты
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialName: String = "",
    initialRegionId: String = "26_stavropol",
    initialSpotId: String = "sk_26_10",
    initialSpeciesId: String = GameSpeciesCatalog.DEFAULT_SPECIES_ID,
    initialMethod: HuntingMethod = HuntingMethod.STALKING_SOLO,
    onComplete: (
        hunterName: String,
        homeRegionId: String,
        defaultSpotId: String,
        targetSpeciesId: String,
        huntingMethod: HuntingMethod,
    ) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var hunterName by rememberSaveable { mutableStateOf(initialName) }
    var selectedRegionId by rememberSaveable { mutableStateOf(initialRegionId.ifBlank { "26_stavropol" }) }
    var selectedSpotId by rememberSaveable {
        mutableStateOf(initialSpotId.ifBlank { "sk_26_10" })
    }
    var selectedSpeciesId by rememberSaveable { mutableStateOf(initialSpeciesId) }
    var selectedMethod by rememberSaveable { mutableStateOf(initialMethod) }
    var spotQuery by rememberSaveable { mutableStateOf("") }

    val filteredGrounds = remember(spotQuery) {
        val q = spotQuery.trim().lowercase()
        OfficialHuntingGroundsRegistry.allRecords.filter { rec ->
            q.isEmpty() ||
                rec.code.lowercase().contains(q) ||
                rec.districtNameRu.lowercase().contains(q) ||
                rec.nameRu.lowercase().contains(q) ||
                rec.operatorName.lowercase().contains(q)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Шаг ${step + 1} из 3",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(onClick = onSkip) {
                    Text("Пропустить")
                }
            }

            LinearProgressIndicator(
                progress = { (step + 1) / 3f },
                modifier = Modifier.fillMaxWidth(),
            )

            when (step) {
                0 -> {
                    Text(
                        text = "Добро пожаловать в «Охотничий помощник»!",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Давайте познакомимся, чтобы приложение сразу открывало ваши угодья, погоду и подсказки под ваш стиль охоты.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = hunterName,
                        onValueChange = { hunterName = it },
                        label = { Text("Как к вам обращаться? (Имя или позывной)") },
                        placeholder = { Text("Например: Алексей") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Ваш основной регион охоты:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                    ) {
                        items(SouthCaucasusRegionsCatalog.allRegions, key = { it.id }) { region ->
                            val isSelected = selectedRegionId == region.id
                            Card(
                                onClick = { selectedRegionId = region.id },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(region.nameRu, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            region.district.titleRu,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val greetingPrefix = hunterName.trim().takeIf { it.isNotBlank() }?.let { "$it, выберите" } ?: "Выберите"
                    Text(
                        text = "$greetingPrefix угодье по умолчанию",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Приложение запомнит ваш выбор и при каждом запуске будет сразу открывать это хозяйство (ОДОУ или СКОООР/частное).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = spotQuery,
                        onValueChange = { spotQuery = it },
                        placeholder = { Text("Поиск по району или коду (напр. Шпаковский, 26:09, СКОООР)…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                    ) {
                        items(filteredGrounds, key = { it.id }) { rec ->
                            val isSelected = selectedSpotId == rec.id
                            Card(
                                onClick = { selectedSpotId = rec.id },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${rec.code} ${rec.nameRu}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = "${if (rec.isPublicOdou) "🟢 ОДОУ" else "🟡 Закреплённое"} • ${rec.operatorName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Default.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFFFB300),
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    Text(
                        text = "Целевая дичь и стиль охоты",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Это настроит модель расчёта стаций и тактические советы егеря (в любой момент меняется в 1 нажатие на карте).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Основной способ охоты:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedMethod == HuntingMethod.STALKING_SOLO,
                            onClick = { selectedMethod = HuntingMethod.STALKING_SOLO },
                            label = { Text("🥾 Самотоп") },
                        )
                        FilterChip(
                            selected = selectedMethod == HuntingMethod.WITH_DOG,
                            onClick = { selectedMethod = HuntingMethod.WITH_DOG },
                            label = { Text("🐕 С собакой") },
                        )
                        FilterChip(
                            selected = selectedMethod == HuntingMethod.BLIND_DECOY,
                            onClick = { selectedMethod = HuntingMethod.BLIND_DECOY },
                            label = { Text("🏕 Засидка / Скрадок") },
                        )
                    }

                    Text(
                        text = "Главная дичь сезона:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    val topSpecies = remember {
                        listOf("hare_european", "pheasant", "fox_red", "partridge_grey", "quail", "mallard", "goose_whitefronted", "woodcock", "jackal", "chukar")
                            .map { GameSpeciesCatalog.byId(it) }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(topSpecies, key = { it.id }) { sp ->
                            val isSelected = selectedSpeciesId == sp.id
                            Card(
                                onClick = { selectedSpeciesId = sp.id },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sp.nameRu, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${sp.subGroup.titleRu} • ${sp.shotSizeRu}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step -= 1 },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Назад")
                    }
                }
                Button(
                    onClick = {
                        if (step < 2) {
                            step += 1
                        } else {
                            onComplete(
                                hunterName.trim(),
                                selectedRegionId,
                                selectedSpotId,
                                selectedSpeciesId,
                                selectedMethod,
                            )
                        }
                    },
                    modifier = Modifier.weight(1.5f),
                ) {
                    Text(if (step < 2) "Далее" else "В угодья! Ни пуха, ни пера")
                }
            }
        }
    }
}
