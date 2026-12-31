package com.pixelisland.app

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.logic.CallLabels
import com.pixelisland.app.logic.NotificationCandidate
import com.pixelisland.app.logic.NotificationFilter
import com.pixelisland.app.logic.NotificationVerdict
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.CallStatus
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.NotificationAction
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.system.AppLookup
import com.pixelisland.app.system.MediaSessions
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

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        sessions.start()
        // Po restarcie usługi odzyskujemy trwającą rozmowę i nawigację, ale nie pokazujemy starych wiadomości.
        activeNotifications.orEmpty().forEach { handle(it, currentRanking, restoring = true) }
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        sessions.stop()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        handle(sbn, rankingMap, restoring = false)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        filter.forget(sbn.key)
        IslandRepository.onNotificationRemoved(sbn.key)
    }

    private fun handle(sbn: StatusBarNotification, ranking: RankingMap?, restoring: Boolean) {
        if (sbn.packageName == packageName) return
        val notification = sbn.notification ?: return
        when {
            isCall(sbn, notification) -> IslandRepository.setCall(readCall(sbn, notification))
            isNavigation(sbn, notification) -> readNavigation(sbn, notification)?.let(IslandRepository::setNavigation)
            else -> handleMessage(sbn, notification, ranking, restoring)
        }
    }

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
        if (verdict == NotificationVerdict.IGNORE || restoring) return

        val appName = apps.label(sbn.packageName)
        IslandRepository.postNotification(
            NotificationInfo(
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
                autoCancel = notification.flags and Notification.FLAG_AUTO_CANCEL != 0,
            ),
            show = verdict == NotificationVerdict.SHOW,
        )
    }

    /** Przyciski, które da się wykonać jednym dotknięciem (bez pola do wpisywania odpowiedzi). */
    private fun quickActions(notification: Notification): List<NotificationAction> =
        notification.actions.orEmpty()
            .filter { it.remoteInputs.isNullOrEmpty() && it.actionIntent != null && !it.title.isNullOrBlank() }
            .take(2)
            .map { NotificationAction(it.title.toString(), it.actionIntent) }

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
