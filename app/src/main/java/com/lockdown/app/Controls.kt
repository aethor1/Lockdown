package com.lockdown.app

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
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
fun DualRingDial(
    minutes: Int,
    onMinutesChange: (Int) -> Unit,
    onDetent: (major: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onGrab: (grabbed: Boolean) -> Unit = {},
    maxMinutes: Int = 720,
) {
    val value = minutes.coerceIn(1, maxMinutes)
    val current by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onMinutesChange)
    val currentOnDetent by rememberUpdatedState(onDetent)
    val currentOnGrab by rememberUpdatedState(onGrab)

    val anim = remember { Animatable(value.toFloat()) }
    LaunchedEffect(value) { anim.animateTo(value.toFloat(), spring(dampingRatio = 0.55f, stiffness = 420f)) }

    var active by remember { mutableIntStateOf(0) }
    val outerStroke by animateDpAsState(if (active == 1) 30.dp else 20.dp, spring(0.45f, 500f), label = "outerStroke")
    val innerStroke by animateDpAsState(if (active == 2) 30.dp else 20.dp, spring(0.45f, 500f), label = "innerStroke")

    val hours = value / 60
    val pulse = remember { Animatable(1f) }
    val lastHours = remember { intArrayOf(hours) }
    LaunchedEffect(hours) {
        if (hours == lastHours[0]) return@LaunchedEffect
        lastHours[0] = hours
        pulse.snapTo(0f)
        pulse.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
    }

    val prev = remember { intArrayOf(value) }
    val up = value >= prev[0]
    SideEffect { prev[0] = value }

    fun set(next: Int, major: Boolean): Boolean {
        val v = next.coerceIn(1, maxMinutes)
        if (v == current) return false
        currentOnChange(v)
        currentOnDetent(major)
        return true
    }

    Box(
        modifier = modifier
            .size(320.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Lock duration"
                stateDescription = formatDurationText(value)
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 1f..maxMinutes.toFloat(), maxMinutes - 2)
                setProgress { t -> t.isFinite() && set(t.roundToInt(), false) }
                customActions = listOf(
                    CustomAccessibilityAction("Add 1 hour") { set(current + 60, true) },
                    CustomAccessibilityAction("Remove 1 hour") { set(current - 60, true) },
                    CustomAccessibilityAction("Add 1 minute") { set(current + 1, false) },
                    CustomAccessibilityAction("Remove 1 minute") { set(current - 1, false) },
                )
            }
            .pointerInput(maxMinutes) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val outerR = size.width / 2f - 20.dp.toPx()
                    val innerR = outerR - 46.dp.toPx()
                    val d = (down.position - c).getDistance()
                    val ring = if (abs(d - outerR) < abs(d - innerR)) 1 else 2
                    active = ring
                    currentOnGrab(true)
                    fun angle(p: Offset) = atan2(p.y - c.y, p.x - c.x) * 180f / PI.toFloat()
                    var last = angle(down.position)
                    val lo = if (ring == 1) 0f else 1f
                    val hi = if (ring == 1) (maxMinutes / 60).toFloat() else maxMinutes.toFloat()
                    var acc = if (ring == 1) (current / 60).toFloat() else current.toFloat()
                    var quarter = (acc * 4).roundToInt()
                    var pinned = false
                    try {
                        drag(down.id) { change ->
                            val a = angle(change.position)
                            val delta = (a - last + 540f) % 360f - 180f
                            last = a
                            val raw = acc + delta / (if (ring == 1) 30f else 6f)
                            acc = raw.coerceIn(lo, hi)
                            val hitEdge = raw != acc
                            if (hitEdge && !pinned) currentOnDetent(true)
                            pinned = hitEdge
                            val moved = if (ring == 1) {
                                set(acc.roundToInt() * 60 + current % 60, true)
                            } else {
                                val v = acc.roundToInt()
                                set(v, v % 5 == 0)
                            }
                            val q = (acc * 4).roundToInt()
                            if (ring == 1 && q != quarter && !moved && !hitEdge) currentOnDetent(false)
                            quarter = q
                            change.consume()
                        }
                    } finally {
                        active = 0
                        currentOnGrab(false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val outerR = size.minDimension / 2f - 20.dp.toPx()
            val innerR = outerR - 46.dp.toPx()
            val t = anim.value
            val hourDeg = (t / 2f).coerceIn(0f, 360f)
            val minuteDeg = (((t % 60f) + 60f) % 60f) * 6f
            val ow = outerStroke.toPx()
            val iw = innerStroke.toPx()

            if (pulse.value < 1f) {
                drawCircle(
                    Ink.Line.copy(alpha = 1f - pulse.value),
                    outerR + ow / 2f + pulse.value * 24.dp.toPx(),
                    style = Stroke(3.dp.toPx() * (1f - pulse.value) + 1f),
                )
            }
            dialRing(outerR, ow, hourDeg, 12, 3)
            dialRing(innerR, iw, minuteDeg, 60, 5)
            dialKnob(outerR, t / 2f, ow * 0.72f)
            dialKnob(innerR, t * 6f, iw * 0.72f)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                RollingNumber(value / 60, 1, up)
                DialUnit("h")
                Spacer(Modifier.width(6.dp))
                RollingNumber(value % 60, 2, up)
                DialUnit("m")
            }
            Text("outer hrs · inner min", fontFamily = InterFamily, fontSize = 11.sp, color = Ink.Muted)
        }
    }
}

