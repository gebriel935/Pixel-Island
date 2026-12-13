package com.pixelisland.app.island

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/**
 * Punkt rozszerzeń wyspy. Każda przyszła funkcja (powiadomienia, muzyka, minutnik…)
 * to osobna implementacja [IslandContent], którą moduł rejestruje przez
 * [IslandController.publish] i wyrejestrowuje przez [IslandController.remove].
 *
 * Gdy opublikowano kilka treści, wyspa pokazuje tę o najwyższym [priority].
 */
interface IslandContent {

    /** Unikalny identyfikator źródła treści, np. "media" albo "notification". */
    val id: String

    /** Im wyższa wartość, tym chętniej treść jest pokazywana. */
    val priority: Int

    /**
     * Wysokość obszaru treści w stanie rozwiniętym. Obszar zaczyna się pod zwiniętą
     * wyspą (czyli pod aparatem), więc nie musisz uwzględniać wycięcia kamery.
     */
    val expandedContentHeight: Dp

    /** Zawartość widoczna, gdy wyspa jest zwinięta (może być pusta). */
    @Composable
    fun Compact(modifier: Modifier)

    /** Zawartość widoczna, gdy wyspa jest rozwinięta. */
    @Composable
    fun Expanded(modifier: Modifier)
}
