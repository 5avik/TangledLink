package com.v2ray.ang.ui.compose

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

internal val LocalMintMotion = compositionLocalOf { false }

@Composable
internal fun MintBrackets(selected: Boolean, icon: @Composable () -> Unit) {
    val enabled = LocalMintMotion.current
    val amount = animateFloatAsState(if (selected) 1f else 0f,
        if (enabled) tween(180) else snap(), label = "tab brackets")
    Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
        @Composable fun bracket(left: Boolean) {
            Text(if (left) "[" else "]", color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.graphicsLayer {
                    alpha = amount.value
                    translationX = (if (left) -7 else 7).dp.toPx() * (1 - amount.value)
                })
        }
        bracket(true)
        icon()
        bracket(false)
    }
}

@Composable
internal fun MintUnreadBadge(unread: Set<Pair<String, String>>) {
    val pulse = remember { Animatable(0f) }
    val motion = LocalMintMotion.current
    var previous by remember { mutableStateOf(unread) }
    LaunchedEffect(unread, motion) {
        val added = unread.any { it !in previous }
        previous = unread
        pulse.snapTo(0f)
        if (motion && added) pulse.animateTo(1f, tween(1200, easing = LinearEasing))
    }
    if (unread.isNotEmpty()) Badge(modifier = Modifier.graphicsLayer {
        scaleX = 1f + .55f * abs(sin(2f * PI.toFloat() * pulse.value))
        scaleY = scaleX
    }, containerColor = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun MintStatus(label: String, color: Color, connecting: Boolean, motion: Boolean, modifier: Modifier) {
    val animated = motion && connecting && label.endsWith('…')
    Box(modifier.clearAndSetSemantics { text = androidx.compose.ui.text.AnnotatedString(label) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (animated) label.dropLast(1) else label, color = color, style = MaterialTheme.typography.titleMedium)
            if (animated) {
                val tick = rememberInfiniteTransition(label = "connecting").animateFloat(0f, 3f,
                    infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "dots")
                Canvas(Modifier.size(18.dp, 16.dp)) {
                    repeat(1 + tick.value.toInt().coerceIn(0, 2)) {
                        drawCircle(color, 1.3.dp.toPx(), Offset((3 + it * 6).dp.toPx(), size.height * .8f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MintBusyIndicator(bar: Boolean, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val phase = if (LocalMintMotion.current) {
        rememberInfiniteTransition(label = "work").animateFloat(0f, 1f,
            infiniteRepeatable(tween(if (bar) 1500 else 560, easing = LinearEasing)), label = "sweep")
    } else rememberUpdatedState(.25f)
    Canvas(modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) {
        val stroke = 1.5.dp.toPx()
        if (!bar) {
            val angle = floor(phase.value * 4) * PI / 4
            val arm = Offset(sin(angle).toFloat(), cos(angle).toFloat()) * (size.minDimension * .43f)
            drawLine(color, center - arm, center + arm, stroke)
        } else {
            val pad = 6.dp.toPx()
            for (x in floatArrayOf(stroke, size.width - stroke)) {
                val end = if (x < center.x) x + pad else x - pad
                drawLine(color, Offset(x, stroke), Offset(x, size.height - stroke), stroke)
                for (y in floatArrayOf(stroke, size.height - stroke)) drawLine(color, Offset(x,y), Offset(end,y), stroke)
            }
            val count = ((size.width - 4 * pad) / 10.dp.toPx()).toInt().coerceAtLeast(1)
            val step = (size.width - 4 * pad) / count
            val head = (.5 - .5 * cos(phase.value * 2 * PI)).toFloat() * (count - 1)
            repeat(count) { i ->
                val x = 2 * pad + step * i
                val ink = color.copy(alpha = .16f + .84f * (1 - abs(i - head) / 4).coerceIn(0f, 1f))
                for (dy in -1..1 step 2) {
                    val y = center.y + dy * 2.dp.toPx()
                    drawLine(ink, Offset(x,y), Offset(x + step * .7f,y), stroke)
                }
            }
        }
    }
}

@Composable
internal fun MintRefreshButton(label: String, busy: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.fillMaxWidth(), enabled = !busy, shape = MaterialTheme.shapes.small) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(label, Modifier.padding(horizontal = 20.dp))
            if (busy) MintBusyIndicator(false, Modifier.align(Alignment.CenterStart).size(16.dp))
        }
    }
}
