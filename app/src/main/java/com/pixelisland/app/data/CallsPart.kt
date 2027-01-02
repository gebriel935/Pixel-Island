package com.pixelisland.app.data

import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.CallStatus

/** Rozmowy telefoniczne. */
internal class CallsPart(private val store: IslandStore) {

    fun set(info: CallInfo) {
        if (!store.current.options.calls) return
        // Dzwoniący telefon zamyka otwarty panel, żeby był od razu widoczny. Pisanej odpowiedzi nie przerywa.
        val startsRinging = info.isIncoming && !(store.current.call.isIncoming && store.current.call.key == info.key)
        if (startsRinging && !store.current.replying) store.collapse()
        store.update { current ->
            // Aktualizacje tej samej rozmowy nie mogą zerować licznika.
            val sameCall = current.call.key == info.key && current.call.isOngoing && info.isOngoing
            val startedAt = when {
                info.startedAt > 0L -> info.startedAt
                sameCall -> current.call.startedAt
                info.isOngoing -> System.currentTimeMillis()
                else -> 0L
            }
            current.copy(call = info.copy(startedAt = startedAt))
        }
    }

    fun clear() = store.update { it.copy(call = CallInfo()) }

    /** Odebranie w podglądzie tylko zmienia wygląd: nie ma prawdziwej rozmowy. */
    fun answerSample() = store.update {
        if (!it.call.isSample) return@update it
        it.copy(call = it.call.copy(status = CallStatus.ONGOING, startedAt = System.currentTimeMillis()))
    }
}
