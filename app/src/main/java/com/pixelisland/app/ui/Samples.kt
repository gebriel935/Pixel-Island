package com.pixelisland.app.ui

import android.os.SystemClock
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.CallStatus
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.LiveInfo
import com.pixelisland.app.model.MediaInfo
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.NotificationInfo

/** Przykładowe dane do wypróbowania wyspy. Nie trafiają do historii i same znikają. */
object Samples {

    fun media() = IslandState(
        media = MediaInfo(
            title = "Przykładowy utwór",
            artist = "Wykonawca",
            isPlaying = true,
            durationMs = 214_000L,
            positionMs = 71_000L,
            positionTakenAt = SystemClock.elapsedRealtime(),
            isSample = true,
        ),
    )

    fun notification() = IslandState(
        popup = IslandPopup.NOTIFICATION,
        notification = NotificationInfo(
            key = "sample",
            appName = "Wiadomości",
            title = "Ania",
            text = "Hej, będę za 10 minut. Zamówisz mi kawę?",
            timestamp = System.currentTimeMillis(),
            isSample = true,
        ),
    )

    fun live() = IslandState(
        live = LiveInfo(
            key = "sample",
            appName = "Jedzenie",
            title = "Kurier jest w drodze",
            text = "Pizza z ulicy Długiej",
            shortText = "8 min",
            progress = 0.65f,
            isPromoted = true,
            postedAt = System.currentTimeMillis(),
            isSample = true,
        ),
    )

    /** Dwie rzeczy naraz: jedna na wyspie, druga w kółku obok. */
    fun two() = live().copy(media = media().media)

    fun call() = IslandState(
        call = CallInfo(
            key = "sample",
            status = CallStatus.INCOMING,
            callerName = "Marek",
            appName = "Telefon",
            isSample = true,
        ),
    )

    fun navigation() = IslandState(
        popup = IslandPopup.NAVIGATION,
        navigation = NavigationInfo(
            key = "sample",
            instruction = "Skręć w prawo w ulicę Długą",
            distance = "250 m",
            summary = "12 min",
            isSample = true,
        ),
    )
}
