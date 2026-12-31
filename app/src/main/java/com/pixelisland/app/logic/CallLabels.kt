package com.pixelisland.app.logic

import java.util.Locale

/**
 * Rozpoznaje przyciski rozmowy po etykiecie, gdy aplikacja nie używa systemowego stylu rozmowy.
 * Porównuje całe słowa: „Send” nie może zostać uznane za „End”, a „Połączenia” za „Połącz”.
 */
object CallLabels {
    private val answer = setOf("odbierz", "answer", "accept", "akceptuj")
    private val decline = setOf(
        "odrzuć", "decline", "reject", "rozłącz", "zakończ", "hang", "end", "ignoruj", "ignore",
    )

    fun isAnswer(label: String): Boolean = words(label).any { it in answer }

    fun isDecline(label: String): Boolean = words(label).any { it in decline }

    private fun words(label: String): List<String> =
        label.lowercase(Locale.ROOT).split(Regex("[^\\p{L}]+"))
}
