package com.pixelisland.app.data

import com.pixelisland.app.model.IslandOptions
import com.pixelisland.app.model.LiveInfo

/** Aktywności na żywo i pobieranie plików. */
internal class LivePart(private val store: IslandStore) {

    /** Wszystkie trwające aktywności; w stanie jest tylko najważniejsza z nich. */
    private val byKey = LinkedHashMap<String, LiveInfo>()

    fun load() = byKey.clear()

    fun set(info: LiveInfo) {
        if (!store.current.options.wants(info)) return remove(info.key)
        // Aktualizacja nie zmienia kolejności: liczy się, kiedy aktywność się zaczęła.
        byKey[info.key] = info.copy(postedAt = byKey[info.key]?.postedAt ?: info.postedAt)
        publish()
    }

    fun remove(key: String) {
        if (byKey.remove(key) != null) publish()
    }

    /** Po zmianie ustawień znika to, czego użytkownik już nie chce. */
    fun applyOptions(options: IslandOptions) {
        byKey.values.removeAll { !options.wants(it) }
        publish()
    }

    fun showSample(sample: LiveInfo?) {
        sample?.let { byKey[it.key] = it }
        publish()
    }

    fun clearSamples() {
        byKey.values.removeAll { it.isSample }
        publish()
    }

    /** Pasek postępu bez oznaczenia od aplikacji to zwykłe pobieranie pliku i ma osobny przełącznik. */
    private fun IslandOptions.wants(info: LiveInfo): Boolean =
        if (info.isPromoted || info.progress == null) liveActivities else downloads

    private fun publish() {
        val best = byKey.values.maxWithOrNull(compareBy({ it.isPromoted }, { it.postedAt }))
        store.update { it.copy(live = best) }
    }
}
