package com.pixelisland.app.logic

/** Cechy powiadomienia potrzebne do decyzji, bez zależności od Androida (łatwe do testowania). */
data class NotificationCandidate(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val isGroupSummary: Boolean = false,
    val isOngoing: Boolean = false,
    val isMessage: Boolean = false,
    val isBackgroundKind: Boolean = false,
    val hasProgress: Boolean = false,
    val alertsOnlyOnce: Boolean = false,
    val isSilent: Boolean = false,
    val blockedByDoNotDisturb: Boolean = false,
)

enum class NotificationVerdict {
    /** Pomijamy zupełnie. */
    IGNORE,

    /** Tylko do historii, bez wyskakiwania. */
    STORE,

    /** Pokazujemy na wyspie. */
    SHOW,
}

/**
 * Decyduje, które powiadomienia zasługują na wyspę. Odsiewa paski postępu, usługi w tle,
 * powtórki tej samej treści i ciche powiadomienia, a także szanuje tryb Nie przeszkadzać.
 */
class NotificationFilter(private val memorySize: Int = 200) {

    private val lastContent = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>): Boolean =
            size > memorySize
    }

    fun judge(candidate: NotificationCandidate, mutedPackages: Set<String>): NotificationVerdict {
        if (candidate.packageName in mutedPackages) return NotificationVerdict.IGNORE
        if (candidate.isGroupSummary || candidate.isBackgroundKind || candidate.hasProgress) {
            return NotificationVerdict.IGNORE
        }
        if (candidate.title.isBlank() && candidate.text.isBlank()) return NotificationVerdict.IGNORE
        // Komunikatory potrafią oznaczać wiadomości jako trwające. Inne trwające to zwykle usługi w tle.
        if (candidate.isOngoing && !candidate.isMessage) return NotificationVerdict.IGNORE

        val content = candidate.title + "\n" + candidate.text
        val previous = lastContent.put(candidate.key, content)
        if (previous == content) return NotificationVerdict.IGNORE

        return when {
            previous != null && candidate.alertsOnlyOnce -> NotificationVerdict.STORE
            candidate.isSilent || candidate.blockedByDoNotDisturb -> NotificationVerdict.STORE
            else -> NotificationVerdict.SHOW
        }
    }

    /** Po usunięciu powiadomienia ta sama treść może się znowu pojawić. */
    fun forget(key: String) {
        lastContent.remove(key)
    }
}
