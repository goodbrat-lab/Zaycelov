package ru.zaycelov.app.ui.encyclopedia

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import okhttp3.OkHttpClient
import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.data.knowledge.OkhotminimumArticle
import ru.zaycelov.app.data.knowledge.OkhotminimumLibrary
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.domain.model.GameCategory
import ru.zaycelov.app.domain.model.GameSpeciesProfile

private enum class GuideSectionFilter {
    ALL_GAME,
    FUR_BEARING,
    GAME_BIRDS,
    OKHOTMINIMUM_LAW,
    LITERATURE_CLASSICS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameEncyclopediaScreen(
    language: AppLanguage,
    activeSpeciesId: String,
    okHttpClient: OkHttpClient? = null,
    onSelectSpeciesForMap: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEn = language == AppLanguage.EN
    var section by rememberSaveable { mutableStateOf(GuideSectionFilter.ALL_GAME) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var inspectedSpecies by remember { mutableStateOf<GameSpeciesProfile?>(null) }

    val q = searchQuery.trim().lowercase()

    val filteredSpecies = remember(section, q) {
        GameSpeciesCatalog.allSpecies.filter { sp ->
            val catOk = when (section) {
                GuideSectionFilter.ALL_GAME -> true
                GuideSectionFilter.FUR_BEARING -> sp.category == GameCategory.FUR_BEARING
                GuideSectionFilter.GAME_BIRDS -> sp.category == GameCategory.GAME_BIRDS
                else -> false
            }
            val qOk = q.isEmpty() ||
                sp.nameRu.lowercase().contains(q) ||
                sp.nameEn.lowercase().contains(q) ||
                sp.latinName.lowercase().contains(q) ||
                sp.subGroup.titleRu.lowercase().contains(q) ||
                sp.habitatAndWeatherRu.lowercase().contains(q)
            catOk && qOk
        }
    }

    val filteredArticles = remember(section, q) {
        val base = when (section) {
            GuideSectionFilter.OKHOTMINIMUM_LAW -> OkhotminimumLibrary.articles.filter { !it.isLiteratureChapter }
            GuideSectionFilter.LITERATURE_CLASSICS -> OkhotminimumLibrary.articles.filter { it.isLiteratureChapter }
            else -> emptyList()
        }
        if (q.isEmpty()) {
            base
        } else {
            base.filter {
                it.titleRu.lowercase().contains(q) ||
                    it.summaryRu.lowercase().contains(q) ||
                    it.contentRu.lowercase().contains(q)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (isEn) "Illustrated Hunter's Guide & Library" else "Иллюстрированный справочник и библиотека охотника",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    if (isEn) "Search game, tracks, law, literature…" else "Поиск зверя, птицы, следов, правил или книги…",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        // Single clean row of section chips (no nested TabRows!)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item {
                FilterChip(
                    selected = section == GuideSectionFilter.ALL_GAME,
                    onClick = { section = GuideSectionFilter.ALL_GAME },
                    label = { Text(if (isEn) "All Game (25)" else "Вся дичь (25)") },
                )
            }
            item {
                FilterChip(
                    selected = section == GuideSectionFilter.FUR_BEARING,
                    onClick = { section = GuideSectionFilter.FUR_BEARING },
                    label = { Text(if (isEn) "Fur-Bearers" else "Пушные звери") },
                )
            }
            item {
                FilterChip(
                    selected = section == GuideSectionFilter.GAME_BIRDS,
                    onClick = { section = GuideSectionFilter.GAME_BIRDS },
                    label = { Text(if (isEn) "Game Birds" else "Пернатая дичь") },
                )
            }
            item {
                FilterChip(
                    selected = section == GuideSectionFilter.OKHOTMINIMUM_LAW,
                    onClick = { section = GuideSectionFilter.OKHOTMINIMUM_LAW },
                    label = { Text(if (isEn) "Hunter's Law" else "Охотминимум РФ") },
                )
            }
            item {
                FilterChip(
                    selected = section == GuideSectionFilter.LITERATURE_CLASSICS,
                    onClick = { section = GuideSectionFilter.LITERATURE_CLASSICS },
                    label = { Text(if (isEn) "Classic Books" else "Книги и классики") },
                )
            }
        }

        val showingSpecies = section == GuideSectionFilter.ALL_GAME ||
            section == GuideSectionFilter.FUR_BEARING ||
            section == GuideSectionFilter.GAME_BIRDS

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showingSpecies) {
                items(filteredSpecies, key = { it.id }) { sp ->
                    val isSelectedTarget = sp.id == activeSpeciesId
                    SpeciesListCard(
                        species = sp,
                        isSelectedTarget = isSelectedTarget,
                        okHttpClient = okHttpClient,
                        isEn = isEn,
                        onClick = { inspectedSpecies = sp },
                    )
                }
            } else {
                items(filteredArticles, key = { it.id }) { art ->
                    ExpandableLibraryArticleCard(article = art)
                }
            }
        }
    }

