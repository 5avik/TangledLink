package com.v2ray.ang.ui.compose
import androidx.compose.material3.Text
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.drawWithCache

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import kotlin.math.*

// Five-bit rows of the custom lowercase wordmark.
private val glyphs = mapOf(
    't' to listOf(12,12,31,12,12,13,7),
    'a' to listOf(0,0,30,3,15,27,15),
    'n' to listOf(0,0,30,27,27,27,27),
    'g' to listOf(0,0,15,27,27,27,15,3,30),
    'l' to listOf(28,12,12,12,12,12,30),
    'e' to listOf(0,0,14,27,31,24,15),
    'd' to listOf(3,3,15,27,27,27,15),
    'i' to listOf(12,0,28,12,12,12,30),
    'k' to listOf(24,24,27,30,28,30,27)
)

@Composable
internal fun MintLogo(modifier: Modifier, reveal: () -> Float = { 1f }) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier) {
        val p = min(size.width / 65, size.height / 9)
        val top = (size.height - p*9)/2
        val progress = reveal()
        "tangledlink".forEachIndexed { index, letter ->
            glyphs.getValue(letter).forEachIndexed { y, bits ->
                for (x in 0..4) if (bits and (16 shr x) != 0) {
                    val seed = (index * 47 + x * 17 + y * 31) % 29
                    val start = index * .039f + seed * .011f
                    val t = ((progress - start) / .30f).coerceIn(0f, 1f)
                    if (t > 0f) {
                        val ink = if (index < 7) colors.onBackground else colors.primary
                        val shift = (1 - t) * (1 - t) * p
                        drawRect(ink.copy(alpha = t),
                            Offset((size.width - 65*p)/2 + (index*6+x)*p + shift*(seed%5-2),
                                top+y*p + shift*(seed%9-4)), Size(p+.4f, p+.4f))
                    }
                }
            }
        }
    }
}

// Stylized silhouettes in longitude/latitude. Project the visible hemisphere only.
private val continents = listOf(
    intArrayOf(-168,66,-145,71,-110,67,-89,73,-62,61,-56,48,-76,39,-82,25,-96,20,-79,9,-91,13,-111,25,-127,50,-143,59,-166,54),
    intArrayOf(-81,9,-65,12,-50,3,-35,-6,-45,-23,-58,-36,-68,-55,-75,-43,-71,-20,-81,-6),
    intArrayOf(-55,60,-73,79,-25,83,-18,72,-42,60),
    intArrayOf(-17,15,-9,30,9,37,24,32,33,31,44,12,51,11,42,-2,40,-16,30,-34,18,-35,11,-18,9,4,-9,5),
    intArrayOf(-10,36,-8,44,6,49,10,56,4,60,21,71,35,65,58,70,100,77,145,70,178,65,164,50,140,54,123,36,108,18,103,5,90,23,77,7,67,24,56,26,48,14,35,32,26,40,17,38,12,45,2,43),
    intArrayOf(113,-22,133,-11,140,-17,145,-11,154,-28,147,-39,131,-32,115,-35),
    intArrayOf(-8,50,-5,59,2,52), intArrayOf(44,-24,49,-13,49,-22),
    intArrayOf(95,5,119,-4,144,-5,148,-10,106,-8)
)

private val land by lazy {
    buildList {
        for (lat in -56..82 step 2) for (lon in -178..178 step 2) {
            if (continents.any { poly ->
                var inside = false
                var j = poly.size - 2
                for (i in poly.indices step 2) {
                    val y = poly[i+1]
                    val end = poly[j+1]
                    if ((y > lat) != (end > lat) &&
                        lon < poly[i] + (poly[j]-poly[i])*(lat-y).toFloat()/(end-y)) inside = !inside
                    j = i
                }
                inside
            }) {
                val a = lat * PI / 180
                val b = lon * PI / 180
                add(Triple((cos(a)*sin(b)).toFloat(), sin(a).toFloat(), (cos(a)*cos(b)).toFloat()))
            }
        }
    }
}

