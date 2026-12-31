package com.pixelisland.app.logic

import kotlin.math.max
import kotlin.math.min

/**
 * Wybiera z okładki kolor akcentu: najczęstszy wyraźny odcień, rozjaśniony tak, by był czytelny
 * na czarnym tle. Zwraca `null` dla okładek czarno-białych.
 */
fun pickAccent(pixels: IntArray): Int? {
    val weight = FloatArray(HUES)
    val red = FloatArray(HUES)
    val green = FloatArray(HUES)
    val blue = FloatArray(HUES)
    for (pixel in pixels) {
        val r = (pixel shr 16 and 0xFF) / 255f
        val g = (pixel shr 8 and 0xFF) / 255f
        val b = (pixel and 0xFF) / 255f
        val high = max(r, max(g, b))
        val low = min(r, min(g, b))
        val saturation = if (high <= 0f) 0f else (high - low) / high
        if (saturation < 0.28f || high < 0.2f) continue
        val bucket = (hue(r, g, b, high, low) / 360f * HUES).toInt().coerceIn(0, HUES - 1)
        val w = saturation * high
        weight[bucket] += w
        red[bucket] += r * w
        green[bucket] += g * w
        blue[bucket] += b * w
    }
    val best = weight.indices.maxByOrNull { weight[it] } ?: return null
    if (weight[best] < pixels.size * 0.02f) return null
    var r = red[best] / weight[best]
    var g = green[best] / weight[best]
    var b = blue[best] / weight[best]
    val brightest = max(r, max(g, b))
    val scale = 1f / brightest
    r *= scale
    g *= scale
    b *= scale
    // Ciemne niebieskie i fiolety zlewałyby się z czernią, więc domieszujemy bieli.
    val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
    val mix = ((0.5f - luminance) / (1f - luminance)).coerceIn(0f, 0.6f)
    r += (1f - r) * mix
    g += (1f - g) * mix
    b += (1f - b) * mix
    return (0xFF shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
}

private const val HUES = 18

private fun channel(value: Float): Int = (value * 255f).toInt().coerceIn(0, 255)

private fun hue(r: Float, g: Float, b: Float, high: Float, low: Float): Float {
    val span = high - low
    if (span <= 0f) return 0f
    val raw = when (high) {
        r -> 60f * (((g - b) / span) % 6f)
        g -> 60f * ((b - r) / span + 2f)
        else -> 60f * ((r - g) / span + 4f)
    }
    return if (raw < 0f) raw + 360f else raw
}
