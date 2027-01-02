package com.pixelisland.app.island

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.logic.ReminderTime
import com.pixelisland.app.logic.reminderTimes
import com.pixelisland.app.model.IslandState
import java.time.ZonedDateTime

/** Pisanie przypomnienia: najpierw treść, a dotknięcie pory od razu je zapisuje. */
@Composable
internal fun ReminderPanel(state: IslandState, actions: IslandActions) {
    var text by remember { mutableStateOf(TextFieldValue()) }
    val keyboard = LocalSoftwareKeyboardController.current
    val ready = text.text.isNotBlank()

    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelTop(state, stringResource(R.string.reminder), "")
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Icons.Rounded.Close, stringResource(R.string.cancel), actions::cancelReminder, size = 38.dp, iconSize = 21.dp)
            Spacer(Modifier.width(6.dp))
            ReplyField(
                value = text,
                hint = stringResource(R.string.reminder_hint),
                onChange = { text = it },
                onSend = { keyboard?.hide() },
                onCancel = actions::cancelReminder,
                modifier = Modifier.weight(1f),
                imeAction = ImeAction.Done,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()).padding(horizontal = Side),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            reminderTimes(ZonedDateTime.now()).forEach { (time, _) ->
                TextButtonPill(
                    reminderTimeLabel(time),
                    {
                        // Liczymy jeszcze raz, bo pisanie trwa, a „za 10 min” liczy się od dotknięcia.
                        reminderTimes(ZonedDateTime.now()).firstOrNull { it.first == time }
                            ?.let { actions.addReminder(text.text, it.second.toInstant().toEpochMilli()) }
                    },
                    container = if (ready) IslandColors.Blue else IslandColors.Raised,
                    content = if (ready) IslandColors.Text else IslandColors.TextMuted,
                )
            }
        }
    }
}

@Composable
internal fun reminderTimeLabel(time: ReminderTime): String = when (time) {
    ReminderTime.TEN_MINUTES -> stringResource(R.string.minutes_short, 10)
    ReminderTime.ONE_HOUR -> stringResource(R.string.one_hour)
    ReminderTime.EVENING -> stringResource(R.string.reminder_evening)
    ReminderTime.TOMORROW -> stringResource(R.string.reminder_tomorrow)
}
