package com.lockdown.app

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

private val VibrationIcon: ImageVector by lazy {
    ImageVector.Builder("vibration", 24.dp, 24.dp, 960f, 960f).apply {
        group(translationY = 960f) {
            addPath(
                addPathNodes("M0-360v-240h80v240H0Zm120 80v-400h80v400h-80Zm760-80v-240h80v240h-80Zm-120 80v-400h80v400h-80ZM320-120q-33 0-56.5-23.5T240-200v-560q0-33 23.5-56.5T320-840h320q33 0 56.5 23.5T720-760v560q0 33-23.5 56.5T640-120H320Zm0-80h320v-560H320v560Z"),
                fill = SolidColor(Color.Black),
            )
        }
    }.build()
}

private val Grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

// ---------- Root ----------

@Composable
fun App(serviceOn: Boolean, blockedPkg: String?) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(1000 - now % 1000) }
    }
    var rev by remember { mutableIntStateOf(0) }
    val span = remember(now, rev) { LockStore.lockSpan(ctx, now) }
    var screen by rememberSaveable { mutableStateOf("home") }

    // Last-10-seconds ticks, and a flourish when a lock ends while we're on screen.
    var wasLocked by remember { mutableStateOf(span != null) }
    LaunchedEffect(now, span) {
        if (span != null) {
            if ((span.second - now + 999) / 1000 in 1..10) Haptics.countdownTick()
        } else if (wasLocked) Haptics.unlockFlourish()
        wasLocked = span != null
    }

    Surface(Modifier.fillMaxSize(), color = Ink.Bg) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            val view = LocalView.current
            val back = { Haptics.click(view); screen = "home"; rev += 1 }
            when {
                span != null -> LockedScreen(span, now, blockedPkg)
                screen == "block" -> BlockScreen(back)
                screen == "schedules" -> SchedulesScreen(now, back)
                else -> HomeScreen(serviceOn, now, rev, onChange = { rev++ }, open = { screen = it })
            }
        }
    }
}

// ---------- Shared bits ----------

@Composable
private fun Title(s: String, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(s, modifier, color = Ink.Line, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = align)

@Composable
private fun Caps(s: String) =
    Text(s, color = Ink.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(2.dp).background(Ink.Dim))

@Composable
private fun BackHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Ink.Line) }
        Title(title, Modifier.weight(1f), TextAlign.Center)
        Spacer(Modifier.width(48.dp))
    }
}

@Composable
private fun Screen(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
    content = content,
)

/** Pill row: leading avatar, title (+ subtitle), trailing slot. Inverted when [on]. */
@Composable
private fun PillRow(
    title: String,
    subtitle: String? = null,
    on: Boolean = false,
    onClick: (() -> Unit)? = null,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val fg = if (on) Ink.Bg else Ink.Line
    Row(
        Modifier.fillMaxWidth().brutal(RoundedCornerShape(30.dp), fill = if (on) Ink.Line else Ink.Surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = if (on) Ink.Bg else Ink.Muted, fontSize = 13.sp)
        }
        trailing()
    }
}

@Composable
private fun AppAvatar(a: AppInfo) =
    Image(a.icon, null, Modifier.size(32.dp).clip(CircleShape), colorFilter = Grayscale)

// ---------- Locked ----------

