package com.pixelisland.app

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.logic.CallLabels
import com.pixelisland.app.logic.NotificationCandidate
import com.pixelisland.app.logic.NotificationFilter
import com.pixelisland.app.logic.NotificationVerdict
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.CallStatus
import com.pixelisland.app.model.LiveInfo
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.NotificationAction
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.ReplyTarget
import com.pixelisland.app.system.AppLookup
import com.pixelisland.app.system.LockMonitor
import com.pixelisland.app.system.MediaSessions
import com.pixelisland.app.system.PopupSilencer
import com.pixelisland.app.system.ReminderNotifier
import com.pixelisland.app.system.toSmallBitmap

/**
 * Odbiera powiadomienia i rozdziela je na rozmowy, nawigację i zwykłe wiadomości.
 * Daje też dostęp do odtwarzaczy muzyki. Nazwa klasy zostaje z wersji 0.1.x,
 * żeby aktualizacja nie odebrała przyznanego już dostępu do powiadomień.
 */
class MediaNotificationListener : NotificationListenerService() {

    private val apps by lazy { AppLookup(this) }
    private val sessions by lazy {
        MediaSessions(this, ComponentName(this, MediaNotificationListener::class.java), apps)
    }
    private val filter = NotificationFilter()
    private val popups by lazy { PopupSilencer(this) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        sessions.start()
        // Po restarcie usługi odzyskujemy trwającą rozmowę i nawigację, ale nie pokazujemy starych wiadomości.
        val active = activeNotifications.orEmpty()
        IslandRepository.keepNotifications(active.map { it.key }.toSet())
        active.forEach { handle(it, currentRanking, restoring = true) }
        popups.sync()
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        sessions.stop()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        handle(sbn, rankingMap, restoring = false)
        popups.onPosted(sbn, rankingMap)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        filter.forget(sbn.key)
        IslandRepository.onNotificationRemoved(sbn.key)
    }

    /** Po zmianie ustawienia „Ukryj systemowe dymki”. */
    fun syncPopups() = popups.sync()

    /**
     * Aplikacje często wysyłają to samo powiadomienie jeszcze raz i unieważniają poprzednie odnośniki. Zapamiętany
     * przestaje wtedy działać, więc przed użyciem bierzemy aktualny prosto z telefonu.
     */
    fun refreshed(info: NotificationInfo): NotificationInfo {
        if (info.isSample) return info
        val notification = try {
            getActiveNotifications(arrayOf(info.key))?.firstOrNull()?.notification
        } catch (e: SecurityException) {
            Log.w(TAG, "Nie można odczytać powiadomienia", e)
            null
        } ?: return info
        return info.copy(
            contentIntent = notification.contentIntent ?: info.contentIntent,
            actions = quickActions(notification).ifEmpty { info.actions },
            reply = replyTarget(notification) ?: info.reply,
            autoCancel = notification.flags and Notification.FLAG_AUTO_CANCEL != 0,
        )
    }

    /** Telefon sam chowa powiadomienie i sam je przywraca, także po restarcie. @return czy się udało */
    fun snooze(key: String, durationMs: Long): Boolean = try {
        snoozeNotification(key, durationMs)
        true
    } catch (e: SecurityException) {
        Log.w(TAG, "Nie można odłożyć powiadomienia", e)
        false
    }

    private fun handle(sbn: StatusBarNotification, ranking: RankingMap?, restoring: Boolean) {
        val notification = sbn.notification ?: return
        // Z własnych powiadomień na wyspę trafiają tylko przypomnienia; alarm minutnika ma tam osobne miejsce.
        if (sbn.packageName == packageName && notification.channelId != ReminderNotifier.CHANNEL_ID) return
        when {
            isCall(sbn, notification) -> IslandRepository.setCall(readCall(sbn, notification))
            isNavigation(sbn, notification) -> readNavigation(sbn, notification)?.let(IslandRepository::setNavigation)
            else -> {
                LockMonitor.refresh(this)
                val live = readLive(sbn, notification, ranking)
                if (live != null) {
                    IslandRepository.setLive(live)
                } else {
                    // Zakończone pobieranie zmienia się w zwykłe powiadomienie pod tym samym kluczem.
                    IslandRepository.removeLive(sbn.key)
                    handleMessage(sbn, notification, ranking, restoring)
                }
            }
        }
    }

