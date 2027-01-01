package com.pixelisland.app.logic

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Wymiary gładkiego rogu: krzywizna narasta stopniowo, zamiast skokowo przechodzić z prostej w łuk.
 * Długości są liczone wzdłuż boku, od miejsca, w którym róg się zaczyna ([start] od wierzchołka).
 */
data class SmoothCorner(
    val radius: Float,
    val start: Float,
    val a: Float,
    val b: Float,
    val c: Float,
    val d: Float,
    val arcDegrees: Float,
)

/**
 * @param budget miejsce na jeden róg, czyli połowa krótszego boku. Gdy róg zajmuje je całe
 *   (zwinięta wyspa), wygładzenie znika i zostaje zwykłe półkole.
 */
fun smoothCorner(radius: Float, budget: Float, smoothing: Float = 0.6f): SmoothCorner {
    val r = min(radius, budget)
    if (r <= 0f) return SmoothCorner(0f, 0f, 0f, 0f, 0f, 0f, 90f)
    val s = min(smoothing, budget / r - 1f).coerceAtLeast(0f)
    val start = min((1f + s) * r, budget)
    val arc = 90f * (1f - s)
    val arcSection = sin(radians(arc / 2f)) * r * sqrt(2f)
    val beta = radians(45f * s)
    val c = r * tan(beta / 2f) * cos(beta)
    val d = c * tan(beta)
    val b = (start - arcSection - c - d) / 3f
    return SmoothCorner(r, start, 2f * b, b, c, d, arc)
}

private fun radians(degrees: Float): Float = (degrees * PI / 180.0).toFloat()

/**
 * O ile kółko musi się cofnąć od obu krawędzi, żeby w całości zmieściło się pod zaokrąglonym rogiem.
 * Bez tego wystawałoby z rogu otwartego panelu.
 */
fun insetUnderCorner(cornerRadius: Float, circleRadius: Float): Float {
    val spare = cornerRadius - circleRadius
    return if (spare <= 0f) 0f else spare * (1f - sqrt(0.5f))
}

/** Połówka szyjki łączącej dwie krople; druga połówka to odbicie względem osi. */
data class Neck(
    val x1: Float, val y1: Float,
    val handleX1: Float, val handleY1: Float,
    val handleX2: Float, val handleY2: Float,
    val x2: Float, val y2: Float,
)

/**
 * Szyjka między wyspą a odrywającym się kółkiem. Oba końce mają ten sam promień [radius],
 * a środki leżą na jednej osi w odległości [distance].
 *
 * @param tension 1 = świeżo złączone, 0 = zerwane
 */
fun neckBetween(radius: Float, distance: Float, tension: Float): Neck? {
    if (tension <= 0.02f || distance <= radius * 0.05f) return null
    val spread = 0.5f * tension.coerceAtMost(1f)
    val overlap = if (distance < 2f * radius) acos(distance / (2f * radius)) else 0f
    val right = (PI / 2).toFloat()
    val angle1 = overlap + (right - overlap) * spread
    val angle2 = (PI.toFloat() - overlap) - (PI.toFloat() - overlap - right) * spread
    val x1 = radius * cos(angle1)
    val y1 = radius * sin(angle1)
    val x2 = distance + radius * cos(angle2)
    val y2 = radius * sin(angle2)
    val pull = min(spread * 2.4f, hypot(x2 - x1, y2 - y1) / (2f * radius)) * min(1f, distance / radius)
    val handle = radius * pull
    return Neck(
        x1, y1,
        x1 + handle * cos(angle1 - right), y1 + handle * sin(angle1 - right),
        x2 + handle * cos(angle2 + right), y2 + handle * sin(angle2 + right),
        x2, y2,
    )
}