@Composable
private fun LockedScreen(span: Pair<Long, Long>, now: Long, blockedPkg: String?) {
    val ctx = LocalContext.current
    val (start, end) = span
    val apps by produceState(emptyList<AppInfo>()) {
        val block = LockStore.blocklist(ctx)
        value = withContext(Dispatchers.IO) { loadApps(ctx, block) }
    }
    val blockedLabel = remember(blockedPkg) { blockedPkg?.let { appLabel(ctx, it) } }
    val fraction = ((end - now).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)

    Screen {
        Title("Locked", Modifier.fillMaxWidth().padding(top = 8.dp), TextAlign.Center)
        if (blockedLabel != null) {
            Row(
                Modifier.align(Alignment.CenterHorizontally).brutal(RoundedCornerShape(20.dp), fill = Ink.Line)
                    .padding(start = 14.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Lock, null, tint = Ink.Bg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("$blockedLabel is locked", color = Ink.Bg, fontWeight = FontWeight.SemiBold)
            }
        }
        Column(Modifier.fillMaxWidth().brutal(RoundedCornerShape(24.dp)).padding(20.dp)) {
            Caps("TIME LEFT")
            Text(
                formatCountdown(end - now), color = Ink.Line, fontSize = 56.sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-2).sp, style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
            )
            Text("until ${formatClock(ctx, end)}", color = Ink.Muted, fontSize = 15.sp)
            Spacer(Modifier.height(16.dp))
            Text(
                "${(fraction * 100).toInt()}% left",
                Modifier.align(Alignment.End).border(2.dp, Ink.Line, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                color = Ink.Line, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(10.dp))
            CountdownBar(fraction)
        }
        Divider()
        if (apps.isNotEmpty()) {
            Title("Locked apps")
            apps.forEach { a ->
                PillRow(
                    a.label,
                    onClick = { Haptics.rejectThud() },
                    leading = { AppAvatar(a) },
                    trailing = { Icon(Icons.Filled.Lock, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                )
            }
        }
    }
}

// ---------- Home ----------

@Composable
private fun HomeScreen(serviceOn: Boolean, now: Long, rev: Int, onChange: () -> Unit, open: (String) -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val schedules = remember(rev) { LockStore.schedules(ctx) }
    val blockCount = remember(rev) { LockStore.blocklist(ctx).size }
    val next = LockStore.nextStart(schedules, now)
    var minutes by rememberSaveable { mutableIntStateOf(60) }
    var hapticsOn by remember { mutableStateOf(Haptics.enabled) }
    val toggleHaptics = {
        if (hapticsOn) Haptics.click(view)
        Haptics.enabled = !hapticsOn; hapticsOn = !hapticsOn
        if (hapticsOn) Haptics.confirm(view)
    }

    Screen {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).background(Ink.Line, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Lock, null, tint = Ink.Bg, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Title("Lockdown", Modifier.weight(1f))
            Box(
                Modifier.brutal(RoundedCornerShape(14.dp), fill = if (hapticsOn) Ink.Line else Ink.Surface)
                    .clickable(onClick = toggleHaptics).size(48.dp),
                contentAlignment = Alignment.Center,
            ) { Icon(VibrationIcon, if (hapticsOn) "Haptics on" else "Haptics off", tint = if (hapticsOn) Ink.Bg else Ink.Line) }
        }

        if (!serviceOn) Column(Modifier.fillMaxWidth().brutal(RoundedCornerShape(24.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Caps("SETUP NEEDED")
            Text("Turn on Lockdown under Accessibility › Downloaded apps. Without it, a lock can't block anything.", color = Ink.Line)
            BrutalButton("Open Accessibility settings", { Haptics.click(view); ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, Modifier.fillMaxWidth(), inverted = true)
            Text("Greyed out? Settings › Apps › Lockdown › ⋮ › Allow restricted settings.", color = Ink.Muted, fontSize = 13.sp)
        }

        Box(Modifier.fillMaxWidth().brutal(RoundedCornerShape(24.dp)).padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
            DualRingDial(
                minutes = minutes,
                onMinutesChange = { minutes = it },
                onDetent = { Haptics.dialDetent(it) },
                onGrab = { grabbed -> if (grabbed) Haptics.click(view) else Haptics.tick(view) },
            )
        }

        HoldToLockButton(
            onComplete = {
                Haptics.lockClunk()
                LockStore.startManual(ctx, minutes * 60_000L)
                onChange()
            },
            onPress = { Haptics.click(view) },
            onProgress = { Haptics.holdRamp(it) },
            onAbort = { Haptics.abort() },
            enabled = serviceOn,
        )

        Divider()
        Title("Overview")
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Tile(Icons.Filled.DateRange, "Schedules", "${schedules.size} active", Modifier.weight(1f)) { Haptics.click(view); open("schedules") }
                Tile(Icons.AutoMirrored.Filled.List, "Locked apps", "$blockCount apps", Modifier.weight(1f)) { Haptics.click(view); open("block") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Tile(Icons.Filled.PlayArrow, "Next lock", next?.let { formatDayClock(ctx, it) } ?: "None", Modifier.weight(1f)) { Haptics.click(view); open("schedules") }
                Tile(VibrationIcon, "Haptics", if (hapticsOn) "On" else "Off", Modifier.weight(1f), onClick = toggleHaptics)
            }
        }

        Text("No early exits. Settings, Play Store and the installer stay blocked for the whole lock.", color = Ink.Muted, fontSize = 13.sp)
    }
}

@Composable
private fun Tile(icon: ImageVector, label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.height(124.dp).brutal(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(16.dp)) {
        Icon(icon, null, tint = Ink.Line)
        Spacer(Modifier.weight(1f))
        Text(label, color = Ink.Muted, fontSize = 13.sp)
        Text(value, color = Ink.Line, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- Schedules ----------

@Composable
private fun SchedulesScreen(now: Long, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    BackHandler(onBack = onBack)
    var schedules by remember { mutableStateOf(LockStore.schedules(ctx)) }
    var adding by remember { mutableStateOf(false) }
    val save = { list: List<Schedule> -> LockStore.setSchedules(ctx, list); schedules = LockStore.schedules(ctx) }

    Screen {
        BackHeader("Schedules", onBack)
        Caps("ACTIVE · ${schedules.size}")
        schedules.forEach { s ->
            PillRow(
                "${clock(s.start)} – ${clock(s.end)}", daysLabel(s.days),
                leading = {
                    Box(Modifier.size(32.dp).background(Ink.Line, CircleShape), contentAlignment = Alignment.Center) {
                        Text("${(s.start / 60 + 11) % 12 + 1}", color = Ink.Bg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                },
                trailing = {
                    IconButton(onClick = { Haptics.click(view); save(schedules - s) }) { Icon(Icons.Filled.Close, "Delete schedule", tint = Ink.Muted) }
                },
            )
        }
        LockStore.nextStart(schedules, now)?.let { Text("Next lock: ${formatDayClock(ctx, it)}", color = Ink.Muted, fontSize = 13.sp) }
        BrutalButton("+  Add schedule", { Haptics.click(view); adding = true })
    }

    if (adding) ScheduleSheet(onDismiss = { Haptics.click(view); adding = false }) { s -> save(schedules + s); adding = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleSheet(onDismiss: () -> Unit, onSave: (Schedule) -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var days by remember { mutableIntStateOf(0b0011111) }
    var start by remember { mutableIntStateOf(16 * 60) }
    var end by remember { mutableIntStateOf(19 * 60) }
    val length = ((end - start + 1440) % 1440).let { if (it == 0) 1440 else it }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Ink.Surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Title("New schedule")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                "MTWTFSS".forEachIndexed { i, ch ->
                    val on = days and (1 shl i) != 0
                    Box(
                        Modifier.brutal(RoundedCornerShape(12.dp), fill = if (on) Ink.Line else Ink.Surface, shadow = if (on) 4.dp else 0.dp)
                            .clickable { days = days xor (1 shl i); Haptics.tick(view) }.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(ch.toString(), color = if (on) Ink.Bg else Ink.Line, fontWeight = FontWeight.SemiBold) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TimeTile("Starts", start, Modifier.weight(1f)) { Haptics.tick(view); pickTime(ctx, start) { start = it; Haptics.tick(view) } }
                TimeTile("Ends", end, Modifier.weight(1f)) { Haptics.tick(view); pickTime(ctx, end) { end = it; Haptics.tick(view) } }
            }
            Text(
                "Runs ${formatDurationText(length)} ${daysLabel(days).lowercase().let { if (it.startsWith("every")) it else "on $it" }}. Locks start on their own — no cancel once they begin.",
                color = Ink.Muted, fontSize = 13.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                BrutalButton("Cancel", onDismiss, Modifier.weight(1f))
                BrutalButton("Save", { Haptics.confirm(view); onSave(Schedule(System.currentTimeMillis(), days, start, end)) }, Modifier.weight(1f), inverted = true, enabled = days != 0)
            }
        }
    }
}

@Composable
private fun TimeTile(label: String, minutes: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.brutal(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(label, color = Ink.Muted, fontSize = 13.sp)
        Text(clock(minutes), color = Ink.Line, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

private fun pickTime(ctx: Context, min: Int, set: (Int) -> Unit) {
    TimePickerDialog(ctx, { _, h, m -> set(h * 60 + m) }, min / 60, min % 60, DateFormat.is24HourFormat(ctx)).show()
}

// ---------- Blocklist ----------

@Composable
private fun BlockScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    BackHandler(onBack = onBack)
    var blocked by remember { mutableStateOf(LockStore.blocklist(ctx)) }
    val initial = remember { blocked }
    val apps by produceState<List<AppInfo>?>(null) { value = withContext(Dispatchers.IO) { loadApps(ctx) } }

    Screen {
        BackHeader("Locked apps", onBack)
        Text("Checked apps lock during a lock. Settings, Play Store and the installer always lock too.", color = Ink.Muted, fontSize = 13.sp)
        val list = apps
        if (list == null) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally), color = Ink.Line)
            return@Screen
        }
        val (top, rest) = list.partition { it.pkg in initial }
        val row = @Composable { a: AppInfo ->
            val on = a.pkg in blocked
            PillRow(
                a.label, on = on,
                onClick = {
                    blocked = if (on) blocked - a.pkg else blocked + a.pkg
                    LockStore.setBlocklist(ctx, blocked); Haptics.tick(view)
                },
                leading = { AppAvatar(a) },
                trailing = {
                    Box(
                        Modifier.size(24.dp).border(2.dp, if (on) Ink.Bg else Ink.Line, RoundedCornerShape(6.dp))
                            .background(if (on) Ink.Bg else Color.Transparent, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Icon(Icons.Filled.Check, null, tint = Ink.Line, modifier = Modifier.size(18.dp)) }
                },
            )
        }
        Caps("LOCKED · ${blocked.size}")
        top.forEach { row(it) }
        Caps("OTHER APPS")
        rest.forEach { row(it) }
    }
}

// ---------- Helpers ----------

data class AppInfo(val pkg: String, val label: String, val icon: ImageBitmap)

/** Launchable apps (optionally only [only]); filters before decoding icons, which is the slow part. */
private fun loadApps(ctx: Context, only: Set<String>? = null): List<AppInfo> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != ctx.packageName && it.activityInfo.packageName !in LockStore.HARD_BLOCKED }
        .filter { only == null || it.activityInfo.packageName in only }
        .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm).toBitmap(96, 96).asImageBitmap()) }
        .sortedBy { it.label.lowercase() }
}

private fun appLabel(ctx: Context, pkg: String): String = try {
    ctx.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(pkg, 0)).toString() }
} catch (e: Exception) {
    "That app"
}

private fun formatCountdown(ms: Long): String {
    val s = (ms + 999) / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

private fun formatClock(ctx: Context, t: Long): String = DateFormat.getTimeFormat(ctx).format(Date(t))

private fun formatDayClock(ctx: Context, t: Long): String =
    DateFormat.format("EEE", t).toString() + " " + formatClock(ctx, t)

private fun clock(min: Int): String =
    LocalTime.of(min / 60, min % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

private val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

private fun daysLabel(days: Int): String = when (days) {
    0b1111111 -> "Every day"
    0b0011111 -> "Weekdays"
    0b1100000 -> "Weekends"
    else -> DAY_NAMES.filterIndexed { i, _ -> days and (1 shl i) != 0 }.joinToString(", ")
}
