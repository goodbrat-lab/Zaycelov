package ru.zaycelov.app.ui.encyclopedia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import ru.zaycelov.app.domain.model.GameSpeciesProfile
import ru.zaycelov.app.domain.model.SilhouetteKind

/**
 * Detailed multi-layered anatomical field-guide artwork for all 25 hunting species
 * (used whenever offline before photo cache warms up, and as crisp species emblems),
 * PLUS an authentic field track / footprint diagram (`SpeciesTrackDiagram`) for snow & mud reading.
 */
@Composable
fun DetailedSpeciesArtwork(
    species: GameSpeciesProfile,
    modifier: Modifier = Modifier,
) {
    val coat = Color(species.accentHex)
    val shade = Color(species.secondaryHex)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF233329), Color(0xFF152019), Color(0xFF2B261D)),
                ),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val w = size.width
            val h = size.height

            // Subtle horizon hills & steppe grass tufts
            val hill = Path().apply {
                moveTo(0f, h * 0.80f)
                quadraticTo(w * 0.35f, h * 0.70f, w * 0.70f, h * 0.78f)
                quadraticTo(w * 0.88f, h * 0.82f, w, h * 0.76f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(hill, Color(0xFF1B281E))

            when (species.silhouette) {
                SilhouetteKind.HARE -> drawDetailedHare(w, h, coat, shade, isWhiteMountain = species.id == "hare_mountain")
                SilhouetteKind.CANID -> drawDetailedCanid(w, h, coat, shade, isFox = species.id.startsWith("fox"))
                SilhouetteKind.MUSTELID -> drawDetailedMustelid(w, h, coat, shade, species.id)
                SilhouetteKind.RODENT -> drawDetailedRodent(w, h, coat, shade, isBeaver = species.id.contains("beaver"))
                SilhouetteKind.PHEASANT_GALLIFORM -> drawDetailedGalliform(w, h, coat, shade, species.id)
                SilhouetteKind.DUCK_GOOSE -> drawDetailedWaterfowl(w, h, coat, shade, species.id)
                SilhouetteKind.WOODCOCK_WADER -> drawDetailedWoodcock(w, h, coat, shade)
                SilhouetteKind.DOVE_PIGEON -> drawDetailedPigeon(w, h, coat, shade)
            }
        }
    }
}

