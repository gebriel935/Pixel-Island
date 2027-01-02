package com.pixelisland.app.data

import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.NotificationInfo
import java.time.Duration
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * Wspólna podstawa testów repozytorium. Zegar telefonu stoi, dopóki test go nie przesunie przez [pass],
 * a razem z nim ruszają odliczania w repozytorium.
 */
@RunWith(RobolectricTestRunner::class)
abstract class RepositoryTest {

    protected val context: Context get() = RuntimeEnvironment.getApplication()
    protected val repository = IslandRepository
    protected val state: IslandState get() = repository.state.value

    @Before
    fun startFresh() = restartProcess()

    /** Pamięć procesu znika, zostaje tylko to, co zapisane. */
    protected fun restartProcess() {
        repository.load(context)
        shadowOf(Looper.getMainLooper()).idle()
    }

    protected fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    protected val alarmRings: Boolean
        get() = shadowOf(context.getSystemService(NotificationManager::class.java)).size() > 0

    /** Otwiera pole odpowiedzi na przykładowej wiadomości (na nią zawsze można odpisać). */
    protected fun startWriting(key: String = "chat") {
        repository.postNotification(NotificationInfo(key = key, packageName = "chat", title = "Ania", isSample = true), show = true)
        repository.startReply()
    }
}