@Composable
internal fun MintGlobe(active: Boolean, modifier: Modifier, animate: Boolean, connecting: Boolean) {
    val points by produceState(initialValue = emptyList<Triple<Float, Float, Float>>()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { land }
    }
    val ink = MaterialTheme.colorScheme.primary
    val phase = remember { mutableFloatStateOf(0f) }
    val speed = animateFloatAsState(if (connecting) 3.2f else 1f,
        if (animate) tween(400) else snap(), label = "rotation speed")
    val routeAlpha = animateFloatAsState(if (active) 1f else 0f,
        if (animate) tween(320) else snap(), label = "route visibility")
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val delta = now - last
                if (delta >= 32_000_000L) {
                    phase.floatValue = (phase.floatValue + delta.coerceAtMost(100_000_000L) *
                        speed.value / 72_000_000_000f) % 1f
                    last = now
                }
            }
        }
    }
    Canvas(modifier) {
        val r = size.minDimension * .46f
        val p = r / 45
        val turn = phase.floatValue
        val angle = turn * 2 * PI - .35
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        val fade = routeAlpha.value
        val tint = ink.copy(alpha = .62f + .33f * fade)
        val scan = if (connecting && animate) (turn * 10 % 1f) * 2 - 1 else -3f
        drawCircle(ink.copy(alpha = .05f), r)
        for ((x,y,z) in points) {
            val depth = x*s + z*c
            if (depth*.96f + y*.28f > 0) {
                val at = center + Offset(x*c-z*s, depth*.28f-y*.96f)*r
                val highlight = abs(at.y - center.y - scan * r) < p * 3
                drawRect(if (highlight) ink else tint, at-Offset(p/2,p/2), Size(p,p))
            }
        }
        for (i in 0 until 150) {
            val a = 2*PI*i/150
            drawCircle(tint, p*.4f, center+Offset(cos(a).toFloat(),sin(a).toFloat())*r)
        }
        if (connecting && animate) {
            val dx = sqrt((1f - scan * scan).coerceAtLeast(0f)) * r
            val y = center.y + scan * r
            drawLine(ink, Offset(center.x - dx, y), Offset(center.x + dx, y), p * .65f)
        }
        if (fade > 0f) {
            val routeInk = ink.copy(alpha = fade)
            fun route(t: Float) = center + Offset(-.86f+1.55f*t, .46f-1.08f*t-.19f*sin(PI*t).toFloat())*r
            for (i in 0..32) drawCircle(routeInk, p*.83f, route(i/32f))
            for (i in 0..1) {
                val point = route(i.toFloat())
                drawRect(routeInk, point-Offset(2*p,2*p), Size(4*p,4*p))
                if (animate) {
                    val pulse = (turn * 36 + i * .5f) % 1f
                    drawCircle(ink.copy(alpha = fade * (1 - pulse)), p * (3 + 6*pulse), point,
                        style = Stroke(p * .62f))
                }
            }
            for (i in 0..2) drawCircle(routeInk, p * 1.65f, route((turn * 24 + i / 3f) % 1f))
        }
    }
}

@Composable
internal fun Modifier.mintFrame(): Modifier {
    val rule = MaterialTheme.colorScheme.onBackground
    val motion = LocalMintMotion.current
    val reveal = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (motion) reveal.animateTo(1f, tween(280)) else reveal.snapTo(1f)
    }
    return drawWithContent {
        drawContent()
        val tick = 4.dp.toPx()
        val amount = if (motion) reveal.value else 1f
        val line = rule.copy(alpha = .46f)
        val stroke = 1.dp.toPx()
        if (amount == 1f) drawRect(line, style = Stroke(stroke))
        else for (i in 0..1) for (j in 0..1) {
            val corner = Offset(size.width * i, size.height * j)
            drawLine(line, corner, Offset(corner.x + (center.x - corner.x) * amount, corner.y), stroke)
            drawLine(line, corner, Offset(corner.x, corner.y + (center.y - corner.y) * amount), stroke)
        }
        for (x in listOf(0f, size.width)) for (y in listOf(0f, size.height)) {
            drawLine(rule, Offset(x-tick, y), Offset(x+tick, y), 1.dp.toPx())
            drawLine(rule, Offset(x, y-tick), Offset(x, y+tick), 1.dp.toPx())
        }
    }
}

@Composable
internal fun MintPower() {
    val ink = androidx.compose.material3.LocalContentColor.current
    Canvas(Modifier.size(21.dp)) {
        val rows = intArrayOf(16, 84, 146, 273, 273, 257, 130, 68, 56)
        val p = size.minDimension / 9
        rows.forEachIndexed { y, row ->
            for (x in 0..8) if (row and (1 shl x) != 0)
                drawRect(ink, Offset(x*p, y*p), Size(p+.4f, p+.4f))
        }
    }
}

@Composable
internal fun Modifier.mintGrid(): Modifier {
    val ink = MaterialTheme.colorScheme.primary.copy(alpha = .13f)
    return drawWithCache {
        val step = 14.dp.toPx()
        val radius = .65.dp.toPx()
        val bounds = size
        val points = buildList<Offset> {
            for (x in 1..(bounds.width / step).toInt()) {
                for (y in 1..(bounds.height / step).toInt()) add(Offset(x * step, y * step))
            }
        }
        onDrawBehind {
            drawPoints(points, PointMode.Points, ink, radius * 2, StrokeCap.Round)
        }
    }
}

@Composable
internal fun MintChoice(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.primaryContainer,
            selectedLabelColor = colors.primary,
        ),
        label = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("[ ", Modifier.clearAndSetSemantics {}, color = if (selected) colors.primary else Color.Transparent)
                Box(Modifier.weight(1f, fill = false)) { label() }
                Text(" ]", Modifier.clearAndSetSemantics {}, color = if (selected) colors.primary else Color.Transparent)
            }
        }
    )
}
