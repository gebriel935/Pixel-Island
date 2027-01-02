package com.pixelisland.app.data

import android.content.Context
import android.content.SharedPreferences
import com.pixelisland.app.model.IslandAppearance
import com.pixelisland.app.model.IslandOptions
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.ReminderInfo
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Minutnik w pamięci telefonu: działający ma godzinę końca [endsAt], a wstrzymany [pausedRemainingMs]. */
data class SavedTimer(
    val totalMs: Long,
    val endsAt: Long = 0L,
    val pausedRemainingMs: Long = 0L,
    val label: String = "",
)

/** Zapis ustawień, historii i minutników. Klucze z wersji 0.1.x są zachowane, więc aktualizacja ich nie gubi. */
class IslandPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("pixel_island_prefs", Context.MODE_PRIVATE)

    init {
        migrateFromFirstVersion()
        migrateFromSecondVersion()
        followPhoneOnLockScreen()
    }

    fun loadAppearance(): IslandAppearance {
        val d = IslandAppearance()
        return IslandAppearance(
            collapsedWidth = prefs.getInt("collapsedWidthDp", d.collapsedWidth),
            collapsedHeight = prefs.getInt("collapsedHeightDp", d.collapsedHeight),
            expandedWidth = prefs.getInt("expandedWidthDp", d.expandedWidth),
            cameraGap = prefs.getInt("cameraDeadZoneDp", d.cameraGap),
            cornerRadius = prefs.getInt("cornerRadiusDp", d.cornerRadius),
            borderWidth = prefs.getFloat("borderWidthDp", d.borderWidth),
            alignToCamera = prefs.getBoolean("alignToCamera", d.alignToCamera),
            offsetX = prefs.getInt("offsetXDp", d.offsetX),
            offsetY = prefs.getInt("offsetYDp", d.offsetY),
            bounce = prefs.getInt("springBounceLevel", d.bounce),
            accent = prefs.getLong("accentColorHex", d.accent),
        )
    }

    fun saveAppearance(value: IslandAppearance) {
        prefs.edit()
            .putInt("collapsedWidthDp", value.collapsedWidth)
            .putInt("collapsedHeightDp", value.collapsedHeight)
            .putInt("expandedWidthDp", value.expandedWidth)
            .putInt("cameraDeadZoneDp", value.cameraGap)
            .putInt("cornerRadiusDp", value.cornerRadius)
            .putFloat("borderWidthDp", value.borderWidth)
            .putBoolean("alignToCamera", value.alignToCamera)
            .putInt("offsetXDp", value.offsetX)
            .putInt("offsetYDp", value.offsetY)
            .putInt("springBounceLevel", value.bounce)
            .putLong("accentColorHex", value.accent)
            .apply()
    }

    fun loadOptions(): IslandOptions {
        val d = IslandOptions()
        return IslandOptions(
            enabled = prefs.getBoolean("islandEnabled", d.enabled),
            media = prefs.getBoolean("enableMediaModule", d.media),
            artworkAccent = prefs.getBoolean("enableSpotifyAutoAccent", d.artworkAccent),
            notifications = prefs.getBoolean("enableNotificationsModule", d.notifications),
            expandOnNotification = prefs.getBoolean("autoExpandOnNotification", d.expandOnNotification),
            calls = prefs.getBoolean("enableCallModule", d.calls),
            navigation = prefs.getBoolean("enableNavigationModule", d.navigation),
            headphones = prefs.getBoolean("enableBluetoothModule", d.headphones),
            charging = prefs.getBoolean("enableBatteryModule", d.charging),
            haptics = prefs.getBoolean("enableHapticFeedback", d.haptics),
            batteryWhenIdle = prefs.getBoolean("batteryWhenIdle", d.batteryWhenIdle),
            hideInLandscape = prefs.getBoolean("hideInLandscape", d.hideInLandscape),
            hideContentWhenLocked = prefs.getBoolean("hideContentWhenLocked", d.hideContentWhenLocked),
            keepHistory = prefs.getBoolean("keepHistory", d.keepHistory),
            liveActivities = prefs.getBoolean("liveActivities", d.liveActivities),
            downloads = prefs.getBoolean("downloads", d.downloads),
            torch = prefs.getBoolean("torch", d.torch),
            soundModes = prefs.getBoolean("soundModes", d.soundModes),
            volume = prefs.getBoolean("volume", d.volume),
            unlock = prefs.getBoolean("unlock", d.unlock),
            secondIsland = prefs.getBoolean("secondIsland", d.secondIsland),
            holdToExpand = prefs.getBoolean("holdToExpand", d.holdToExpand),
            hideSystemPopups = prefs.getBoolean("hideSystemPopups", d.hideSystemPopups),
            calendar = prefs.getBoolean("calendar", d.calendar),
        )
    }

    fun saveOptions(value: IslandOptions) {
        prefs.edit()
            .putBoolean("islandEnabled", value.enabled)
            .putBoolean("enableMediaModule", value.media)
            .putBoolean("enableSpotifyAutoAccent", value.artworkAccent)
            .putBoolean("enableNotificationsModule", value.notifications)
            .putBoolean("autoExpandOnNotification", value.expandOnNotification)
            .putBoolean("enableCallModule", value.calls)
            .putBoolean("enableNavigationModule", value.navigation)
            .putBoolean("enableBluetoothModule", value.headphones)
            .putBoolean("enableBatteryModule", value.charging)
            .putBoolean("enableHapticFeedback", value.haptics)
            .putBoolean("batteryWhenIdle", value.batteryWhenIdle)
            .putBoolean("hideInLandscape", value.hideInLandscape)
            .putBoolean("hideContentWhenLocked", value.hideContentWhenLocked)
            .putBoolean("keepHistory", value.keepHistory)
            .putBoolean("liveActivities", value.liveActivities)
            .putBoolean("downloads", value.downloads)
            .putBoolean("torch", value.torch)
            .putBoolean("soundModes", value.soundModes)
            .putBoolean("volume", value.volume)
            .putBoolean("unlock", value.unlock)
            .putBoolean("secondIsland", value.secondIsland)
            .putBoolean("holdToExpand", value.holdToExpand)
            .putBoolean("hideSystemPopups", value.hideSystemPopups)
            .putBoolean("calendar", value.calendar)
            .apply()
    }

    fun loadHistory(): List<NotificationInfo> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                NotificationInfo(
                    key = item.optString("key"),
                    packageName = item.optString("packageName"),
                    appName = item.optString("appName"),
                    title = item.optString("title"),
                    text = item.optString("text"),
                    timestamp = item.optLong("timestamp"),
                )
            }
        } catch (_: JSONException) {
            prefs.edit().remove(KEY_HISTORY).apply()
            emptyList()
        }
    }

    fun saveHistory(items: List<NotificationInfo>) {
        if (items.isEmpty()) {
            prefs.edit().remove(KEY_HISTORY).apply()
            return
        }
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("key", item.key)
                    .put("packageName", item.packageName)
                    .put("appName", item.appName)
                    .put("title", item.title)
                    .put("text", item.text)
                    .put("timestamp", item.timestamp),
            )
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    /** Kolejność ulubionych ma znaczenie, a zbiór w ustawieniach jej nie trzyma. */
    fun loadFavorites(): List<String> =
        prefs.getString(KEY_FAVORITES, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    fun saveFavorites(packages: List<String>) {
        prefs.edit().putString(KEY_FAVORITES, packages.joinToString("\n")).apply()
    }

    fun loadSet(key: String): Set<String> = prefs.getStringSet(key, null)?.toSet().orEmpty()

    fun saveSet(key: String, value: Set<String>) {
        prefs.edit().putStringSet(key, value.toSet()).apply()
    }

    /** Minutniki przeżywają restart procesu: zapisujemy godzinę zakończenia, a nie licznik. */
    fun saveTimers(timers: List<SavedTimer>) = saveList(KEY_TIMERS, timers) {
        JSONObject().put("total", it.totalMs).put("end", it.endsAt).put("paused", it.pausedRemainingMs).put("label", it.label)
    }

    fun loadTimers(): List<SavedTimer> {
        // Do wersji 1.0.0-beta3 był jeden minutnik pod własnymi kluczami.
        val oldEnd = prefs.getLong(KEY_TIMER_END, 0L)
        val oldTotal = prefs.getLong(KEY_TIMER_TOTAL, 0L)
        if (oldEnd > 0L && oldTotal > 0L) {
            saveTimers(listOf(SavedTimer(oldTotal, endsAt = oldEnd)))
            prefs.edit().remove(KEY_TIMER_END).remove(KEY_TIMER_TOTAL).apply()
        }
        return loadList(KEY_TIMERS) {
            SavedTimer(it.getLong("total"), it.optLong("end"), it.optLong("paused"), it.optString("label"))
        }
    }

    fun saveReminders(reminders: List<ReminderInfo>) = saveList(KEY_REMINDERS, reminders) {
        JSONObject().put("id", it.id).put("text", it.text).put("at", it.at)
    }

    fun loadReminders(): List<ReminderInfo> =
        loadList(KEY_REMINDERS) { ReminderInfo(it.getInt("id"), it.getString("text"), it.getLong("at")) }

    /** Stoper: [startedAt] to godzina startu albo 0, gdy jest wstrzymany. */
    fun saveStopwatch(startedAt: Long, accumulatedMs: Long, laps: List<Long>) {
        if (startedAt == 0L && accumulatedMs == 0L) return prefs.edit().remove(KEY_STOPWATCH).apply()
        val numbers = listOf(startedAt, accumulatedMs) + laps
        prefs.edit().putString(KEY_STOPWATCH, numbers.joinToString(",")).apply()
    }

    fun loadStopwatch(): Triple<Long, Long, List<Long>>? {
        val numbers = prefs.getString(KEY_STOPWATCH, null)?.split(',')?.mapNotNull { it.toLongOrNull() } ?: return null
        return if (numbers.size >= 2) Triple(numbers[0], numbers[1], numbers.drop(2)) else null
    }

    private fun <T> saveList(key: String, items: List<T>, write: (T) -> JSONObject) {
        if (items.isEmpty()) return prefs.edit().remove(key).apply()
        val array = JSONArray()
        items.forEach { array.put(write(it)) }
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun <T> loadList(key: String, read: (JSONObject) -> T): List<T> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { read(array.getJSONObject(it)) }
        } catch (_: JSONException) {
            prefs.edit().remove(key).apply()
            emptyList()
        }
    }

    /** Kiedy użytkownik wyczyścił historię: starsze powiadomienia już do niej nie wracają. */
    var historyClearedAt: Long
        get() = prefs.getLong(KEY_HISTORY_CLEARED, 0L)
        set(value) = prefs.edit().putLong(KEY_HISTORY_CLEARED, value).apply()

    /** Godzina uciszenia muzyki; 0, gdy nic nie jest ustawione. Też przeżywa restart procesu. */
    var musicSleepEnd: Long
        get() = prefs.getLong(KEY_MUSIC_SLEEP, 0L)
        set(value) = prefs.edit().putLong(KEY_MUSIC_SLEEP, value).apply()

    /**
     * Wersja 0.1.x zapisywała komplet wymiarów przy każdej zmianie, także nietkniętych. Usuwamy
     * te równe dawnym domyślnym, żeby zadziałały nowe. Własne położenie użytkownika zostaje.
     */
    private fun migrateFromFirstVersion() {
        if (prefs.getInt(KEY_VERSION, 1) >= 2) return
        val editor = prefs.edit()
        val movedByHand = prefs.getInt("offsetXDp", 0) != 0 || prefs.getInt("offsetYDp", 10) != 10
        editor.putBoolean("alignToCamera", !movedByHand)
        mapOf(
            "collapsedWidthDp" to 132, "collapsedHeightDp" to 36, "expandedWidthDp" to 364,
            "cameraDeadZoneDp" to 30, "cornerRadiusDp" to 28,
        ).forEach { (key, oldDefault) ->
            if (prefs.getInt(key, oldDefault) == oldDefault) editor.remove(key)
        }
        if (prefs.getFloat("borderWidthDp", 1.5f) == 1.5f) editor.remove("borderWidthDp")
        if (prefs.getLong("accentColorHex", 0xFF64B5F6L) == 0xFF64B5F6L) editor.remove("accentColorHex")
        editor.remove("expandedHeightDp").remove("glowAlpha")
        editor.remove("enableTimerModule").remove("enableStopwatchModule")
        editor.putInt(KEY_VERSION, 2).apply()
    }

    /** Wersja 0.3 ma nowe proporcje. Rozmiary, których użytkownik nie ruszał, przechodzą na nowe domyślne. */
    private fun migrateFromSecondVersion() {
        if (prefs.getInt(KEY_VERSION, 1) >= 3) return
        val editor = prefs.edit()
        mapOf(
            "collapsedWidthDp" to 104, "collapsedHeightDp" to 34, "expandedWidthDp" to 372, "cornerRadiusDp" to 38,
        ).forEach { (key, oldDefault) ->
            if (prefs.getInt(key, oldDefault) == oldDefault) editor.remove(key)
        }
        editor.putInt(KEY_VERSION, 3).apply()
    }

    /** Ukrywanie na blokadzie było domyślnie włączone i nie patrzyło na ustawienia telefonu. Teraz decyduje telefon. */
    private fun followPhoneOnLockScreen() {
        if (prefs.getInt(KEY_VERSION, 1) >= 4) return
        prefs.edit().remove("hideContentWhenLocked").putInt(KEY_VERSION, 4).apply()
    }

    companion object {
        const val KEY_MUTED = "mutedPackages"
        const val KEY_KNOWN_APPS = "knownPackages"
        private const val KEY_FAVORITES = "favoriteApps"
        const val KEY_QUIETED_CHANNELS = "quietedChannels"
        const val KEY_KEPT_CHANNELS = "keptChannels"
        private const val KEY_HISTORY_CLEARED = "historyClearedAt"
        private const val KEY_HISTORY = "recent_notifications"
        private const val KEY_TIMER_END = "timerEndsAt"
        private const val KEY_TIMER_TOTAL = "timerTotalMs"
        private const val KEY_TIMERS = "timers"
        private const val KEY_REMINDERS = "reminders"
        private const val KEY_STOPWATCH = "stopwatch"
        private const val KEY_MUSIC_SLEEP = "musicSleepEndsAt"
        private const val KEY_VERSION = "settingsVersion"
    }
}
