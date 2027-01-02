package com.pixelisland.app.island

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Event
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.model.CalendarInfo
import com.pixelisland.app.model.IslandState
import java.util.Date

/** Odliczanie do najbliższego wydarzenia z kalendarza. */
internal object CalendarFeature : IslandFeature {
    override val title = R.string.calendar
    override val icon = Icons.Rounded.Event

    override fun extraWidth(state: IslandState) = 66

    @Composable
    override fun Compact(state: IslandState, accent: Color) {
        CameraRow(
            state.appearance.collapsedHeight.dp, state.appearance.cameraGap.dp,
            start = { SmallIcon(icon, IslandColors.Red) },
            end = { Label(remaining(state.calendar), IslandColors.Red) },
        )
    }

    @Composable
    override fun Circle(state: IslandState, accent: Color, size: Dp) {
        SmallIcon(icon, IslandColors.Red)
    }

    @Composable
    override fun Panel(state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
        val event = state.calendar
        PicturePanel(
            state, width,
            topStart = startTime(event),
            topEnd = remaining(event),
            picture = { Picture(null, icon, PictureSize, CircleShape) },
            modifier = Modifier.pressable { actions.openEvent(event) }.padding(bottom = 22.dp),
        ) {
            OneLine(eventTitle(state))
            if (event.location.isNotEmpty() && !state.hidesEvent) OneLine(event.location, color = IslandColors.TextMuted)
        }
    }
}

/** Na zablokowanym telefonie tytuł i miejsce są zawsze ukryte, bo kalendarz nie mówi, co wolno tam pokazać. */
private val IslandState.hidesEvent: Boolean get() = hidesContent(hiddenByPhone = true)

@Composable
private fun eventTitle(state: IslandState): String =
    state.calendar.title.takeUnless { it.isEmpty() || state.hidesEvent } ?: stringResource(R.string.event)

@Composable
private fun startTime(event: CalendarInfo): String =
    DateFormat.getTimeFormat(LocalContext.current).format(Date(event.beginAt))

@Composable
private fun remaining(event: CalendarInfo): String {
    val now by rememberNow(true, 1_000L, System::currentTimeMillis)
    // W górę, żeby „1 min” znikło dopiero w chwili rozpoczęcia.
    val minutes = ((event.remainingAt(now) + 59_999L) / 60_000L).toInt()
    return if (minutes > 0) stringResource(R.string.minutes_short, minutes) else stringResource(R.string.now)
}

/** Wiersz w szybkim panelu: najbliższe wydarzenie z kolejnych 12 godzin. */
@Composable
internal fun NextEventRow(state: IslandState, actions: IslandActions) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable { actions.openEvent(state.calendar) }
            .padding(start = Side + 4.dp, end = Side + 4.dp, top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallIcon(CalendarFeature.icon, IslandColors.Red)
        Spacer(Modifier.width(8.dp))
        Label(startTime(state.calendar), IslandColors.TextMuted)
        Spacer(Modifier.width(8.dp))
        OneLine(eventTitle(state), Modifier.weight(1f))
    }
}
