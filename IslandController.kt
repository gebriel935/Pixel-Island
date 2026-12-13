package com.pixelisland.app.island

import com.pixelisland.app.island.content.StatusContent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Stan wyspy: czy jest rozwinięta oraz jaka treść jest aktualnie wybrana.
 * Nie zna Androida ani okien – to czysta logika, którą obserwują UI i usługa.
 */
class IslandController {

    private val lock = Any()
    private val registry = LinkedHashMap<String, IslandContent>()

    private val _expanded = MutableStateFlow(false)
    val expanded: StateFlow<Boolean> = _expanded.asStateFlow()

    private val _content = MutableStateFlow<IslandContent>(StatusContent)
    val content: StateFlow<IslandContent> = _content.asStateFlow()

    init {
        registry[StatusContent.id] = StatusContent
    }

    fun expand() {
        _expanded.value = true
    }

    fun collapse() {
        _expanded.value = false
    }

    fun toggle() {
        _expanded.update { !it }
    }

    /** Dodaje lub podmienia treść o tym samym [IslandContent.id]. */
    fun publish(content: IslandContent) {
        synchronized(lock) {
            registry[content.id] = content
            _content.value = pickContent()
        }
    }

    /** Usuwa treść. Wbudowanej treści statusu ([StatusContent]) nie da się usunąć. */
    fun remove(contentId: String) {
        if (contentId == StatusContent.id) return
        synchronized(lock) {
            registry.remove(contentId)
            _content.value = pickContent()
        }
    }

    private fun pickContent(): IslandContent =
        registry.values.maxByOrNull { it.priority } ?: StatusContent
}
