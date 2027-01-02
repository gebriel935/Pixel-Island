package com.pixelisland.app.island

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.logic.formatClock
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.IslandState

/** Rozmowa telefoniczna. */
internal object CallFeature : IslandFeature {
    override val title = R.string.call
    override val icon = Icons.Rounded.Call

    override fun extraWidth(state: IslandState) = 62

    @Composable
    override fun Compact(state: IslandState, accent: Color) {
        val now by rememberNow(true, 500L, System::currentTimeMillis)
        CameraRow(
            state.appearance.collapsedHeight.dp, state.appearance.cameraGap.dp,
            start = { SmallIcon(icon, IslandColors.Green) },
            end = { Label(formatClock(state.call.durationAt(now)), IslandColors.Green) },
        )
    }

    @Composable
    override fun Circle(state: IslandState, accent: Color, size: Dp) {
        SmallIcon(icon, IslandColors.Green)
    }

    @Composable
    override fun Panel(state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
        if (state.call.isActive) CallIsland(state, actions)
    }
}

@Composable
internal fun CallIsland(state: IslandState, actions: IslandActions) {
    val call = state.call
    val now by rememberNow(call.isOngoing, 500L, System::currentTimeMillis)
    WideRow(state) {
        Picture(call.avatar, Icons.Rounded.Person, 54.dp, CircleShape)
        Spacer(Modifier.width(12.dp))
        // Odstęp od góry trzyma dłuższe nazwisko poniżej otworu aparatu.
        Column(Modifier.weight(1f).padding(top = 14.dp)) {
            if (call.isOngoing) {
                OneLine(formatClock(call.durationAt(now)), color = IslandColors.Green, small = true)
            } else {
                OneLine(stringResource(R.string.call_incoming), color = IslandColors.TextMuted, small = true)
            }
            OneLine(call.callerName)
        }
        CallButtons(call, actions)
    }
}

/** Przyciski tylko wtedy, gdy telefon naprawdę pozwala odebrać lub odrzucić z powiadomienia. */
@Composable
private fun CallButtons(call: CallInfo, actions: IslandActions) {
    if (call.declineIntent != null || call.isSample) {
        Spacer(Modifier.width(10.dp))
        RoundButton(
            Icons.Rounded.CallEnd,
            stringResource(if (call.isIncoming) R.string.call_decline else R.string.call_end),
            { actions.decline(call) },
            size = 52.dp, iconSize = 28.dp, container = IslandColors.Red, content = Color.White,
        )
    }
    if (call.isIncoming && (call.answerIntent != null || call.isSample)) {
        Spacer(Modifier.width(12.dp))
        RoundButton(
            Icons.Rounded.Call,
            stringResource(R.string.call_answer),
            { actions.answer(call) },
            size = 52.dp, iconSize = 26.dp, container = IslandColors.Green, content = Color.White,
        )
    }
}