    inspectedSpecies?.let { sp ->
        ModalBottomSheet(onDismissRequest = { inspectedSpecies = null }) {
            SpeciesArticleSheetContent(
                species = sp,
                isActive = sp.id == activeSpeciesId,
                okHttpClient = okHttpClient,
                onSelectForMap = {
                    inspectedSpecies = null
                    onSelectSpeciesForMap(sp.id)
                },
                onClose = { inspectedSpecies = null },
            )
        }
    }
}

@Composable
private fun SpeciesListCard(
    species: GameSpeciesProfile,
    isSelectedTarget: Boolean,
    okHttpClient: OkHttpClient?,
    isEn: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelectedTarget) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SpeciesVisualBox(
                species = species,
                okHttpClient = okHttpClient,
                modifier = Modifier.size(88.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (isEn) species.nameEn else species.nameRu,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isSelectedTarget) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = "${species.subGroup.titleRu} • ${species.latinName}",
                    style = MaterialTheme.typography.labelSmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = species.appearanceRu,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = species.shotSizeRu,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (species.redBookWarningRu != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFFFB74D),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Внимание: есть сходные краснокнижные виды",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFB74D),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Renders the cached real wildlife photograph if available, seamlessly backed by
 * our detailed anatomical multi-layer vector illustration offline!
 */
@Composable
fun SpeciesVisualBox(
    species: GameSpeciesProfile,
    okHttpClient: OkHttpClient?,
    modifier: Modifier = Modifier,
) {
    val photo by WildlifePhotoLoader.rememberSpeciesPhoto(species, okHttpClient)
    Box(modifier = modifier.clip(RoundedCornerShape(14.dp))) {
        DetailedSpeciesArtwork(
            species = species,
            modifier = Modifier.fillMaxSize(),
        )
        photo?.let { bmp ->
            Image(
                bitmap = bmp,
                contentDescription = species.nameRu,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun ExpandableLibraryArticleCard(article: OkhotminimumArticle) {
    var expanded by rememberSaveable(article.id) {
        mutableStateOf(article.id == "calendar_south" || article.id == "lit_formozov_tracks")
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (article.isLiteratureChapter) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ) {
                    Text(
                        text = article.badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = article.titleRu,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = article.summaryRu,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (expanded) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = article.contentRu,
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    text = "Нажмите, чтобы развернуть главу полностью ▾",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun SpeciesArticleSheetContent(
    species: GameSpeciesProfile,
    isActive: Boolean,
    okHttpClient: OkHttpClient?,
    onSelectForMap: () -> Unit,
    onClose: () -> Unit,
) {
    val literaryExcerpt = remember(species.id) {
        OkhotminimumLibrary.getLiteraryExcerptForSpecies(species.id)
    }
    val lookalikeComparison = remember(species.id) {
        OkhotminimumLibrary.getLookalikeComparisonForSpecies(species.id)
    }
    val photos by WildlifePhotoLoader.rememberSpeciesGallery(species, okHttpClient, maxPhotos = 3)
    var fullscreenPhotoIndex by remember { mutableStateOf<Int?>(null) }

    // Total gallery pages = real wildlife photos + 1 anatomical silhouette & track card
    val totalPages = photos.size + 1
    val pagerState = rememberPagerState(pageCount = { totalPages })

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(species.nameRu, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "${species.latinName} • ${species.category.titleRu} (${species.subGroup.titleRu})",
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = null)
            }
        }

        // Interactive swipeable multi-photo gallery (up to 3 real photos + anatomical/track slide) with tap-to-zoom!
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clip(RoundedCornerShape(16.dp)),
            ) { page ->
                if (page < photos.size) {
                    val item = photos[page]
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF101914))
                            .clickable { fullscreenPhotoIndex = page },
                    ) {
                        Image(
                            bitmap = item.bitmap,
                            contentDescription = item.captionRu,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                            color = Color.Black.copy(alpha = 0.62f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp),
                        ) {
                            Text(
                                text = "${page + 1}/${photos.size} • ${item.captionRu}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.62f),
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomIn,
                                contentDescription = "Увеличить",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(18.dp),
                            )
                        }
                    }
                } else {
                    // Dedicated offline anatomical silhouette + enlarged track diagram slide
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        DetailedSpeciesArtwork(
                            species = species,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp),
                        ) {
                            Text(
                                text = "Схематический профиль (офлайн-определитель)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            // Page indicator dots + swipe hint
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(totalPages) { idx ->
                    val selected = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (selected) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            ),
                    )
                }
                if (photos.isNotEmpty()) {
                    Text(
                        text = "  •  листайте фото или нажмите для увеличения",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Button(
            onClick = onSelectForMap,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (isActive) {
                    "✓ Уже выбрана целью на карте (перейти к расчёту)"
                } else {
                    "🎯 Выбрать целью охоты на карте"
                },
            )
        }

        species.redBookWarningRu?.let { warning ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF7F0000).copy(alpha = 0.94f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFFFFD54F))
                    Text(
                        warning,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        ArticleBlock(
            title = "Сроки охоты и рекомендуемый патрон (ЮФО / СКФО)",
            body = "Сроки: ${species.seasonSouthRu}\nБоеприпас: ${species.shotSizeRu}\nДиапазон высот: ${species.elevationMinM.toInt()}–${species.elevationMaxM.toInt()} м над ур. м.",
        )

        ArticleBlock("Внешний вид и полевые признаки", species.appearanceRu)

        // Dedicated visual identification comparison block ("How NOT to confuse with other species")
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "🔍 Как не спутать с другими видами",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    text = lookalikeComparison,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }

        // Enlarged track diagram alongside detailed tracking description!
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpeciesTrackDiagram(
                    silhouette = species.silhouette,
                    modifier = Modifier.size(92.dp),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "🐾 Следы, малик и приметы присутствия",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(species.tracksAndSignRu, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        ArticleBlock("Стации обитания и влияние погоды", species.habitatAndWeatherRu)
        ArticleBlock("Повадки и тактика охоты", species.huntingTacticsRu)

        // Literary Excerpt from Classical Hunting Monographs!
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "📖 Выдержка из охотоведческой литературы",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = literaryExcerpt,
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = "Источники: ${species.literatureRu}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    // Fullscreen pinch-to-zoom lightbox when user taps any wildlife photo!
    fullscreenPhotoIndex?.let { startIdx ->
        if (photos.isNotEmpty()) {
            FullscreenWildlifePhotoDialog(
                photos = photos,
                initialIndex = startIdx.coerceIn(0, photos.lastIndex),
                onDismiss = { fullscreenPhotoIndex = null },
            )
        }
    }
}

@Composable
private fun FullscreenWildlifePhotoDialog(
    photos: List<SpeciesPhotoItem>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { photos.size })
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { idx ->
                var scale by remember(idx) { mutableFloatStateOf(1f) }
                var offset by remember(idx) { mutableStateOf(Offset.Zero) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(idx) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = newScale
                                offset = if (newScale > 1f) {
                                    Offset(offset.x + pan.x, offset.y + pan.y)
                                } else {
                                    Offset.Zero
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = photos[idx].bitmap,
                        contentDescription = photos[idx].captionRu,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y,
                            ),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${pagerState.currentPage + 1}/${photos.size} • ${photos[pagerState.currentPage].captionRu}",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ArticleBlock(title: String, body: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