private fun DrawScope.drawDetailedHare(w: Float, h: Float, coat: Color, shade: Color, isWhiteMountain: Boolean) {
    val belly = Color(0xFFF5F0E6)
    val mainCoat = if (isWhiteMountain) Color(0xFFECEFF1) else coat
    // Hind haunch & arched back
    val body = Path().apply {
        moveTo(w * 0.18f, h * 0.72f)
        cubicTo(w * 0.12f, h * 0.50f, w * 0.26f, h * 0.38f, w * 0.48f, h * 0.42f)
        cubicTo(w * 0.60f, h * 0.44f, w * 0.68f, h * 0.40f, w * 0.72f, h * 0.36f)
        cubicTo(w * 0.76f, h * 0.50f, w * 0.68f, h * 0.66f, w * 0.58f, h * 0.72f)
        close()
    }
    drawPath(body, mainCoat)
    // Belly highlight
    drawOval(belly, topLeft = Offset(w * 0.28f, h * 0.60f), size = Size(w * 0.30f, h * 0.13f))
    // Powerful hind foot & forelegs
    drawRoundRect(mainCoat, topLeft = Offset(w * 0.16f, h * 0.70f), size = Size(w * 0.22f, h * 0.08f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f))
    drawLine(mainCoat, Offset(w * 0.58f, h * 0.64f), Offset(w * 0.66f, h * 0.80f), strokeWidth = w * 0.065f, cap = StrokeCap.Round)
    drawLine(shade, Offset(w * 0.52f, h * 0.66f), Offset(w * 0.58f, h * 0.80f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
    // Fluffy white-underside tail
    drawOval(Color.White, topLeft = Offset(w * 0.09f, h * 0.56f), size = Size(w * 0.11f, h * 0.14f))
    if (!isWhiteMountain) {
        drawOval(Color(0xFF212121), topLeft = Offset(w * 0.11f, h * 0.55f), size = Size(w * 0.08f, h * 0.07f))
    }
    // Sculpted head with Roman nose
    val head = Path().apply {
        moveTo(w * 0.64f, h * 0.42f)
        cubicTo(w * 0.66f, h * 0.28f, w * 0.82f, h * 0.28f, w * 0.88f, h * 0.38f)
        cubicTo(w * 0.90f, h * 0.44f, w * 0.80f, h * 0.48f, w * 0.68f, h * 0.46f)
        close()
    }
    drawPath(head, mainCoat)
    // Characteristic tall black-tipped hare ears!
    val earBack = Path().apply {
        moveTo(w * 0.67f, h * 0.32f)
        quadraticTo(w * 0.56f, h * 0.10f, w * 0.62f, h * 0.05f)
        quadraticTo(w * 0.70f, h * 0.12f, w * 0.72f, h * 0.31f)
        close()
    }
    val earFront = Path().apply {
        moveTo(w * 0.71f, h * 0.32f)
        quadraticTo(w * 0.68f, h * 0.09f, w * 0.75f, h * 0.04f)
        quadraticTo(w * 0.81f, h * 0.14f, w * 0.77f, h * 0.33f)
        close()
    }
    drawPath(earBack, shade)
    drawPath(earFront, mainCoat)
    // Black ear tips (unmistakable diagnostic sign of hare!)
    drawCircle(Color(0xFF1B1B1B), radius = w * 0.032f, center = Offset(w * 0.62f, h * 0.07f))
    drawCircle(Color(0xFF1B1B1B), radius = w * 0.035f, center = Offset(w * 0.75f, h * 0.06f))
    // Golden-amber eye + pupil + catchlight
    drawCircle(Color(0xFFFFB300), radius = w * 0.030f, center = Offset(w * 0.78f, h * 0.36f))
    drawCircle(Color(0xFF111111), radius = w * 0.017f, center = Offset(w * 0.78f, h * 0.36f))
    drawCircle(Color.White, radius = w * 0.007f, center = Offset(w * 0.775f, h * 0.352f))
}

private fun DrawScope.drawDetailedCanid(w: Float, h: Float, coat: Color, shade: Color, isFox: Boolean) {
    // Lush sweeping tail (white tip for red fox!)
    val tail = Path().apply {
        moveTo(w * 0.26f, h * 0.48f)
        cubicTo(w * 0.10f, h * 0.44f, w * 0.03f, h * 0.58f, w * 0.06f, h * 0.68f)
        cubicTo(w * 0.14f, h * 0.70f, w * 0.24f, h * 0.60f, w * 0.28f, h * 0.54f)
        close()
    }
    drawPath(tail, shade)
    if (isFox) {
        drawCircle(Color.White, radius = w * 0.055f, center = Offset(w * 0.08f, h * 0.66f))
    }
    // Slender legs (black stockings on fox)
    val legColor = if (isFox) Color(0xFF212121) else shade
    drawLine(coat, Offset(w * 0.32f, h * 0.56f), Offset(w * 0.28f, h * 0.82f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
    drawLine(legColor, Offset(w * 0.30f, h * 0.69f), Offset(w * 0.28f, h * 0.82f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
    drawLine(coat, Offset(w * 0.62f, h * 0.56f), Offset(w * 0.65f, h * 0.82f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
    drawLine(legColor, Offset(w * 0.64f, h * 0.69f), Offset(w * 0.65f, h * 0.82f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)

    // Torso + deep chest
    val torso = Path().apply {
        moveTo(w * 0.25f, h * 0.46f)
        cubicTo(w * 0.40f, h * 0.38f, w * 0.58f, h * 0.38f, w * 0.70f, h * 0.34f)
        cubicTo(w * 0.74f, h * 0.48f, w * 0.68f, h * 0.60f, w * 0.58f, h * 0.60f)
        cubicTo(w * 0.44f, h * 0.58f, w * 0.34f, h * 0.58f, w * 0.25f, h * 0.54f)
        close()
    }
    drawPath(torso, coat)
    if (isFox) {
        // White throat/chest bib
        val bib = Path().apply {
            moveTo(w * 0.66f, h * 0.38f)
            quadraticTo(w * 0.76f, h * 0.46f, w * 0.66f, h * 0.58f)
            quadraticTo(w * 0.60f, h * 0.50f, w * 0.66f, h * 0.38f)
            close()
        }
        drawPath(bib, Color.White)
    }

    // Pointed lupine/vulpine head & muzzle
    val head = Path().apply {
        moveTo(w * 0.66f, h * 0.38f)
        lineTo(w * 0.74f, h * 0.24f)
        lineTo(w * 0.84f, h * 0.28f)
        lineTo(w * 0.95f, h * 0.35f)
        lineTo(w * 0.84f, h * 0.40f)
        close()
    }
    drawPath(head, coat)
    if (isFox) {
        drawLine(Color.White, Offset(w * 0.78f, h * 0.38f), Offset(w * 0.93f, h * 0.36f), strokeWidth = w * 0.035f, cap = StrokeCap.Round)
    }
    // Erect triangular ears
    val ear1 = Path().apply {
        moveTo(w * 0.70f, h * 0.27f); lineTo(w * 0.69f, h * 0.12f); lineTo(w * 0.76f, h * 0.24f); close()
    }
    val ear2 = Path().apply {
        moveTo(w * 0.75f, h * 0.26f); lineTo(w * 0.79f, h * 0.11f); lineTo(w * 0.83f, h * 0.26f); close()
    }
    drawPath(ear1, if (isFox) Color(0xFF1B1B1B) else shade)
    drawPath(ear2, coat)
    drawCircle(Color(0xFF111111), radius = w * 0.018f, center = Offset(w * 0.94f, h * 0.35f)) // nose
    drawCircle(Color(0xFFFFD54F), radius = w * 0.022f, center = Offset(w * 0.81f, h * 0.31f))
    drawCircle(Color(0xFF111111), radius = w * 0.012f, center = Offset(w * 0.81f, h * 0.31f))
}

private fun DrawScope.drawDetailedMustelid(w: Float, h: Float, coat: Color, shade: Color, id: String) {
    val isBadger = id == "badger"
    val isRaccoon = id.contains("raccoon")
    // Arched supple body
    val body = Path().apply {
        moveTo(w * 0.20f, h * 0.64f)
        cubicTo(w * 0.28f, h * 0.38f, w * 0.56f, h * 0.40f, w * 0.74f, h * 0.50f)
        cubicTo(w * 0.76f, h * 0.62f, w * 0.62f, h * 0.68f, w * 0.24f, h * 0.68f)
        close()
    }
    drawPath(body, coat)
    // Tail (ringed for raccoon!)
    val tail = Path().apply {
        moveTo(w * 0.22f, h * 0.58f)
        quadraticTo(w * 0.05f, h * 0.52f, w * 0.06f, h * 0.66f)
        quadraticTo(w * 0.14f, h * 0.70f, w * 0.24f, h * 0.64f)
        close()
    }
    drawPath(tail, shade)
    if (isRaccoon) {
        for (x in listOf(0.09f, 0.14f, 0.19f)) {
            drawLine(Color(0xFF1B1B1B), Offset(w * x, h * 0.56f), Offset(w * x, h * 0.67f), strokeWidth = w * 0.025f)
        }
    }
    // Short sturdy legs
    drawLine(Color(0xFF1E1E1E), Offset(w * 0.30f, h * 0.65f), Offset(w * 0.28f, h * 0.80f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
    drawLine(Color(0xFF1E1E1E), Offset(w * 0.64f, h * 0.65f), Offset(w * 0.67f, h * 0.80f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)

    // Head with distinctive facial mask (Badger white-black stripes / Marten white throat bib)
    val head = Path().apply {
        moveTo(w * 0.68f, h * 0.46f)
        quadraticTo(w * 0.82f, h * 0.40f, w * 0.92f, h * 0.52f)
        quadraticTo(w * 0.82f, h * 0.60f, w * 0.68f, h * 0.58f)
        close()
    }
    drawPath(head, if (isBadger) Color.White else coat)
    if (isBadger) {
        // Unmistakable black eye stripe of Eurasian Badger!
        drawLine(Color(0xFF1B1B1B), Offset(w * 0.70f, h * 0.46f), Offset(w * 0.89f, h * 0.52f), strokeWidth = w * 0.045f, cap = StrokeCap.Round)
    } else if (id.contains("marten")) {
        // White/yellow throat patch of Stone/Pine Marten
        drawOval(Color(0xFFFFF8E1), topLeft = Offset(w * 0.65f, h * 0.54f), size = Size(w * 0.12f, h * 0.12f))
    } else if (isRaccoon) {
        drawOval(Color(0xFF1B1B1B), topLeft = Offset(w * 0.74f, h * 0.45f), size = Size(w * 0.11f, h * 0.07f))
    }
    drawCircle(shade, radius = w * 0.04f, center = Offset(w * 0.73f, h * 0.43f))
    drawCircle(Color.White, radius = w * 0.015f, center = Offset(w * 0.80f, h * 0.48f))
}

private fun DrawScope.drawDetailedRodent(w: Float, h: Float, coat: Color, shade: Color, isBeaver: Boolean) {
    if (isBeaver) {
        // Plump semi-aquatic beaver + unmistakable flat cross-hatched paddle tail!
        drawOval(coat, topLeft = Offset(w * 0.28f, h * 0.42f), size = Size(w * 0.46f, h * 0.36f))
        drawCircle(coat, radius = w * 0.13f, center = Offset(w * 0.74f, h * 0.48f))
        drawOval(Color(0xFF3E2723), topLeft = Offset(w * 0.05f, h * 0.58f), size = Size(w * 0.28f, h * 0.13f))
        drawRect(Color(0xFFFFB300), topLeft = Offset(w * 0.83f, h * 0.52f), size = Size(w * 0.035f, h * 0.06f)) // orange incisors
        drawCircle(Color(0xFF111111), radius = w * 0.018f, center = Offset(w * 0.78f, h * 0.45f))
    } else {
        // Upright steppe marmot (байбак) standing sentinel on mound!
        drawOval(Color(0xFF5D4037), topLeft = Offset(w * 0.22f, h * 0.76f), size = Size(w * 0.56f, h * 0.14f))
        val body = Path().apply {
            moveTo(w * 0.36f, h * 0.78f)
            cubicTo(w * 0.32f, h * 0.48f, w * 0.38f, h * 0.28f, w * 0.50f, h * 0.26f)
            cubicTo(w * 0.62f, h * 0.28f, w * 0.66f, h * 0.50f, w * 0.62f, h * 0.78f)
            close()
        }
        drawPath(body, coat)
        drawCircle(coat, radius = w * 0.12f, center = Offset(w * 0.52f, h * 0.22f))
        drawCircle(Color(0xFF3E2723), radius = w * 0.05f, center = Offset(w * 0.52f, h * 0.14f)) // dark cap
        drawLine(shade, Offset(w * 0.36f, h * 0.72f), Offset(w * 0.22f, h * 0.76f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
        drawCircle(Color(0xFF111111), radius = w * 0.018f, center = Offset(w * 0.56f, h * 0.20f))
    }
}

private fun DrawScope.drawDetailedGalliform(w: Float, h: Float, coat: Color, shade: Color, id: String) {
    val isPheasant = id == "pheasant"
    val isChukar = id == "chukar"
    // Long barred sweeping tail for Pheasant, short rounded tail for Partridge/Quail/Chukar
    val tail = Path().apply {
        if (isPheasant) {
            moveTo(w * 0.40f, h * 0.52f)
            lineTo(w * 0.02f, h * 0.68f)
            lineTo(w * 0.06f, h * 0.72f)
            lineTo(w * 0.42f, h * 0.60f)
        } else {
            moveTo(w * 0.34f, h * 0.52f)
            lineTo(w * 0.16f, h * 0.62f)
            lineTo(w * 0.34f, h * 0.64f)
        }
        close()
    }
    drawPath(tail, if (isPheasant) Color(0xFFD49B38) else shade)

    // Legs (bright coral-red for Chukar!)
    val legCol = if (isChukar) Color(0xFFE53935) else Color(0xFFBDBDBD)
    drawLine(legCol, Offset(w * 0.52f, h * 0.66f), Offset(w * 0.50f, h * 0.83f), strokeWidth = w * 0.035f)
    drawLine(legCol, Offset(w * 0.60f, h * 0.66f), Offset(w * 0.63f, h * 0.83f), strokeWidth = w * 0.035f)

    // Plump game-bird body + folded wing
    drawOval(coat, topLeft = Offset(w * 0.32f, h * 0.40f), size = Size(w * 0.42f, h * 0.30f))
    drawOval(shade, topLeft = Offset(w * 0.40f, h * 0.45f), size = Size(w * 0.26f, h * 0.18f))

    if (isChukar) {
        // Chukar vertical flank bars!
        for (x in listOf(0.45f, 0.51f, 0.57f)) {
            drawLine(Color(0xFF1B1B1B), Offset(w * x, h * 0.47f), Offset(w * x, h * 0.60f), strokeWidth = w * 0.022f)
        }
    }

    // Neck & head
    val headCol = if (isPheasant) Color(0xFF1B5E20) else coat
    drawLine(headCol, Offset(w * 0.66f, h * 0.46f), Offset(w * 0.72f, h * 0.28f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
    drawCircle(headCol, radius = w * 0.095f, center = Offset(w * 0.73f, h * 0.26f))

    if (isPheasant) {
        // White neck collar + scarlet red eye-wattle of cock pheasant!
        drawLine(Color.White, Offset(w * 0.64f, h * 0.38f), Offset(w * 0.73f, h * 0.38f), strokeWidth = w * 0.032f)
        drawCircle(Color(0xFFD50000), radius = w * 0.042f, center = Offset(w * 0.75f, h * 0.26f))
    } else if (isChukar) {
        // White throat framed by black necklace band!
        drawCircle(Color.White, radius = w * 0.055f, center = Offset(w * 0.74f, h * 0.30f))
        drawArc(Color(0xFF111111), 10f, 150f, false, Offset(w * 0.67f, h * 0.24f), Size(w * 0.14f, h * 0.14f), style = Stroke(width = w * 0.022f))
    }

    // Beak & eye
    val beakCol = if (isChukar) Color(0xFFE53935) else Color(0xFFFFD54F)
    val beak = Path().apply {
        moveTo(w * 0.81f, h * 0.24f); lineTo(w * 0.91f, h * 0.28f); lineTo(w * 0.81f, h * 0.30f); close()
    }
    drawPath(beak, beakCol)
    drawCircle(Color(0xFF111111), radius = w * 0.016f, center = Offset(w * 0.75f, h * 0.25f))
    drawCircle(Color.White, radius = w * 0.006f, center = Offset(w * 0.746f, h * 0.245f))
}

private fun DrawScope.drawDetailedWaterfowl(w: Float, h: Float, coat: Color, shade: Color, id: String) {
    // Water ripples underneath swimming duck/goose/coot
    drawLine(Color(0xFF29B6F6).copy(alpha = 0.55f), Offset(w * 0.14f, h * 0.76f), Offset(w * 0.86f, h * 0.76f), strokeWidth = 3f, cap = StrokeCap.Round)
    drawLine(Color(0xFF29B6F6).copy(alpha = 0.35f), Offset(w * 0.24f, h * 0.82f), Offset(w * 0.76f, h * 0.82f), strokeWidth = 2.5f, cap = StrokeCap.Round)

    val isMallard = id == "mallard"
    val isGoose = id.contains("goose")
    val isCoot = id.contains("coot")

    // Boat-shaped floating body + upturned tail
    val body = Path().apply {
        moveTo(w * 0.14f, h * 0.56f)
        lineTo(w * 0.24f, h * 0.72f)
        lineTo(w * 0.70f, h * 0.72f)
        quadraticTo(w * 0.76f, h * 0.56f, w * 0.64f, h * 0.50f)
        lineTo(w * 0.26f, h * 0.52f)
        close()
    }
    drawPath(body, if (isCoot) Color(0xFF263238) else coat)
    // Speculum wing bar (iridescent blue on mallard/teal)
    if (isMallard || id == "teal") {
        drawRoundRect(
            color = if (isMallard) Color(0xFF1565C0) else Color(0xFF00897B),
            topLeft = Offset(w * 0.34f, h * 0.56f),
            size = Size(w * 0.18f, h * 0.08f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
        )
    }

    // Graceful S-curved neck + head
    val headCol = when {
        isMallard -> Color(0xFF00695C)
        isCoot -> Color(0xFF1B1B1B)
        else -> shade
    }
    drawLine(headCol, Offset(w * 0.64f, h * 0.56f), Offset(w * 0.73f, h * 0.30f), strokeWidth = if (isGoose) w * 0.09f else w * 0.105f, cap = StrokeCap.Round)
    if (isMallard) {
        drawLine(Color.White, Offset(w * 0.63f, h * 0.45f), Offset(w * 0.72f, h * 0.45f), strokeWidth = w * 0.025f)
    }
    drawCircle(headCol, radius = w * 0.095f, center = Offset(w * 0.75f, h * 0.27f))

    // Diagnostic bill & frontalblaze!
    when {
        isGoose -> {
            // White forehead blaze of Greater White-fronted Goose (Белолобый гусь)!
            drawOval(Color.White, topLeft = Offset(w * 0.79f, h * 0.21f), size = Size(w * 0.06f, h * 0.09f))
            drawLine(Color(0xFFFF8A65), Offset(w * 0.83f, h * 0.27f), Offset(w * 0.95f, h * 0.29f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
        }
        isCoot -> {
            // White bill + white frontal shield of Eurasian Coot (Лысуха)!
            drawOval(Color.White, topLeft = Offset(w * 0.79f, h * 0.19f), size = Size(w * 0.07f, h * 0.10f))
            drawLine(Color.White, Offset(w * 0.83f, h * 0.27f), Offset(w * 0.94f, h * 0.29f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
        }
        else -> {
            drawLine(Color(0xFFFFCA28), Offset(w * 0.83f, h * 0.27f), Offset(w * 0.96f, h * 0.29f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
        }
    }
    drawCircle(Color(0xFF111111), radius = w * 0.016f, center = Offset(w * 0.76f, h * 0.25f))
    drawCircle(Color.White, radius = w * 0.006f, center = Offset(w * 0.756f, h * 0.245f))
}

private fun DrawScope.drawDetailedWoodcock(w: Float, h: Float, coat: Color, shade: Color) {
    // Camouflaged plump wader + high-set eye + unmistakable long straight probing bill!
    drawLine(Color(0xFFD7CCC8), Offset(w * 0.44f, h * 0.68f), Offset(w * 0.42f, h * 0.84f), strokeWidth = w * 0.032f)
    drawLine(Color(0xFFD7CCC8), Offset(w * 0.52f, h * 0.68f), Offset(w * 0.55f, h * 0.84f), strokeWidth = w * 0.032f)
    drawOval(coat, topLeft = Offset(w * 0.20f, h * 0.42f), size = Size(w * 0.48f, h * 0.30f))
    // Cryptic dark transverse bars on back & crown
    for (x in listOf(0.28f, 0.36f, 0.44f, 0.52f)) {
        drawLine(shade, Offset(w * x, h * 0.44f), Offset(w * (x - 0.03f), h * 0.62f), strokeWidth = w * 0.025f)
    }
    drawCircle(coat, radius = w * 0.11f, center = Offset(w * 0.66f, h * 0.36f))
    // Long straight probing bill angled downward
    drawLine(Color(0xFFBCAAA4), Offset(w * 0.75f, h * 0.38f), Offset(w * 0.98f, h * 0.52f), strokeWidth = w * 0.035f, cap = StrokeCap.Round)
    // High-set posterior eye
    drawCircle(Color(0xFF111111), radius = w * 0.022f, center = Offset(w * 0.65f, h * 0.33f))
    drawCircle(Color.White, radius = w * 0.007f, center = Offset(w * 0.645f, h * 0.325f))
}

private fun DrawScope.drawDetailedPigeon(w: Float, h: Float, coat: Color, shade: Color) {
    // Wood pigeon (вяхирь): slate-blue body, warm vinous breast, unmistakable white neck patch + white wing bar!
    val tail = Path().apply {
        moveTo(w * 0.28f, h * 0.56f); lineTo(w * 0.08f, h * 0.68f); lineTo(w * 0.26f, h * 0.68f); close()
    }
    drawPath(tail, Color(0xFF37474F))
    drawLine(Color(0xFFD81B60), Offset(w * 0.48f, h * 0.68f), Offset(w * 0.47f, h * 0.82f), strokeWidth = w * 0.032f)
    drawLine(Color(0xFFD81B60), Offset(w * 0.55f, h * 0.68f), Offset(w * 0.57f, h * 0.82f), strokeWidth = w * 0.032f)

    drawOval(coat, topLeft = Offset(w * 0.26f, h * 0.40f), size = Size(w * 0.44f, h * 0.30f))
    drawOval(shade, topLeft = Offset(w * 0.50f, h * 0.44f), size = Size(w * 0.20f, h * 0.22f)) // rose breast
    // White wing crescent
    drawLine(Color.White, Offset(w * 0.42f, h * 0.45f), Offset(w * 0.48f, h * 0.60f), strokeWidth = w * 0.035f, cap = StrokeCap.Round)
    // Head + white neck patch
    drawCircle(coat, radius = w * 0.095f, center = Offset(w * 0.68f, h * 0.30f))
    drawOval(Color.White, topLeft = Offset(w * 0.62f, h * 0.35f), size = Size(w * 0.08f, h * 0.05f))
    drawLine(Color(0xFFFFCA28), Offset(w * 0.76f, h * 0.30f), Offset(w * 0.85f, h * 0.32f), strokeWidth = w * 0.035f, cap = StrokeCap.Round)
    drawCircle(Color(0xFFFFEE58), radius = w * 0.018f, center = Offset(w * 0.70f, h * 0.28f))
    drawCircle(Color(0xFF111111), radius = w * 0.010f, center = Offset(w * 0.70f, h * 0.28f))
}

/**
 * Draws the authentic snow/mud footprint pattern of the species for field tracking!
 */
@Composable
fun SpeciesTrackDiagram(
    silhouette: SilhouetteKind,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFECEFF1))
            .padding(8.dp),
    ) {
        val w = size.width
        val h = size.height
        val ink = Color(0xFF263238)

        when (silhouette) {
            SilhouetteKind.HARE -> {
                // Classic hare "малик": 2 large elongated hind feet side-by-side AHEAD of 2 round forefeet in line!
                drawOval(ink, topLeft = Offset(w * 0.22f, h * 0.12f), size = Size(w * 0.16f, h * 0.34f))
                drawOval(ink, topLeft = Offset(w * 0.62f, h * 0.14f), size = Size(w * 0.16f, h * 0.34f))
                drawCircle(ink, radius = w * 0.08f, center = Offset(w * 0.50f, h * 0.62f))
                drawCircle(ink, radius = w * 0.08f, center = Offset(w * 0.48f, h * 0.84f))
            }
            SilhouetteKind.CANID -> {
                // Neat oval 4-toe canid print with claw marks
                drawOval(ink, topLeft = Offset(w * 0.36f, h * 0.50f), size = Size(w * 0.28f, h * 0.26f))
                for ((tx, ty) in listOf(0.26f to 0.36f, 0.40f to 0.22f, 0.56f to 0.22f, 0.70f to 0.36f)) {
                    drawOval(ink, topLeft = Offset(w * tx, h * ty), size = Size(w * 0.11f, h * 0.16f))
                    drawCircle(ink, radius = 2.5f, center = Offset(w * (tx + 0.055f), h * (ty - 0.04f)))
                }
            }
            SilhouetteKind.MUSTELID, SilhouetteKind.RODENT -> {
                // 5-toed print with long digging claws (badger/marten/marmot)
                drawOval(ink, topLeft = Offset(w * 0.30f, h * 0.52f), size = Size(w * 0.40f, h * 0.26f))
                for ((tx, ty) in listOf(0.20f to 0.38f, 0.32f to 0.26f, 0.46f to 0.22f, 0.60f to 0.26f, 0.72f to 0.38f)) {
                    drawCircle(ink, radius = w * 0.05f, center = Offset(w * tx, h * ty))
                    drawLine(ink, Offset(w * tx, h * (ty - 0.05f)), Offset(w * tx, h * (ty - 0.13f)), strokeWidth = 2.5f)
                }
            }
            SilhouetteKind.DUCK_GOOSE -> {
                // Webbed 3-toe waterfowl track
                val c = Offset(w * 0.50f, h * 0.76f)
                val l = Offset(w * 0.24f, h * 0.24f)
                val m = Offset(w * 0.50f, h * 0.16f)
                val r = Offset(w * 0.76f, h * 0.24f)
                val web = Path().apply { moveTo(c.x, c.y); lineTo(l.x, l.y); quadraticTo(m.x, h * 0.28f, m.x, m.y); quadraticTo(m.x, h * 0.28f, r.x, r.y); close() }
                drawPath(web, ink.copy(alpha = 0.28f))
                drawLine(ink, c, l, strokeWidth = 4f, cap = StrokeCap.Round)
                drawLine(ink, c, m, strokeWidth = 4f, cap = StrokeCap.Round)
                drawLine(ink, c, r, strokeWidth = 4f, cap = StrokeCap.Round)
            }
            else -> {
                // Classic 3-forward + 1-hind toe game bird track (pheasant / partridge / woodcock / pigeon)
                val c = Offset(w * 0.50f, h * 0.62f)
                drawLine(ink, c, Offset(w * 0.24f, h * 0.26f), strokeWidth = 4f, cap = StrokeCap.Round)
                drawLine(ink, c, Offset(w * 0.50f, h * 0.16f), strokeWidth = 4f, cap = StrokeCap.Round)
                drawLine(ink, c, Offset(w * 0.76f, h * 0.26f), strokeWidth = 4f, cap = StrokeCap.Round)
                drawLine(ink, c, Offset(w * 0.50f, h * 0.86f), strokeWidth = 3.5f, cap = StrokeCap.Round)
            }
        }
    }
}
