package ru.zaycelov.app.ui.compass

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.ui.map.LocationHelper
import ru.zaycelov.app.ui.map.MapUiState
import ru.zaycelov.app.ui.map.formatWindSpeed
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class CompassTargetMode {
    CAR,
    HOTSPOT,
    LATEST_POI,
}

/**
 * Classic, realistic Suunto / Garmin Hunter's Compass with:
 * - Printed N/E/S/W (С/В/Ю/З) & 0°–330° degree bezel
 * - Classic two-tone diamond magnetic needle (Crimson North + Pearl White South)
 * - Clear outer-rim target marker (Car / Hotspot / POI) + human turn guidance ("Повернитесь на 18° вправо")
 * - Clear wind-from / scent-drift indicator and visual legend so every element is 100% intuitive.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompassScreen(
    mapUiState: MapUiState,
    language: AppLanguage,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isEn = language == AppLanguage.EN
    val refPoint = mapUiState.userLocation ?: mapUiState.liveCameraCenter
    val compass by rememberLiveCompassReading(refPoint.lat, refPoint.lon)
    val carWp = mapUiState.carParkingWaypoint
    val latestPoi = mapUiState.waypoints.firstOrNull { it.id != carWp?.id }

    var targetMode by rememberSaveable {
        mutableStateOf(if (carWp != null) CompassTargetMode.CAR else CompassTargetMode.HOTSPOT)
    }

    val hotspotTarget = mapUiState.activeProbabilityGrid?.hotspotCenter ?: mapUiState.selectedSpot.center

    val (targetPoint, targetLabel) = when (targetMode) {
        CompassTargetMode.CAR -> if (carWp != null) carWp.location to carWp.title else hotspotTarget to (if (isEn) "Hotspot #1" else "Точка #1")
        CompassTargetMode.LATEST_POI -> if (latestPoi != null) latestPoi.location to latestPoi.title else hotspotTarget to (if (isEn) "Hotspot #1" else "Точка #1")
        CompassTargetMode.HOTSPOT -> hotspotTarget to (if (isEn) "Hotspot #1" else "Точка прогноза #1")
    }

    val bearingToTarget = refPoint.bearingDegreesTo(targetPoint)
    val weather = mapUiState.activeWeather
    val windZone = weather?.let { evaluateWindApproachZone(compass.azimuthDeg, it.windDirectionDeg) } ?: 1

    val compassDirs = if (isEn) {
        arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    } else {
        arrayOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")
    }
    val headingInt = compass.azimuthDeg.roundToInt() % 360
    val headingDir = compassDirs[((compass.azimuthDeg / 45.0).roundToInt()) % 8]

    // Signed turn angle [-180..+180] from current heading to target
    val rawDiff = ((bearingToTarget - compass.azimuthDeg) % 360.0 + 540.0) % 360.0 - 180.0
    val turnInstruction = when {
        abs(rawDiff) <= 8.0 -> if (isEn) "✓ Straight ahead!" else "✓ Идите прямо перед собой!"
        rawDiff > 0 -> if (isEn) "Turn ${rawDiff.roundToInt()}° RIGHT ↻" else "Повернитесь на ${rawDiff.roundToInt()}° ВПРАВО ↻"
        else -> if (isEn) "Turn ${abs(rawDiff).roundToInt()}° LEFT ↺" else "Повернитесь на ${abs(rawDiff).roundToInt()}° ВЛЕВО ↺"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = if (isEn) "Hunter's Tactical Compass" else "Охотничий компас",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (isEn) "Point top of phone forward along your walk" else "Направьте верх телефона вперёд по ходу движения",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onClose != null) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = null)
                }
            }
        }

        // Digital Heading Readout Box (Top Sighting Window)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF1A251E),
            tonalElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "▲",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFFF5252),
                )
                Text(
                    text = "$headingInt° $headingDir",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = if (isEn) "YOUR HEADING" else "ВАШ КУРС",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB0BEC5),
                )
            }
        }

        // Realistic Classic Compass Dial
        Box(
            modifier = Modifier.size(300.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = size.minDimension * 0.45f
                val bezelR = outerR * 0.92f

                // Metallic outer housing + dark emerald dial face
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF26352B), Color(0xFF111914)),
                        center = Offset(cx, cy),
                        radius = outerR,
                    ),
                    radius = outerR,
                )
                drawCircle(
                    color = Color(0xFF546E7A),
                    radius = outerR,
                    style = Stroke(width = 6f),
                )
                drawCircle(
                    color = Color(0xFF37474F),
                    radius = bezelR,
                    style = Stroke(width = 2f),
                )

                // Rotate the compass card opposite to device heading so True North stays pointed at True North!
                rotate(degrees = -compass.azimuthDeg, pivot = Offset(cx, cy)) {
                    // 1. Subtle Wind Scent Cone (shows where wind blows FROM -> TO)
                    weather?.let { w ->
                        val windToDeg = ((w.windDirectionDeg + 180.0) % 360.0).toFloat()
                        val windFromDeg = w.windDirectionDeg.toFloat()
                        // Scent drift cone (amber translucent fan going downwind)
                        drawArc(
                            color = Color(0x28FFD54F),
                            startAngle = windToDeg - 90f - 22f,
                            sweepAngle = 44f,
                            useCenter = true,
                            topLeft = Offset(cx - bezelR * 0.72f, cy - bezelR * 0.72f),
                            size = androidx.compose.ui.geometry.Size(bezelR * 1.44f, bezelR * 1.44f),
                        )
                        // Wind-FROM arrow on outer rim (amber chevron blowing inward)
                        val fromRad = Math.toRadians(windFromDeg.toDouble())
                        val wxOut = cx + sin(fromRad).toFloat() * (bezelR * 0.74f)
                        val wyOut = cy - cos(fromRad).toFloat() * (bezelR * 0.74f)
                        val wxIn = cx + sin(fromRad).toFloat() * (bezelR * 0.44f)
                        val wyIn = cy - cos(fromRad).toFloat() * (bezelR * 0.44f)
                        drawLine(
                            color = Color(0xFFFFCA28),
                            start = Offset(wxOut, wyOut),
                            end = Offset(wxIn, wyIn),
                            strokeWidth = 5f,
                            cap = StrokeCap.Round,
                        )
                        drawCircle(Color(0xFFFFCA28), radius = 6.5f, center = Offset(wxOut, wyOut))
                    }

                    // 2. Degree Ticks (every 5°, 15°, 30°, 90°)
                    for (deg in 0 until 360 step 5) {
                        val rad = Math.toRadians(deg.toDouble())
                        val isCardinal = deg % 90 == 0
                        val is30 = deg % 30 == 0
                        val tickIn = when {
                            isCardinal -> bezelR * 0.80f
                            is30 -> bezelR * 0.84f
                            deg % 15 == 0 -> bezelR * 0.88f
                            else -> bezelR * 0.92f
                        }
                        val tickColor = when {
                            deg == 0 -> Color(0xFFFF3D00)
                            isCardinal -> Color.White
                            is30 -> Color(0xFFCFD8DC)
                            else -> Color(0xFF607D8B)
                        }
                        drawLine(
                            color = tickColor,
                            start = Offset(cx + sin(rad).toFloat() * tickIn, cy - cos(rad).toFloat() * tickIn),
                            end = Offset(cx + sin(rad).toFloat() * (bezelR * 0.98f), cy - cos(rad).toFloat() * (bezelR * 0.98f)),
                            strokeWidth = when {
                                isCardinal -> 4.5f
                                is30 -> 2.6f
                                else -> 1.3f
                            },
                        )
                    }

                    // 3. Cardinal Letters (С, В, Ю, З) & Degree Numbers via nativeCanvas
                    val native = drawContext.canvas.nativeCanvas
                    val cardinalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textSize = outerR * 0.17f
                    }
                    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                        color = android.graphics.Color.parseColor("#90A4AE")
                        textSize = outerR * 0.095f
                    }

                    val cardinals = if (isEn) {
                        listOf(0 to "N", 90 to "E", 180 to "S", 270 to "W")
                    } else {
                        listOf(0 to "С", 90 to "В", 180 to "Ю", 270 to "З")
                    }
                    for ((deg, lbl) in cardinals) {
                        val rad = Math.toRadians(deg.toDouble())
                        val tx = cx + sin(rad).toFloat() * (bezelR * 0.65f)
                        val ty = cy - cos(rad).toFloat() * (bezelR * 0.65f)
                        cardinalPaint.color = if (deg == 0) {
                            android.graphics.Color.parseColor("#FF3D00")
                        } else {
                            android.graphics.Color.WHITE
                        }
                        native.save()
                        native.rotate(compass.azimuthDeg, tx, ty)
                        native.drawText(lbl, tx, ty + cardinalPaint.textSize * 0.36f, cardinalPaint)
                        native.restore()
                    }

                    val interLabels = if (isEn) {
                        listOf(45 to "NE", 135 to "SE", 225 to "SW", 315 to "NW")
                    } else {
                        listOf(45 to "СВ", 135 to "ЮВ", 225 to "ЮЗ", 315 to "СЗ")
                    }
                    for ((deg, lbl) in interLabels) {
                        val rad = Math.toRadians(deg.toDouble())
                        val tx = cx + sin(rad).toFloat() * (bezelR * 0.67f)
                        val ty = cy - cos(rad).toFloat() * (bezelR * 0.67f)
                        native.save()
                        native.rotate(compass.azimuthDeg, tx, ty)
                        native.drawText(lbl, tx, ty + subPaint.textSize * 0.36f, subPaint)
                        native.restore()
                    }

                    // 4. Classic 3D Diamond Compass Needle (Red = North, White = South)
                    val needleLen = bezelR * 0.50f
                    val needleHalfW = bezelR * 0.095f

                    val northLeft = Path().apply {
                        moveTo(cx, cy - needleLen)
                        lineTo(cx - needleHalfW, cy)
                        lineTo(cx, cy)
                        close()
                    }
                    val northRight = Path().apply {
                        moveTo(cx, cy - needleLen)
                        lineTo(cx + needleHalfW, cy)
                        lineTo(cx, cy)
                        close()
                    }
                    val southLeft = Path().apply {
                        moveTo(cx, cy + needleLen)
                        lineTo(cx - needleHalfW, cy)
                        lineTo(cx, cy)
                        close()
                    }
                    val southRight = Path().apply {
                        moveTo(cx, cy + needleLen)
                        lineTo(cx + needleHalfW, cy)
                        lineTo(cx, cy)
                        close()
                    }
                    drawPath(northLeft, Color(0xFFFF3D00))
                    drawPath(northRight, Color(0xFFD50000))
                    drawPath(southLeft, Color(0xFFECEFF1))
                    drawPath(southRight, Color(0xFFB0BEC5))

                    // 5. Target Bearing Rim Pointer (Cyan-Blue external triangle on bezel rim)
                    val tRad = Math.toRadians(bearingToTarget)
                    val tipX = cx + sin(tRad).toFloat() * (outerR * 0.90f)
                    val tipY = cy - cos(tRad).toFloat() * (outerR * 0.90f)
                    val leftRad = Math.toRadians(bearingToTarget - 6.0)
                    val rightRad = Math.toRadians(bearingToTarget + 6.0)
                    val baseR = outerR * 1.03f
                    val targetBug = Path().apply {
                        moveTo(tipX, tipY)
                        lineTo(cx + sin(leftRad).toFloat() * baseR, cy - cos(leftRad).toFloat() * baseR)
                        lineTo(cx + sin(rightRad).toFloat() * baseR, cy - cos(rightRad).toFloat() * baseR)
                        close()
                    }
                    drawPath(targetBug, Color(0xFF00E5FF))
                }

                // Center brass/steel pivot pin
                drawCircle(Color(0xFF263238), radius = outerR * 0.08f, center = Offset(cx, cy))
                drawCircle(Color(0xFFFFD54F), radius = outerR * 0.045f, center = Offset(cx, cy))

                // Fixed top lubber triangle (direction hunter is facing)
                val lubber = Path().apply {
                    moveTo(cx, cy - outerR + 12f)
                    lineTo(cx - 10f, cy - outerR - 6f)
                    lineTo(cx + 10f, cy - outerR - 6f)
                    close()
                }
                drawPath(lubber, Color.White)
            }
        }

        // Clear Visual Legend (so every color on the dial is 100% self-explanatory)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompassLegendDot(Color(0xFFFF3D00), if (isEn) "North (N)" else "Север (С)")
            CompassLegendDot(Color(0xFF00E5FF), if (isEn) "Target" else "К цели / Авто")
            CompassLegendDot(Color(0xFFFFCA28), if (isEn) "Wind" else "Откуда ветер")
        }

        // Target Selector + Turn Guidance Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = targetMode == CompassTargetMode.CAR,
                        enabled = carWp != null,
                        onClick = { targetMode = CompassTargetMode.CAR },
                        label = { Text(if (isEn) "🚗 Car" else "🚗 К машине") },
                    )
                    FilterChip(
                        selected = targetMode == CompassTargetMode.HOTSPOT,
                        onClick = { targetMode = CompassTargetMode.HOTSPOT },
                        label = { Text(if (isEn) "🎯 Hotspot #1" else "🎯 Точка #1") },
                    )
                    FilterChip(
                        selected = targetMode == CompassTargetMode.LATEST_POI,
                        enabled = latestPoi != null,
                        onClick = { targetMode = CompassTargetMode.LATEST_POI },
                        label = { Text(if (isEn) "📍 Latest Pin" else "📍 Крайняя метка") },
                    )
                }

                Text(
                    text = "${if (isEn) "Target:" else "Выбрана цель:"} $targetLabel (${LocationHelper.formatDistanceAndBearing(refPoint, targetPoint, language)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = turnInstruction,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF00E5FF),
                )
            }
        }

        // Wind & Scent approach banner
        weather?.let { w ->
            val (windBg, windText) = when (windZone) {
                0 -> Color(0xFF1B5E20) to if (isEn) {
                    "✓ INTO WIND (${formatWindSpeed(w.windSpeedMs, mapUiState.userSettings.windUnit, language)} from ${w.windCompassEn()}) — your scent blows behind you"
                } else {
                    "✓ ИДЁТЕ ПРОТИВ ВЕТРА (${formatWindSpeed(w.windSpeedMs, mapUiState.userSettings.windUnit, language)}, ${w.windCompassRu()}) — запах уходит за спину"
                }
                1 -> Color(0xFF5C3D00) to if (isEn) {
                    "◐ CROSSWIND (${formatWindSpeed(w.windSpeedMs, mapUiState.userSettings.windUnit, language)} from ${w.windCompassEn()}) — good quartering angle"
                } else {
                    "◐ БОКОВОЙ ВЕТЕР (${formatWindSpeed(w.windSpeedMs, mapUiState.userSettings.windUnit, language)}, ${w.windCompassRu()}) — удобный заход вполветра"
                }
                else -> Color(0xFF7F0000) to if (isEn) {
                    "⚠ WIND AT YOUR BACK — scent & noise carry straight onto game ahead!"
                } else {
                    "⚠ ВЕТЕР В СПИНУ — ваш запах и шаги сносит прямо вперёд на дичь!"
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = windBg,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = windText,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (compass.needsCalibration) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF5C3D00),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFFFFD54F))
                    Text(
                        text = if (isEn) {
                            "Magnetic interference (gun barrel / vehicle). Move phone in figure-8 to calibrate."
                        } else {
                            "Магнитная помеха рядом (ружьё / кузов авто). Плавным движением опишите телефоном «восьмёрку»."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun CompassLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
