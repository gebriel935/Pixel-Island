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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Krój systemowy Pixela. Na innych telefonach Compose sam wraca do domyślnego. */
val PixelFont = FontFamily(
    Font(DeviceFontFamilyName("google-sans"), FontWeight.Normal),
    Font(DeviceFontFamilyName("google-sans-medium"), FontWeight.Medium),
    Font(DeviceFontFamilyName("google-sans-medium"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("google-sans-bold"), FontWeight.Bold),
)

/** Kolory wyspy. Tło to czysta czerń, żeby wyspa i otwór aparatu były jednym kształtem. */
internal object IslandColors {
    val Body = Color.Black
    val Raised = Color(0xFF1D1E21)
    val Text = Color.White
    val TextMuted = Color(0xFFA9ABB0)
    val Green = Color(0xFF4CD787)
    val Red = Color(0xFFFF5A4F)
    val Amber = Color(0xFFFFB84D)
    val Blue = Color(0xFF8AB4F8)
}

internal object IslandType {
    val Pill = TextStyle(fontFamily = PixelFont, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 16.sp)
    val Title = TextStyle(fontFamily = PixelFont, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 21.sp)
    val Body = TextStyle(fontFamily = PixelFont, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp)
    val Small = TextStyle(fontFamily = PixelFont, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)
    val Clock = TextStyle(fontFamily = PixelFont, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 30.sp)
}

/** Cyfry o równej szerokości, żeby czas nie „skakał” przy odliczaniu. */
internal fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

internal fun Color.readableContent(): Color = if (luminance() > 0.4f) Color.Black else Color.White

/** Zwinięta wyspa jest pełną tabletką, a rozwinięta ma stały promień rogu; przejście jest ciągłe. */
internal data class IslandShape(private val maxRadiusPx: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = minOf(size.height / 2f, size.width / 2f, maxRadiusPx)
        return Outline.Rounded(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(radius)))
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
