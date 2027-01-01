package com.pixelisland.app.island

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pixelisland.app.R
import com.pixelisland.app.logic.smoothCorner
import kotlinx.coroutines.delay

/** Krój systemowy Pixela, używany w ustawieniach. Na innych telefonach Compose sam wraca do domyślnego. */
val PixelFont = FontFamily(
    Font(DeviceFontFamilyName("google-sans"), FontWeight.Normal),
    Font(DeviceFontFamilyName("google-sans-medium"), FontWeight.Medium),
    Font(DeviceFontFamilyName("google-sans-medium"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("google-sans-bold"), FontWeight.Bold),
)

/** Krój samej wyspy: Inter (licencja OFL, zob. licenses/Inter-OFL.txt). */
private val IslandFont = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

/** Kolory wyspy. Tło to czysta czerń, żeby wyspa i otwór aparatu były jednym kształtem. */
internal object IslandColors {
    val Body = Color.Black
    val Raised = Color(0xFF2A2A2D)
    val Text = Color.White
    val TextMuted = Color(0xFF9C9CA3)
    val Green = Color(0xFF32D65B)
    val Red = Color(0xFFFF453A)
    val Orange = Color(0xFFFF9F0A)
    val Yellow = Color(0xFFFFD426)
    val Blue = Color(0xFF2F8FFF)
    val Indigo = Color(0xFF7D7AFF)
}

internal object IslandType {
    private fun style(size: Float, line: Float, weight: FontWeight, tracking: Float = -0.012f) = TextStyle(
        fontFamily = IslandFont,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = tracking.em,
    )

    val Pill = style(14f, 18f, FontWeight.SemiBold)
    val Title = style(16f, 20f, FontWeight.SemiBold)
    val Body = style(15f, 19f, FontWeight.Normal)
    val Small = style(12.5f, 16f, FontWeight.Medium, 0f)
    val Tile = style(11.5f, 14f, FontWeight.Medium, 0f)
    val Digits = style(38f, 44f, FontWeight.Normal, -0.03f)
}

/** Cyfry o równej szerokości, żeby czas nie „skakał” przy odliczaniu. */
internal fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Kształt wyspy. Zwinięta jest pełną tabletką, a otwarta ma rogi o płynnie narastającej krzywiźnie.
 * Przejście jest ciągłe, bo wygładzenie pojawia się dopiero, gdy róg przestaje zajmować cały bok.
 */
internal data class IslandShape(private val maxRadiusPx: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val budget = minOf(size.width, size.height) / 2f
        val corner = smoothCorner(maxRadiusPx, budget)
        if (corner.arcDegrees > 88f) {
            return Outline.Rounded(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(corner.radius)))
        }
        val (r, p, a, b, c, d, arc) = corner
        val w = size.width
        val h = size.height
        val skip = (90f - arc) / 2f
        val path = Path().apply {
            moveTo(w - p, 0f)
            relativeCubicTo(a, 0f, a + b, 0f, a + b + c, d)
            arcTo(Rect(w - 2 * r, 0f, w, 2 * r), -90f + skip, arc, false)
            relativeCubicTo(d, c, d, b + c, d, a + b + c)
            lineTo(w, h - p)
            relativeCubicTo(0f, a, 0f, a + b, -d, a + b + c)
            arcTo(Rect(w - 2 * r, h - 2 * r, w, h), skip, arc, false)
            relativeCubicTo(-c, d, -(b + c), d, -(a + b + c), d)
            lineTo(p, h)
            relativeCubicTo(-a, 0f, -(a + b), 0f, -(a + b + c), -d)
            arcTo(Rect(0f, h - 2 * r, 2 * r, h), 90f + skip, arc, false)
            relativeCubicTo(-d, -c, -d, -(b + c), -d, -(a + b + c))
            lineTo(0f, p)
            relativeCubicTo(0f, -a, 0f, -(a + b), d, -(a + b + c))
            arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f + skip, arc, false)
            relativeCubicTo(c, -d, b + c, -d, a + b + c, -d)
            close()
        }
        return Outline.Generic(path)
    }
}

/** Bieżąca wartość zegara, odświeżana tylko wtedy, gdy coś faktycznie płynie. */
@Composable
internal fun rememberNow(running: Boolean, everyMs: Long, clock: () -> Long): State<Long> =
    produceState(clock(), running, everyMs) {
        value = clock()
        while (running) {
            delay(everyMs)
            value = clock()
        }
    }