@Composable
private fun RollingNumber(n: Int, digits: Int, up: Boolean) {
    AnimatedContent(
        targetState = n,
        transitionSpec = {
            val dir = if (up) 1 else -1
            val motion = spring<IntOffset>(dampingRatio = 0.6f, stiffness = 700f)
            (slideInVertically(motion) { it * dir } + fadeIn()) togetherWith
                (slideOutVertically(motion) { -it * dir } + fadeOut()) using SizeTransform(clip = true)
        },
        label = "rollingNumber",
    ) { v ->
        Text(
            v.toString().padStart(digits, '0'),
            fontFamily = InterFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 40.sp,
            color = Ink.Line,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun DialUnit(s: String) =
    Text(s, Modifier.padding(start = 2.dp, bottom = 8.dp), fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink.Muted)

private fun DrawScope.dialRing(r: Float, w: Float, sweep: Float, ticks: Int, majorEvery: Int) {
    val line = 2.dp.toPx()
    drawCircle(Ink.Dim, r, style = Stroke(w))
    drawCircle(Ink.Line, r + w / 2f, style = Stroke(line))
    drawCircle(Ink.Line, r - w / 2f, style = Stroke(line))
    if (sweep > 0.5f) {
        val s = sweep.coerceAtMost(359.9f)
        val sector = Path().apply {
            arcTo(Rect(center, r + w / 2f), -90f, s, forceMoveTo = true)
            arcTo(Rect(center, r - w / 2f), s - 90f, -s, forceMoveTo = false)
            close()
        }
        clipPath(sector) { drawHatch(Ink.Line) }
        drawPath(sector, Ink.Line, style = Stroke(line))
    }
    val edge = r - w / 2f - 5.dp.toPx()
    repeat(ticks) { i ->
        val rad = (i * 360f / ticks - 90f) * PI.toFloat() / 180f
        val dir = Offset(cos(rad), sin(rad))
        val major = i % majorEvery == 0
        drawLine(
            if (major) Ink.Line else Ink.Muted,
            center + dir * edge,
            center + dir * (edge - if (major) 9.dp.toPx() else 4.dp.toPx()),
            strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.dialKnob(r: Float, deg: Float, radius: Float) {
    val a = (deg - 90f) * PI.toFloat() / 180f
    val p = center + Offset(cos(a), sin(a)) * r
    val s = 3.dp.toPx()
    drawCircle(Ink.Line, radius, p + Offset(s, s))
    drawCircle(Ink.Bg, radius, p)
    drawCircle(Ink.Line, radius, p, style = Stroke(2.5.dp.toPx()))
}

@Composable
fun HoldToLockButton(
    onComplete: () -> Unit,
    onProgress: (Float) -> Unit,
    onAbort: () -> Unit,
    modifier: Modifier = Modifier,
    onPress: () -> Unit = {},
    enabled: Boolean = true,
    holdMillis: Int = 1500,
) {
    val progress = remember { Animatable(0f) }
    val returnScope = rememberCoroutineScope()
    val currentOnComplete by rememberUpdatedState(onComplete)
    val currentOnProgress by rememberUpdatedState(onProgress)
    val currentOnAbort by rememberUpdatedState(onAbort)
    val currentOnPress by rememberUpdatedState(onPress)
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
                        currentOnPress()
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
