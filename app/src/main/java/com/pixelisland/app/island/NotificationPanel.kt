package com.pixelisland.app.island

import android.text.format.DateFormat
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.shownNotification
import java.util.Date

@Composable
internal fun NotificationContent(
    notification: NotificationInfo,
    state: IslandState,
    width: Dp,
    maxLines: Int,
    topEnd: String = stringResource(R.string.now),
) {
    val hidden = state.hidesContent(notification.hiddenOnLock)
    PicturePanel(
        state, width,
        topStart = notification.appName,
        topEnd = topEnd,
        picture = { SenderPicture(notification, hidden) },
    ) {
        OneLine(if (hidden) notification.appName else notification.title)
        val text = if (hidden) stringResource(R.string.content_hidden) else notification.text
        if (text.isNotBlank()) {
            Text(
                text,
                style = IslandType.Body,
                color = IslandColors.Text.copy(alpha = 0.82f),
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Zdjęcie nadawcy z małą ikoną aplikacji w rogu. */
@Composable
private fun SenderPicture(notification: NotificationInfo, hidden: Boolean) {
    val person = notification.picture.takeUnless { hidden }
    Box(Modifier.size(PictureSize)) {
        Picture(person ?: notification.appIcon, Icons.Rounded.Notifications, PictureSize, CircleShape)
        if (person != null && notification.appIcon != null) {
            Picture(
                notification.appIcon,
                Icons.Rounded.Notifications,
                19.dp,
                CircleShape,
                Modifier.align(Alignment.BottomEnd).border(2.dp, IslandColors.Body, CircleShape),
            )
        }
    }
}

@Composable
internal fun NotificationIsland(
    notification: NotificationInfo,
    state: IslandState,
    width: Dp,
    actions: IslandActions,
    maxLines: Int = 2,
    inPanel: Boolean = false,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        NotificationContent(
            notification, state, width, maxLines,
            topEnd = if (inPanel) arrivalTime(notification) else stringResource(R.string.now),
        )
        val buttons = notification.actions.take(if (notification.canReply) 1 else 2)
        if (state.hidesContent(notification.hiddenOnLock)) return@Column
        if (inPanel && state.snoozing) {
            SnoozeChoices(notification, actions)
        } else if (inPanel || notification.canReply || buttons.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (notification.canReply) {
                    TextButtonPill(
                        stringResource(R.string.reply), actions::startReply, Modifier.weight(1f),
                        container = IslandColors.Blue,
                    )
                }
                buttons.forEach { action ->
                    TextButtonPill(action.label, { actions.runAction(notification, action) }, Modifier.weight(1f))
                }
                if (notification.canReply || buttons.isNotEmpty()) {
                    RoundButton(Icons.Rounded.Snooze, stringResource(R.string.snooze), actions::startSnooze)
                } else {
                    TextButtonPill(stringResource(R.string.snooze), actions::startSnooze, Modifier.weight(1f))
                }
            }
        }
    }
}

/** Na jak długo odłożyć. Po tym czasie telefon sam pokaże powiadomienie jeszcze raz. */
@Composable
private fun SnoozeChoices(notification: NotificationInfo, actions: IslandActions) {
    Row(
        Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            stringResource(R.string.minutes_short, 15) to 15 * 60_000L,
            stringResource(R.string.one_hour) to 60 * 60_000L,
        ).forEach { (label, durationMs) ->
            TextButtonPill(
                label, { actions.snooze(notification, durationMs) }, Modifier.weight(1f),
                container = IslandColors.Indigo.copy(alpha = 0.3f),
                content = IslandColors.Indigo,
            )
        }
        RoundButton(Icons.Rounded.Close, stringResource(R.string.cancel), actions::cancelSnooze)
    }
}

/** „teraz” albo godzina, o której przyszło. */
@Composable
private fun arrivalTime(notification: NotificationInfo): String {
    val fresh = System.currentTimeMillis() - notification.timestamp < 60_000L
    return if (fresh || notification.timestamp == 0L) {
        stringResource(R.string.now)
    } else {
        DateFormat.getTimeFormat(LocalContext.current).format(Date(notification.timestamp))
    }
}

/** Powiadomienie w otwartej wyspie: pełna treść albo pole odpowiedzi. */
@Composable
internal fun NotificationPanel(state: IslandState, width: Dp, actions: IslandActions) {
    val shown = state.shownNotification() ?: return
    if (state.replying) {
        ReplyIsland(shown, state, width, actions)
    } else {
        Box(Modifier.pressable { actions.openNotification(shown) }) {
            NotificationIsland(shown, state, width, actions, maxLines = 7, inPanel = true)
        }
    }
}
