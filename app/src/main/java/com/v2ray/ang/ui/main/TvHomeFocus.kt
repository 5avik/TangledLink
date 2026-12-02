package com.v2ray.ang.ui.main

import android.content.res.Configuration
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

internal val LocalTvHomeAction = staticCompositionLocalOf<FocusRequester?> { null }

@Composable
internal fun isTvUi(): Boolean =
    LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK ==
        Configuration.UI_MODE_TYPE_TELEVISION

@Composable
internal fun Modifier.tvFocusAboveNavigation(): Modifier {
    val action = LocalTvHomeAction.current ?: return this
    return onPreviewKeyEvent { event ->
        event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown && action.requestFocus()
    }
}

@Composable
internal fun Modifier.tvHomeActionFocus(shape: Shape, enabled: Boolean): Modifier {
    val action = LocalTvHomeAction.current ?: return this
    var focused by remember { mutableStateOf(false) }
    return focusRequester(action)
        .onFocusChanged { focused = it.hasFocus }
        .border(3.dp, if (enabled && focused) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
}
