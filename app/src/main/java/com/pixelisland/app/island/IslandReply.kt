package com.pixelisland.app.island

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.NotificationInfo

/**
 * Odpowiadanie bez otwierania aplikacji. Podpowiedzi tylko wypełniają pole, a wysyła dopiero strzałka,
 * więc przypadkowe dotknięcie niczego nie wyśle.
 */
@Composable
internal fun ReplyIsland(notification: NotificationInfo, state: IslandState, width: Dp, actions: IslandActions) {
    var text by remember(notification.key) { mutableStateOf(TextFieldValue()) }
    val suggestions = notification.smartReplies.ifEmpty { stringArrayResource(R.array.quick_replies).toList() }
    val send = { actions.sendReply(notification, text.text) }

    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        NotificationContent(notification, state, width, maxLines = 3)
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            suggestions.forEach { suggestion ->
                TextButtonPill(suggestion, { text = TextFieldValue(suggestion, TextRange(suggestion.length)) })
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Icons.Rounded.Close, stringResource(R.string.cancel), actions::cancelReply, size = 38.dp, iconSize = 21.dp)
            Spacer(Modifier.width(6.dp))
            ReplyField(
                value = text,
                hint = stringResource(R.string.reply_to, notification.title),
                onChange = { text = it },
                onSend = send,
                onCancel = actions::cancelReply,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            val ready = text.text.isNotBlank()
            RoundButton(
                Icons.Rounded.ArrowUpward,
                stringResource(R.string.send),
                send,
                size = 38.dp, iconSize = 23.dp,
                container = if (ready) IslandColors.Blue else IslandColors.Raised,
                content = if (ready) Color.White else IslandColors.TextMuted,
            )
        }
    }
}

@Composable
internal fun ReplyField(
    value: TextFieldValue,
    hint: String,
    onChange: (TextFieldValue) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier,
    imeAction: ImeAction = ImeAction.Send,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val windowFocused = LocalWindowInfo.current.isWindowFocused

    // Klawiatura otworzy się dopiero, gdy system odda oknu wyspy fokus.
    LaunchedEffect(windowFocused) {
        if (windowFocused) {
            focus.requestFocus()
            keyboard?.show()
        }
    }

    BasicTextField(
        value = value,
        onValueChange = onChange,
        textStyle = IslandType.Body.copy(color = IslandColors.Text),
        cursorBrush = SolidColor(IslandColors.Blue),
        maxLines = 3,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        keyboardActions = KeyboardActions(onSend = { onSend() }),
        modifier = modifier
            .focusRequester(focus)
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Back) {
                    onCancel()
                    true
                } else {
                    false
                }
            }
            .semantics { contentDescription = hint },
        decorationBox = { field ->
            Box(
                Modifier
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(21.dp))
                    .background(IslandColors.Raised)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.text.isEmpty()) Text(hint, style = IslandType.Body, color = IslandColors.TextMuted, maxLines = 1)
                field()
            }
        },
    )
}
