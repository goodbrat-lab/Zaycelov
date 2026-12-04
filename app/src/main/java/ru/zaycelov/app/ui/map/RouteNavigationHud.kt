package ru.zaycelov.app.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.zaycelov.app.domain.logic.NavigationRouteState
import ru.zaycelov.app.domain.logic.RouteNavigationEngine

@Composable
fun RouteBuilderBar(
    routeState: NavigationRouteState,
    onAddCrosshairPoint: () -> Unit,
    onBuildAutoLoop: () -> Unit,
    onStartNavigation: () -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0E2419).copy(alpha = 0.95f),
        tonalElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🧭 Построение маршрута (нажимайте на карту)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF80DEEA),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (routeState.waypoints.isEmpty()) {
                            "Тапните по карте, нажмите «+ Точка (⊕)» или «Авто-обход»"
                        } else {
                            "Точек: ${routeState.waypoints.size} • Длина: ${RouteNavigationEngine.formatDistanceRu(routeState.totalRemainingM)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE0F2F1),
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onAddCrosshairPoint,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("+ Точка", style = MaterialTheme.typography.labelSmall)
                }

                FilledTonalButton(
                    onClick = onBuildAutoLoop,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Авто-обход", style = MaterialTheme.typography.labelSmall)
                }

                if (routeState.waypoints.isNotEmpty()) {
                    IconButton(onClick = onUndo, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Отменить", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Очистить", tint = Color(0xFFFFAB91), modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(Modifier.weight(1f))

                Button(
                    onClick = onStartNavigation,
                    enabled = routeState.waypoints.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853)),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.Black)
                    Spacer(Modifier.width(3.dp))
                    Text("Старт", style = MaterialTheme.typography.labelMedium, color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ActiveRouteNavigationHud(
    routeState: NavigationRouteState,
    onToggleVoice: () -> Unit,
    onSkipNext: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeWp = routeState.activeWaypoint
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0A2619).copy(alpha = 0.96f),
        tonalElevation = 8.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFF6D00),
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Navigation,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.padding(10.dp),
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${routeState.relativeTurnRu} • ${RouteNavigationEngine.formatDistanceRu(routeState.distanceToNextM)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Цель ${routeState.currentTargetIndex + 1}/${routeState.waypoints.size}: ${activeWp?.label ?: "Финиш"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF80DEEA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Осталось: ${RouteNavigationEngine.formatDistanceRu(routeState.totalRemainingM)} • ~${routeState.etaMinutes} мин хода",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB9F6CA),
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleVoice, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (routeState.voiceEnabled) {
                            Icons.AutoMirrored.Filled.VolumeUp
                        } else {
                            Icons.AutoMirrored.Filled.VolumeOff
                        },
                        contentDescription = "Голосовой помощник",
                        tint = if (routeState.voiceEnabled) Color(0xFF69F0AE) else Color.Gray,
                    )
                }
                IconButton(onClick = onSkipNext, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Следующая точка",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onStop, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Остановить маршрут",
                        tint = Color(0xFFFF5252),
                    )
                }
            }
        }
    }
}
