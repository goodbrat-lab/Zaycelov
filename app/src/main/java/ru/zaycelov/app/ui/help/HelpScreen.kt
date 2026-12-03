package ru.zaycelov.app.ui.help

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.zaycelov.app.data.local.AppLanguage

/**
 * Comprehensive in-app manual explaining map symbology, isolines, UI controls,
 * step-by-step field workflow, and European hare bedding rules.
 */
@Composable
fun HelpScreen(
    language: AppLanguage,
    modifier: Modifier = Modifier,
) {
    val isEn = language == AppLanguage.EN

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = if (isEn) "Field Guide & Map Legend" else "Инструкция и обозначения",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = if (isEn) {
                "Complete reference for reading the probability map, isolines, GPS navigation, and hare bedding heuristics."
            } else {
                "Подробное описание всех обозначений на карте, кнопок управления, работы в офлайне и правил прогноза лёжки зайца-русака."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // 1. Heatmap Color Scale
        HelpSectionCard(
            title = if (isEn) "1. Probability Heatmap Scale (0–100%)" else "1. Цветовая шкала вероятности лёжки",
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF2E7D32),
                                Color(0xFF7CB342),
                                Color(0xFFFDD835),
                                Color(0xFFFB8C00),
                                Color(0xFFF4511E),
                                Color(0xFFD32F2F),
                            ),
                        ),
                    ),
            )
            Spacer(modifier = Modifier.height(8.dp))
            ColorLegendRow(
                color = Color(0xFFD32F2F),
                title = if (isEn) "80–100% — Priority hotspot" else "80–100% (красный) — Приоритетная зона",
                desc = if (isEn) {
                    "Optimal combination of micro-relief, wind shelter, and cover. Check first."
                } else {
                    "Наилучшее сочетание рельефа, затишья и типа угодий. Проверять в первую очередь."
                },
            )
            ColorLegendRow(
                color = Color(0xFFFB8C00),
                title = if (isEn) "56–79% — High / elevated chance" else "56–79% (оранжевый) — Высокая вероятность",
                desc = if (isEn) {
                    "Sheltered slopes, weathered plowed soil 80–150 m from tree lines, dry knolls in rain."
                } else {
                    "Подветренные склоны, старая пахота в 80–150 м от посадки, сухие бугры в сырую погоду."
                },
            )
            ColorLegendRow(
                color = Color(0xFFFDD835),
                title = if (isEn) "44–55% — Moderate chance" else "44–55% (жёлтый) — Средняя вероятность",
                desc = if (isEn) {
                    "Transitional borders and mild relief features."
                } else {
                    "Переходные участки, пологие склоны и границы смежных полей."
                },
            )
            ColorLegendRow(
                color = Color(0xFF2E7D32),
                title = if (isEn) "0–43% — Low chance" else "0–43% (зелёный) — Низкая вероятность",
                desc = if (isEn) {
                    "Exposed centers of winter crops/stubble, windward slopes, or wet gullies in rain."
                } else {
                    "Открытый центр озими и стерни (кормовые поля), наветренные склоны, сырые низины в дождь."
                },
            )
        }

        // 2. Map Lines & Markers
        HelpSectionCard(
            title = if (isEn) "2. Map Lines, Isolines & Markers" else "2. Линии, изолинии и маркеры на карте",
        ) {
            LineLegendRow(
                color = Color(0xFFFF3D00),
                dashed = false,
                strokeWidth = 7f,
                title = if (isEn) "Red isoline (80%)" else "Красная изолиния (80%)",
                desc = if (isEn) "Core zone of highest predicted bedding probability." else "Контур ядра максимальной вероятности лёжки.",
            )
            LineLegendRow(
                color = Color(0xFFFFB300),
                dashed = false,
                strokeWidth = 5f,
                title = if (isEn) "Amber isoline (65%) & Yellow (50%)" else "Янтарная (65%) и жёлтая (50%) изолинии",
                desc = if (isEn) "Equal-probability contour boundaries around prospective zones." else "Линии равной вероятности, очерчивающие перспективные участки.",
            )
            LineLegendRow(
                color = Color(0xFFFFB300),
                dashed = false,
                strokeWidth = 8f,
                title = if (isEn) "Gold polygon border" else "Золотая рамка контура",
                desc = if (isEn) "Boundary of the selected OOU or custom hunting ground." else "Граница выбранного ООУ или нарисованного вами участка «Моё угодье».",
            )
            LineLegendRow(
                color = Color(0xFF2E7D32),
                dashed = true,
                strokeWidth = 7f,
                title = if (isEn) "Dark-green dashed line" else "Тёмно-зелёный пунктир",
                desc = if (isEn) "Reference windbreak shelterbelt lines used in 80–150 m edge scoring." else "Ориентировочные линии лесополос, от которых рассчитывается полоса 80–150 м.",
            )
            MarkerLegendRow(
                fillColor = Color(0xFFFF1744),
                strokeColor = Color.White,
                haloColor = null,
                title = if (isEn) "Red dot with white border" else "Красная точка с белой обводкой",
                desc = if (isEn) "Calculated peak hotspot — highest probability cell in the ground." else "Расчётный пик — точка с максимальной вероятностью лёжки в выбранный час.",
            )
            MarkerLegendRow(
                fillColor = Color(0xFF0288D1),
                strokeColor = Color.White,
                haloColor = Color(0x4429B6F6),
                title = if (isEn) "Blue dot with halo" else "Синяя точка с голубым ореолом",
                desc = if (isEn) "Your current GPS location (updated on demand when you tap My Location)." else "Ваше текущее GPS-местоположение (обновляется по нажатию кнопки прицела).",
            )
            LineLegendRow(
                color = Color(0xFF29B6F6),
                dashed = true,
                strokeWidth = 6f,
                title = if (isEn) "Light-blue dashed line" else "Голубой пунктир",
                desc = if (isEn) "Direct bearing line from your GPS position to the bedding hotspot (up to 35 km)." else "Линия прямого азимута от вас до точки лёжки (отображается в радиусе до 35 км).",
            )
            LineLegendRow(
                color = Color(0xFF00E5FF),
                dashed = true,
                strokeWidth = 6f,
                title = if (isEn) "Cyan dashed line & dots" else "Бирюзовый пунктир и точки",
                desc = if (isEn) "Draft polygon vertices while drawing a new hunting ground via long-press." else "Черновик полигона при ручном нанесении нового участка долгим нажатием.",
            )
            ColorLegendRow(
                color = Color(0xFFFF1744),
                title = if (isEn) "Red zone — Hunting Prohibited (OOPT / 200 m housing)" else "Красная зона — Охота и стрельба запрещены",
                desc = if (isEn) {
                    "Sanctuaries, nature reserves, military ranges, and 200 m residential safety buffer (Clause 72.1). Bedding probability is forced to 0%."
                } else {
                    "Заповедники, госзаказники, ЗООР, полигоны и 200-метровый буфер вокруг жилья (п. 72.1 Правил охоты РФ). Вероятность внутри них всегда обнулена (0%)."
                },
            )
            ColorLegendRow(
                color = Color(0xFFFFD600),
                title = if (isEn) "Yellow zone — Leased hunting ground" else "Жёлтая зона — Закреплённое охотхозяйство",
                desc = if (isEn) "Private or society hunting ground requiring a separate permit." else "Территория закреплённого хозяйства (СКОООР, ККОООР и др.) — нужна отдельная путёвка.",
            )
            ColorLegendRow(
                color = Color(0xFF00E676),
                title = if (isEn) "Green zone — Permitted Public Ground (ODOU)" else "Зелёная зона — Общедоступные угодья (ОДОУ)",
                desc = if (isEn) "Imported public hunting boundaries where hunting is allowed with an ODOU permit." else "Импортированные контуры общедоступных охотугодий.",
            )
        }

        // 3. Controls & Buttons
        HelpSectionCard(
            title = if (isEn) "3. App Controls & Buttons" else "3. Кнопки и элементы управления",
        ) {
            IconGuideRow(
                icon = Icons.Default.AddLocationAlt,
                title = if (isEn) "Draw Polygon" else "Новый полигон",
                desc = if (isEn) {
                    "Long-press anywhere on the map to place vertices (3+ points), then tap Close, pick land cover type, and save as My Ground."
                } else {
                    "Долгое нажатие на карте ставит вершину полигона (от 3 точек). Нажмите «Замкнуть», укажите тип угодий — программа сразу загрузит DEM и погоду."
                },
            )
            IconGuideRow(
                icon = Icons.Default.MyLocation,
                title = if (isEn) "My Location (GPS)" else "Моя геопозиция (прицел)",
                desc = if (isEn) {
                    "Acquires a foreground GPS fix, places your blue marker, and shows exact distance & compass bearing to the hotspot."
                } else {
                    "Определяет ваше местоположение по GPS (только по нажатию, без фонового трекинга), ставит синюю метку и показывает дистанцию + азимут до точки лёжки."
                },
            )
            IconGuideRow(
                icon = Icons.Default.Terrain,
                title = if (isEn) "Basemap Switch (OSM / Topo)" else "Подложка карты (OSM / Топорельеф)",
                desc = if (isEn) {
                    "Switches between OpenStreetMap standard view and OpenTopoMap with elevation contours."
                } else {
                    "Переключает базовую карту между OpenStreetMap (дороги, поля, посадки) и OpenTopoMap (рельеф и горизонтали высот)."
                },
            )
            IconGuideRow(
                icon = Icons.Default.Layers,
                title = if (isEn) "Layer Mode" else "Режим слоя вероятности",
                desc = if (isEn) {
                    "Cycles between Heatmap + Isolines, Heatmap only, and Isolines only."
                } else {
                    "По кругу переключает отображение: «Тепловая + изолинии» → «Только тепловая» → «Только изолинии»."
                },
            )
            IconGuideRow(
                icon = Icons.Default.Security,
                title = if (isEn) "Boundary Control (No-Go Guard)" else "Контроль границ («Анти-штраф»)",
                desc = if (isEn) {
                    "Shows auto-loaded OOPT/200 m housing zones, lets you import KML/KMZ/GeoJSON regional boundaries, and alerts you via GPS if approaching a prohibited zone."
                } else {
                    "Показывает запретные зоны ООПТ и 200 м буфер жилья, позволяет импортировать границы ОДОУ/хозяйств из KML/KMZ/GeoJSON и предупреждает по GPS при приближении к запретной зоне."
                },
            )
            IconGuideRow(
                icon = Icons.Default.Refresh,
                title = if (isEn) "Refresh Forecast" else "Обновить прогноз",
                desc = if (isEn) {
                    "Fetches fresh 48h Open-Meteo weather. Offline, shows cached data with staleness banner."
                } else {
                    "Принудительно запрашивает свежий прогноз на 48 ч. Без интернета показывает кеш с пометкой «Данные устарели (N ч назад)»."
                },
            )
            IconGuideRow(
                icon = Icons.Default.Navigation,
                title = if (isEn) "Route" else "Маршрут",
                desc = if (isEn) {
                    "Opens the hotspot coordinates directly in your phone's navigator (Yandex, 2GIS, OsmAnd, Google Maps)."
                } else {
                    "Передаёт координаты пика вероятности в установленный на смартфоне навигатор (Яндекс Навигатор / Карты, 2ГИС, OsmAnd и др.)."
                },
            )
            IconGuideRow(
                icon = Icons.AutoMirrored.Filled.CompareArrows,
                title = if (isEn) "Compare Mode" else "Режим «Сравнить»",
                desc = if (isEn) {
                    "Compare two forecast hours (Slice A vs Slice B) side by side and toggle the map layer in 1 tap."
                } else {
                    "Показывает два временных среза (Срез А и Срез Б) рядом и позволяет переключать карту между ними одним нажатием."
                },
            )
            IconGuideRow(
                icon = Icons.Default.BookmarkAdd,
                title = if (isEn) "Save Scenario" else "Сохранить в сценарии",
                desc = if (isEn) {
                    "Saves the current ground, forecast hour, weather, and explanation into the Scenarios tab."
                } else {
                    "Сохраняет текущее угодье, час прогноза, погоду и расчёт во вкладку «Сценарии» для быстрого возврата в поле."
                },
            )
        }

        // 4. Step-by-Step Field Workflow
        HelpSectionCard(
            title = if (isEn) "4. Step-by-Step Field Workflow" else "4. Пошаговая инструкция работы в поле",
        ) {
            StepBullet(
                num = "1",
                text = if (isEn) {
                    "Tap the top ground selector bar to choose any of the 33 Stavropol Krai or 6 Krasnodar Krai public grounds (search by district), or draw your own polygon via long-press."
                } else {
                    "Нажмите на верхнюю плашку с названием угодья, чтобы выбрать любой из 33 ООУ Ставрополья или 6 ООУ Кубани (доступен поиск по району), либо нарисуйте свой полигон долгим нажатием на карте."
                },
            )
            StepBullet(
                num = "2",
                text = if (isEn) {
                    "Move the 0–48 h time slider to your planned hunting window (08:00–16:00 daytime bedding hours give the highest confidence). DEM relief is cached locally and recalculates instantly."
                } else {
                    "Передвиньте слайдер 0–48 ч на время выхода (максимальная точность в дневные часы днёвки 08:00–16:00). Рельеф DEM кешируется, поэтому пересчёт идёт мгновенно без трафика."
                },
            )
            StepBullet(
                num = "3",
                text = if (isEn) {
                    "Tap the bottom confidence card to expand the tactical stalking advice (wind approach angle & flush distance)."
                } else {
                    "Нажмите на нижнюю карточку «Вероятность дневной лёжки», чтобы раскрыть тактический совет подхода с учётом ветра и погоды."
                },
            )
            StepBullet(
                num = "4",
                text = if (isEn) {
                    "Before heading into areas without cell signal, open your target hunting grounds while online — both DEM and the 48-hour forecast are stored automatically for offline use."
                } else {
                    "Перед выездом в угодья без сотовой связи откройте нужные участки дома — рельеф и 48-часовой прогноз сохранятся в офлайн-кеш автоматически."
                },
            )
        }

        // 5. Hare Bedding Rules Summary
        HelpSectionCard(
            title = if (isEn) "5. Hare Bedding Rules (Knowledge Base)" else "5. Как программа считает лёжку русака",
        ) {
            Text(
                text = if (isEn) {
                    "• Dry & warm: hares seek cool shaded lowlands, gullies, and northern slopes.\n" +
                        "• Rain & damp: hares leave soggy gullies and sticky soil for dry knolls, upper slopes, shelterbelt edges, and tall weeds.\n" +
                        "• Strong wind: hares bed on leeward slopes, in ditches, and behind windbreaks, always facing into the wind.\n" +
                        "• Frost & snow: hares seek deep thermal cover in ravines, canals, overgrown ditches, and dense weeds.\n" +
                        "• Habitat tactics: old weathered plowed soil 80–150 m from a shelterbelt is top bedding; winter crops & stubble are night feeding fields. All weights are editable in Settings."
                } else {
                    "• Сухо и тепло: русак предпочитает тенистые балки, лощины и низины с прохладой.\n" +
                        "• Дождь и сырость: уходит из подтопляемых низин и липкой пахоты на сухие бугры, верхние склоны, кромки лесополос и в густой бурьян.\n" +
                        "• Сильный ветер: ищет затишье на подветренных склонах балок, за буграми и у лесополос; всегда ложится головой против ветра.\n" +
                        "• Мороз и снег: прячется в канавах, дренажах, балках с бурьяном, у дамб и каналов.\n" +
                        "• Типы угодий: протряхшая старая пахота в 80–150 м от посадки — лучшая лёжка по чернотропу; озимь и стерня — кормовые поля жировки. Веса всех правил можно подстроить во вкладке «Настройки»."
                },
                style = MaterialTheme.typography.bodySmall,
                lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun HelpSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f))
            content()
        }
    }
}

@Composable
private fun ColorLegendRow(
    color: Color,
    title: String,
    desc: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 3.dp)
                .size(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(text = desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LineLegendRow(
    color: Color,
    dashed: Boolean,
    strokeWidth: Float,
    title: String,
    desc: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(
            modifier = Modifier
                .padding(top = 7.dp)
                .width(28.dp)
                .height(10.dp),
        ) {
            val y = size.height / 2f
            drawLine(
                color = color,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = strokeWidth,
                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f) else null,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(text = desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MarkerLegendRow(
    fillColor: Color,
    strokeColor: Color,
    haloColor: Color?,
    title: String,
    desc: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (haloColor != null) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(haloColor),
                )
            }
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(fillColor)
                    .border(2.dp, strokeColor, CircleShape),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(text = desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun IconGuideRow(
    icon: ImageVector,
    title: String,
    desc: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(text = desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StepBullet(
    num: String,
    text: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = num,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
    }
}
