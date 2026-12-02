package com.lockdown.app

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun RotaryDial(
    minutes: Int,
    onMinutesChange: (Int) -> Unit,
    onDetent: (major: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    minMinutes: Int = 5,
    maxMinutes: Int = 720,
) {
    require(minMinutes <= maxMinutes) { "minMinutes must not exceed maxMinutes" }
    val value = minutes.coerceIn(minMinutes, maxMinutes)
    val duration = formatDurationText(value)
    val currentMinutes by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onMinutesChange)
    val currentOnDetent by rememberUpdatedState(onDetent)

    fun snap(raw: Float): Int =
        ((raw / 5f).roundToInt() * 5).coerceIn(minMinutes, maxMinutes)

    fun changeTo(raw: Float): Boolean {
        val next = snap(raw)
        if (next == currentMinutes) return false
        currentOnChange(next)
        currentOnDetent(next % 60 == 0)
        return true
    }

    Box(
        modifier = modifier
            .size(280.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Lock duration"
                stateDescription = duration
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.toFloat(),
                    range = minMinutes.toFloat()..maxMinutes.toFloat(),
                    steps = ((maxMinutes - minMinutes) / 5 - 1).coerceAtLeast(0),
                )
                setProgress { target ->
                    if (target.isFinite()) changeTo(target.coerceIn(
                        minMinutes.toFloat(), maxMinutes.toFloat(),
                    )) else false
                }
                customActions = listOf(
                    CustomAccessibilityAction("Increase by 5 minutes") {
                        changeTo(currentMinutes + 5f)
                    },
                    CustomAccessibilityAction("Decrease by 5 minutes") {
                        changeTo(currentMinutes - 5f)
                    },
                )
            }
            .pointerInput(minMinutes, maxMinutes) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    fun angle(position: Offset): Float =
                        (atan2(position.y - center.y, position.x - center.x) *
                            180f / PI.toFloat())

                    var previousAngle = angle(down.position)
                    var accumulated = currentMinutes.toFloat()
                    var previousValue = currentMinutes
                    drag(down.id) { change ->
                        val nextAngle = angle(change.position)
                        val delta = (nextAngle - previousAngle + 540f) % 360f - 180f
                        previousAngle = nextAngle
                        accumulated = (accumulated + delta / 6f).coerceIn(
                            minMinutes.toFloat(), maxMinutes.toFloat(),
                        )
                        val next = snap(accumulated)
                        if (next != previousValue) {
                            previousValue = next
                            currentOnChange(next)
                            currentOnDetent(next % 60 == 0)
                        }
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 26.dp.toPx()
            val radius = (size.minDimension / 2f - 22.dp.toPx()).coerceAtLeast(0f)
            val outerRadius = radius + stroke / 2f
            val innerRadius = (radius - stroke / 2f).coerceAtLeast(0f)
            val outerBounds = Rect(center, outerRadius)
            val innerBounds = Rect(center, innerRadius)
            val remainder = value % 60
            val sweep = if (remainder == 0 && value > 0) 360f else remainder * 6f
            drawCircle(Ink.Dim, radius, style = Stroke(stroke))
            drawCircle(Ink.Line, outerRadius, style = Stroke(2.dp.toPx()))
            drawCircle(Ink.Line, innerRadius, style = Stroke(2.dp.toPx()))
            if (sweep > 0f) {
                val sector = Path().apply {
                    if (sweep == 360f) {
                        fillType = PathFillType.EvenOdd
                        addOval(outerBounds)
                        addOval(innerBounds)
                    } else {
                        arcTo(outerBounds, -90f, sweep, forceMoveTo = true)
                        arcTo(innerBounds, sweep - 90f, -sweep, forceMoveTo = false)
                        close()
                    }
                }
                clipPath(sector) { drawHatch(Ink.Line) }
                drawPath(sector, Ink.Line, style = Stroke(2.dp.toPx()))
            }
            repeat(12) { tick ->
                val radians = (tick * 30f - 90f) * PI.toFloat() / 180f
                val direction = Offset(cos(radians), sin(radians))
                val outer = (radius - stroke / 2f - 7.dp.toPx()).coerceAtLeast(0f)
                val length = if (tick == 0) 10.dp.toPx() else 5.dp.toPx()
                drawLine(
                    color = Ink.Line,
                    start = center + direction * (outer - length).coerceAtLeast(0f),
                    end = center + direction * outer,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val endAngle = (sweep - 90f) * PI.toFloat() / 180f
            val knob = center + Offset(cos(endAngle), sin(endAngle)) * radius
            drawCircle(Ink.Line, 17.dp.toPx(), knob + Offset(3.dp.toPx(), 3.dp.toPx()))
            drawCircle(Ink.Bg, 17.dp.toPx(), knob)
            drawCircle(Ink.Line, 17.dp.toPx(), knob, style = Stroke(2.5.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = duration,
                fontFamily = InterFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 44.sp,
                color = Ink.Line,
            )
            Text(
                text = "drag to set",
                fontFamily = InterFamily,
                fontSize = 12.sp,
                color = Ink.Muted,
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.height(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat((value / 60).coerceIn(0, 12)) {
                    Box(Modifier.size(6.dp).background(Ink.Line, RoundedCornerShape(2.dp)))
                }
            }
        }
    }
}

@Composable
fun HoldToLockButton(
    onComplete: () -> Unit,
    onProgress: (Float) -> Unit,
    onAbort: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    holdMillis: Int = 1500,
) {
    val progress = remember { Animatable(0f) }
    val returnScope = rememberCoroutineScope()
    val currentOnComplete by rememberUpdatedState(onComplete)
    val currentOnProgress by rememberUpdatedState(onProgress)
    val currentOnAbort by rememberUpdatedState(onAbort)
    var pressed by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }
    val label = when {
        completed -> "Locked"
        pressed -> "Keep holding\u2026"
        else -> "Hold to lock"
    }
    val contentColor = if (completed) Ink.Bg else Ink.Line

    // Throttled to ~90 ms; only while the finger is down, so the return animation stays silent.
    LaunchedEffect(progress) {
        var lastReport = SystemClock.uptimeMillis() - 90L
        snapshotFlow { progress.value }.drop(1).collectLatest { value ->
            val wait = 90L - (SystemClock.uptimeMillis() - lastReport)
            if (wait > 0L) delay(wait)
            if (pressed) currentOnProgress(value)
            lastReport = SystemClock.uptimeMillis()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .graphicsLayer {
                alpha = if (enabled) 1f else 0.38f
            }
            .brutal(
                shape = RoundedCornerShape(16.dp),
                fill = if (completed) Ink.Line else if (enabled) Ink.Surface else Ink.Dim,
                pressed = pressed,
            )
            .drawBehind {
                if (!completed && progress.value > 0f) {
                    val front = size.width * progress.value
                    clipRect(right = front) {
                        drawHatch(Ink.Line)
                    }
                    drawLine(
                        Ink.Line,
                        Offset(front, 0f),
                        Offset(front, size.height),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription = label
                if (!enabled) disabled()
            }
            .pointerInput(enabled, holdMillis) {
                if (!enabled) return@pointerInput
                coroutineScope {
                    val gestureScope = this
                    var returnAnimation: Job? = null
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        returnAnimation?.cancel()
                        pressed = true
                        completed = false
                        var finished = false
                        val holdAnimation = gestureScope.launch {
                            progress.snapTo(0f)
                            progress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = holdMillis.coerceAtLeast(1),
                                    easing = LinearEasing,
                                ),
                            )
                            finished = true
                            completed = true
                            currentOnComplete()
                        }
                        try {
                            waitForUpOrCancellation()?.consume()
                        } finally {
                            holdAnimation.cancel()
                            pressed = false
                            if (!finished) {
                                currentOnAbort()
                                returnAnimation = returnScope.launch {
                                    progress.animateTo(
                                        targetValue = 0f,
                                        animationSpec = tween(250, easing = FastOutSlowInEasing),
                                    )
                                }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (progress.value > 0f && !completed) {
                        Modifier
                            .background(Ink.Bg, RoundedCornerShape(10.dp))
                            .border(1.5.dp, Ink.Line, RoundedCornerShape(10.dp))
                    } else Modifier,
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = contentColor)
            Text(
                label,
                color = contentColor,
                fontFamily = InterFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
            )
        }
    }
}

@Composable
fun CountdownBar(
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    val remaining by animateFloatAsState(
        targetValue = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(400, easing = FastOutSlowInEasing),
        label = "Countdown fraction",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .brutal(RoundedCornerShape(14.dp))
            .drawBehind {
                if (remaining > 0f) {
                    val front = size.width * remaining
                    clipRect(right = front) {
                        drawHatch(Ink.Line)
                    }
                    drawLine(
                        Ink.Line,
                        Offset(front, 0f),
                        Offset(front, size.height),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            },
    )
}

fun formatDurationText(min: Int): String {
    val hours = min / 60
    val minutes = min % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        else -> "${minutes}m"
    }
}