    // --- Aktywności na żywo ---

    /**
     * Aktywność na żywo to trwające powiadomienie, które aplikacja sama tak oznaczyła (Android 16+),
     * albo takie, które pokazuje postęp lub zegar. Odtwarzacze mają własną obsługę.
     */
    private fun readLive(sbn: StatusBarNotification, notification: Notification, ranking: RankingMap?): LiveInfo? {
        val extras = notification.extras
        val template = extras.text(Notification.EXTRA_TEMPLATE)
        if (sbn.packageName == "android" || template.contains("MediaStyle") ||
            notification.category == Notification.CATEGORY_TRANSPORT ||
            notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        ) {
            return null
        }
        val promoted = notification.flags and FLAG_PROMOTED_ONGOING != 0 || template.contains("ProgressStyle")
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val hasProgress = max > 0 && !extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val progress = if (hasProgress) {
            (extras.getInt(Notification.EXTRA_PROGRESS, 0).toFloat() / max).coerceIn(0f, 1f)
        } else {
            null
        }
        val hasClock = sbn.isOngoing && extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        if (!promoted && !hasProgress && !hasClock) return null
        if (!promoted && !sbn.isOngoing && progress == 1f) return null

        val appName = apps.label(sbn.packageName)
        return LiveInfo(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = extras.text(Notification.EXTRA_TITLE).ifBlank { appName },
            text = extras.text(Notification.EXTRA_TEXT).ifBlank { extras.text(Notification.EXTRA_SUB_TEXT) },
            shortText = shortText(notification).take(8),
            progress = progress,
            clockBase = if (hasClock) notification.`when` else 0L,
            clockCountsDown = extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false),
            isPromoted = promoted,
            icon = apps.icon(sbn.packageName),
            contentIntent = notification.contentIntent,
            actions = quickActions(notification),
            postedAt = sbn.postTime,
            hiddenOnLock = hiddenOnLock(sbn.key, notification, ranking),
        )
    }

    /** Tekst na pasek stanu z Androida 16. Projekt kompiluje się z Androidem 15, stąd wywołanie po nazwie. */
    private fun shortText(notification: Notification): String = try {
        if (Build.VERSION.SDK_INT >= 36) {
            Notification::class.java.getMethod("getShortCriticalText").invoke(notification) as? String
        } else {
            null
        }
    } catch (_: ReflectiveOperationException) {
        null
    }.orEmpty().trim()

    // --- Wiadomości ---

    private fun handleMessage(
        sbn: StatusBarNotification,
        notification: Notification,
        rankingMap: RankingMap?,
        restoring: Boolean,
    ) {
        val extras = notification.extras
        val conversation = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        val lastMessage = conversation?.messages?.lastOrNull()
        // Wiadomość bez nadawcy to nasza własna odpowiedź, więc nie ma o czym powiadamiać.
        if (conversation != null && lastMessage != null && lastMessage.person == null) return
        val sender = lastMessage?.person?.name?.toString()
        val group = conversation?.conversationTitle?.toString()

        val title = when {
            sender != null && !group.isNullOrBlank() -> "$sender • $group"
            sender != null -> sender
            else -> extras.text(Notification.EXTRA_TITLE)
        }
        val text = lastMessage?.text?.toString()
            ?: extras.text(Notification.EXTRA_TEXT).ifBlank { extras.text(Notification.EXTRA_BIG_TEXT) }

        val ranking = Ranking()
        val ranked = rankingMap?.getRanking(sbn.key, ranking) == true
        val verdict = filter.judge(
            NotificationCandidate(
                key = sbn.key,
                packageName = sbn.packageName,
                title = title,
                text = text,
                isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
                isOngoing = sbn.isOngoing,
                isMessage = conversation != null || notification.category in MESSAGE_CATEGORIES,
                isBackgroundKind = notification.category in BACKGROUND_CATEGORIES ||
                    extras.text(Notification.EXTRA_TEMPLATE).contains("MediaStyle"),
                hasProgress = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0 ||
                    extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false),
                alertsOnlyOnce = notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0,
                isSilent = ranked && ranking.importance < IMPORTANCE_DEFAULT,
                blockedByDoNotDisturb = ranked && !ranking.matchesInterruptionFilter(),
            ),
            mutedPackages = IslandRepository.mutedPackages.value,
        )
        if (verdict == NotificationVerdict.IGNORE) return

        val appName = apps.label(sbn.packageName)
        val info = NotificationInfo(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = title.ifBlank { appName },
            text = text.take(MAX_TEXT),
            timestamp = sbn.postTime,
            picture = lastMessage?.person?.icon?.toIcon(this)?.toSmallBitmap(this)
                ?: notification.getLargeIcon()?.toSmallBitmap(this),
            appIcon = apps.icon(sbn.packageName),
            contentIntent = notification.contentIntent,
            actions = quickActions(notification),
            reply = replyTarget(notification),
            smartReplies = if (ranked) ranking.smartReplies.map { it.toString() }.take(3) else emptyList(),
            autoCancel = notification.flags and Notification.FLAG_AUTO_CANCEL != 0,
            hiddenOnLock = hiddenOnLock(sbn.key, notification, rankingMap),
        )
        if (restoring) {
            IslandRepository.rememberNotification(info)
        } else {
            IslandRepository.postNotification(info, show = verdict == NotificationVerdict.SHOW)
        }
    }

    /**
     * Czy telefon ukrywa treść tego powiadomienia na ekranie blokady. Ranking zna ustawienia aplikacji
     * i kanału, a ogólne ustawienie telefonu trzeba sprawdzić osobno. Gdy czegoś nie wiadomo, bezpieczniej ukryć.
     */
    private fun hiddenOnLock(key: String, notification: Notification, rankingMap: RankingMap?): Boolean {
        val ranking = Ranking()
        val known = rankingMap?.getRanking(key, ranking) == true
        val visibility = if (known) ranking.lockscreenVisibilityOverride else Notification.VISIBILITY_PRIVATE
        val hidden = visibility == Notification.VISIBILITY_PRIVATE || visibility == Notification.VISIBILITY_SECRET ||
            notification.visibility == Notification.VISIBILITY_SECRET ||
            (notification.visibility != Notification.VISIBILITY_PUBLIC && !phoneShowsPrivateContent())
        Log.i(TAG, "Powiadomienie: na blokadzie ${if (hidden) "ukryte" else "jawne"}")
        return hidden
    }

    /** Ustawienie „Powiadomienia na ekranie blokady”: czy telefon pokazuje tam całą treść. */
    private fun phoneShowsPrivateContent(): Boolean = try {
        Settings.Secure.getInt(contentResolver, "lock_screen_allow_private_notifications", 0) != 0
    } catch (e: SecurityException) {
        Log.w(TAG, "Nie można odczytać ustawienia ekranu blokady", e)
        false
    }

    /** Przyciski, które da się wykonać jednym dotknięciem (bez pola do wpisywania odpowiedzi). */
    private fun quickActions(notification: Notification): List<NotificationAction> =
        notification.actions.orEmpty()
            .filter { it.remoteInputs.isNullOrEmpty() && it.actionIntent != null && !it.title.isNullOrBlank() }
            .take(2)
            .map { NotificationAction(it.title.toString(), it.actionIntent) }

    private fun replyTarget(notification: Notification): ReplyTarget? =
        notification.actions.orEmpty().firstNotNullOfOrNull { action ->
            val inputs = action.remoteInputs.orEmpty().toList()
            if (action.actionIntent != null && inputs.any { it.allowFreeFormInput }) {
                ReplyTarget(action.actionIntent, inputs)
            } else {
                null
            }
        }

    // --- Rozmowy ---

    /**
     * Rozmowa to powiadomienie z kategorią lub stylem rozmowy, które faktycznie trwa albo dzwoni.
     * Nieodebrane połączenie ma inną kategorię i trafia do zwykłych powiadomień.
     */
    private fun isCall(sbn: StatusBarNotification, notification: Notification): Boolean {
        val extras = notification.extras
        val looksLikeCall = notification.category == Notification.CATEGORY_CALL ||
            extras.containsKey(EXTRA_CALL_TYPE) ||
            extras.text(Notification.EXTRA_TEMPLATE).contains("CallStyle")
        return looksLikeCall && (sbn.isOngoing || notification.fullScreenIntent != null)
    }

    private fun readCall(sbn: StatusBarNotification, notification: Notification): CallInfo {
        val extras = notification.extras
        val labelled = notification.actions.orEmpty().filter { it.actionIntent != null }
        val answer = extras.intent(EXTRA_ANSWER)
            ?: labelled.firstOrNull { CallLabels.isAnswer(it.title?.toString().orEmpty()) }?.actionIntent
        val decline = extras.intent(EXTRA_DECLINE)
            ?: extras.intent(EXTRA_HANG_UP)
            ?: labelled.firstOrNull { CallLabels.isDecline(it.title?.toString().orEmpty()) }?.actionIntent
        val incoming = when (extras.getInt(EXTRA_CALL_TYPE, 0)) {
            CALL_TYPE_INCOMING, CALL_TYPE_SCREENING -> true
            CALL_TYPE_ONGOING -> false
            else -> answer != null
        }
        val showsClock = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        return CallInfo(
            key = sbn.key,
            status = if (incoming) CallStatus.INCOMING else CallStatus.ONGOING,
            callerName = extras.text(Notification.EXTRA_TITLE).ifBlank { getString(R.string.call_unknown) },
            appName = apps.label(sbn.packageName),
            avatar = notification.getLargeIcon()?.toSmallBitmap(this),
            startedAt = if (!incoming && showsClock) notification.`when` else 0L,
            contentIntent = notification.contentIntent ?: notification.fullScreenIntent,
            answerIntent = answer,
            declineIntent = decline,
        )
    }

    // --- Nawigacja ---

    private fun isNavigation(sbn: StatusBarNotification, notification: Notification): Boolean =
        notification.category == Notification.CATEGORY_NAVIGATION ||
            (sbn.packageName == GOOGLE_MAPS && sbn.isOngoing)

    private fun readNavigation(sbn: StatusBarNotification, notification: Notification): NavigationInfo? {
        val extras = notification.extras
        val title = extras.text(Notification.EXTRA_TITLE)
        val text = extras.text(Notification.EXTRA_TEXT).ifBlank { extras.text(Notification.EXTRA_BIG_TEXT) }
        if (title.isBlank() && text.isBlank()) return null
        // Mapy podają raz „250 m” + „Skręć w prawo…”, a raz odwrotnie.
        val distanceFirst = title.length <= 14 && title.any(Char::isDigit) && text.isNotBlank()
        return NavigationInfo(
            key = sbn.key,
            instruction = if (distanceFirst) text else title.ifBlank { text },
            distance = if (distanceFirst) title else text.takeIf { it.length <= 14 && it.any(Char::isDigit) }.orEmpty(),
            summary = extras.text(Notification.EXTRA_SUB_TEXT),
            packageName = sbn.packageName,
            maneuver = notification.getLargeIcon()?.toSmallBitmap(this),
            contentIntent = notification.contentIntent,
        )
    }

    companion object {
        /** Działająca usługa; pozwala schować powiadomienie po otwarciu go z wyspy. */
        var instance: MediaNotificationListener? = null
            private set

        // Android 16: Notification.FLAG_PROMOTED_ONGOING.
        private const val FLAG_PROMOTED_ONGOING = 0x00040000

        private const val TAG = "PixelIsland"
        private const val GOOGLE_MAPS = "com.google.android.apps.maps"
        private const val MAX_TEXT = 400
        private const val IMPORTANCE_DEFAULT = 3

        // Pola stylu rozmowy z Androida 12+ (Notification.CallStyle).
        private const val EXTRA_CALL_TYPE = "android.callType"
        private const val EXTRA_ANSWER = "android.answerIntent"
        private const val EXTRA_DECLINE = "android.declineIntent"
        private const val EXTRA_HANG_UP = "android.hangUpIntent"
        private const val CALL_TYPE_INCOMING = 1
        private const val CALL_TYPE_ONGOING = 2
        private const val CALL_TYPE_SCREENING = 3

        private val MESSAGE_CATEGORIES = setOf(
            Notification.CATEGORY_MESSAGE,
            Notification.CATEGORY_EMAIL,
            Notification.CATEGORY_SOCIAL,
            Notification.CATEGORY_EVENT,
            Notification.CATEGORY_REMINDER,
            Notification.CATEGORY_ALARM,
        )
        private val BACKGROUND_CATEGORIES = setOf(
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_SYSTEM,
        )
    }
}

private fun Bundle.text(key: String): String = getCharSequence(key)?.toString()?.trim().orEmpty()

private fun Bundle.intent(key: String): PendingIntent? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelable(key, PendingIntent::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelable<Parcelable>(key) as? PendingIntent
    }
