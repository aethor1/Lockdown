package com.lockdown.app

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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

private val Bg = Color(0xFF0D0D0F)
private val CardBg = Color(0xFF17171B)
private val Line = Color(0xFF2A2A31)
private val Accent = Color(0xFFFF5A36)
private val Muted = Color(0xFF8A8A93)
private val Ink = Color(0xFFEDEDF0)

@Composable
fun LockdownTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, onPrimary = Color.Black,
            background = Bg, surface = Bg, onSurface = Ink, onBackground = Ink,
            surfaceContainer = CardBg, surfaceContainerHigh = CardBg, surfaceVariant = CardBg,
            onSurfaceVariant = Muted, outline = Line, outlineVariant = Line,
            secondaryContainer = Accent.copy(alpha = 0.18f), onSecondaryContainer = Accent,
        ),
        content = content,
    )
}

@Composable
fun App(serviceOn: Boolean, blockedPkg: String?) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    var rev by remember { mutableIntStateOf(0) }
    val lockEnd = remember(now, rev) { LockStore.lockEnd(ctx, now) }
    var screen by rememberSaveable { mutableStateOf("home") }

    Surface(Modifier.fillMaxSize(), color = Bg) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            when {
                lockEnd > now -> LockedScreen(lockEnd, now, blockedPkg)
                screen == "allow" -> AllowScreen { screen = "home"; rev++ }
                else -> HomeScreen(serviceOn, now, rev, onChange = { rev++ }, openAllow = { screen = "allow" })
            }
        }
    }
}

// ---------- Locked ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LockedScreen(end: Long, now: Long, blockedPkg: String?) {
    val ctx = LocalContext.current
    val apps by produceState(emptyList<AppInfo>()) {
        val allow = LockStore.allowlist(ctx)
        value = withContext(Dispatchers.IO) { loadApps(ctx).filter { it.pkg in allow } }
    }
    val blockedLabel = remember(blockedPkg) { blockedPkg?.let { appLabel(ctx, it) } }

    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Icon(Icons.Filled.Lock, null, tint = Accent, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(16.dp))
        Text("LOCKED", color = Muted, letterSpacing = 6.sp, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            formatCountdown(end - now), color = Ink, fontSize = 60.sp,
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Light,
        )
        Text("until ${formatClock(ctx, end)}", color = Muted)
        if (blockedLabel != null) {
            Spacer(Modifier.height(20.dp))
            Text("$blockedLabel is locked", color = Accent)
        }
        Spacer(Modifier.weight(1f))
        if (apps.isNotEmpty()) {
            Text("STILL AVAILABLE", color = Muted, letterSpacing = 2.sp, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(14.dp))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                apps.forEach { a ->
                    AppTile(a) { ctx.packageManager.getLaunchIntentForPackage(a.pkg)?.let(ctx::startActivity) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AppTile(a: AppInfo, onClick: () -> Unit) {
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(a.icon, null, Modifier.size(48.dp))
        Spacer(Modifier.height(6.dp))
        Text(a.label, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- Home ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeScreen(serviceOn: Boolean, now: Long, rev: Int, onChange: () -> Unit, openAllow: () -> Unit) {
    val ctx = LocalContext.current
    val schedules = remember(rev) { LockStore.schedules(ctx) }
    val allowCount = remember(rev) { LockStore.allowlist(ctx).size }
    var minutes by rememberSaveable { mutableIntStateOf(60) }
    var confirm by remember { mutableStateOf(false) }
    var addSchedule by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Lockdown", color = Ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)

        if (!serviceOn) Section("Setup needed") {
            Text("Turn on Lockdown under Accessibility › Downloaded apps. Without it, a lock can't block anything.", color = Ink)
            Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                Text("Open Accessibility settings")
            }
            Text(
                "Greyed out? Settings › Apps › Lockdown › ⋮ › Allow restricted settings, then try again.",
                color = Muted, style = MaterialTheme.typography.bodySmall,
            )
        }

        Section("Lock now") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTextButton("−15") { minutes = (minutes - 15).coerceAtLeast(15) }
                Text(
                    formatDuration(minutes), Modifier.weight(1f), color = Ink, fontSize = 40.sp,
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Light,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconTextButton("+15") { minutes = (minutes + 15).coerceAtMost(24 * 60) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 120, 180, 240).forEach { m ->
                    FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text(formatDuration(m)) })
                }
            }
            Button(onClick = { confirm = true }, enabled = serviceOn, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Start lock", fontWeight = FontWeight.SemiBold)
            }
        }

        Section("Schedules") {
            if (schedules.isEmpty()) Text("None yet", color = Muted)
            schedules.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${clock(s.start)} – ${clock(s.end)}", color = Ink, fontWeight = FontWeight.Medium)
                        Text(daysLabel(s.days), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { LockStore.setSchedules(ctx, schedules - s); onChange() }) {
                        Icon(Icons.Filled.Close, "Delete", tint = Muted)
                    }
                }
            }
            LockStore.nextStart(schedules, now)?.let {
                Text("Next: ${formatDayClock(ctx, it)}", color = Accent, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = { addSchedule = true }) {
                Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add schedule")
            }
        }

        Section("Allowed during locks") {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = openAllow).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("$allowCount apps", color = Ink, modifier = Modifier.weight(1f))
                Text("Edit", color = Accent, fontWeight = FontWeight.Medium)
            }
        }

        Text(
            "No early exits. Settings, Play Store and the installer stay blocked for the whole lock.",
            color = Muted, style = MaterialTheme.typography.bodySmall,
        )
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Lock for ${formatDuration(minutes)}?") },
        text = { Text("There's no cancel. Only your allowed apps will open until ${formatClock(ctx, now + minutes * 60_000L)}.") },
        confirmButton = {
            TextButton(onClick = { LockStore.startManual(ctx, minutes * 60_000L); confirm = false; onChange() }) { Text("Lock") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )

    if (addSchedule) ScheduleDialog(onDismiss = { addSchedule = false }) { s ->
        LockStore.setSchedules(ctx, schedules + s); addSchedule = false; onChange()
    }
}

@Composable
private fun IconTextButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(Line).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Ink, fontWeight = FontWeight.Medium) }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardBg).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title.uppercase(), color = Muted, letterSpacing = 2.sp, style = MaterialTheme.typography.labelMedium)
        content()
    }
}

@Composable
private fun ScheduleDialog(onDismiss: () -> Unit, onSave: (Schedule) -> Unit) {
    val ctx = LocalContext.current
    var days by remember { mutableIntStateOf(0b0011111) }
    var start by remember { mutableIntStateOf(16 * 60) }
    var end by remember { mutableIntStateOf(19 * 60) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New schedule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    "MTWTFSS".forEachIndexed { i, ch ->
                        val on = days and (1 shl i) != 0
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(if (on) Accent else Line)
                                .clickable { days = days xor (1 shl i) },
                            contentAlignment = Alignment.Center,
                        ) { Text(ch.toString(), color = if (on) Color.Black else Ink, fontWeight = FontWeight.SemiBold) }
                    }
                }
                TimeRow("Starts", start) { pickTime(ctx, start) { start = it } }
                TimeRow("Ends", end) { pickTime(ctx, end) { end = it } }
                when {
                    end == start -> Text("Runs 24 hours", color = Muted, style = MaterialTheme.typography.bodySmall)
                    end < start -> Text("Runs past midnight", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = days != 0, onClick = { onSave(Schedule(System.currentTimeMillis(), days, start, end)) }) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TimeRow(label: String, minutes: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Line).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Muted, modifier = Modifier.weight(1f))
        Text(clock(minutes), color = Ink, fontWeight = FontWeight.Medium)
    }
}

private fun pickTime(ctx: Context, min: Int, set: (Int) -> Unit) {
    TimePickerDialog(ctx, { _, h, m -> set(h * 60 + m) }, min / 60, min % 60, DateFormat.is24HourFormat(ctx)).show()
}

// ---------- Allowlist ----------

@Composable
private fun AllowScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler(onBack = onBack)
    var allowed by remember { mutableStateOf(LockStore.allowlist(ctx)) }
    val apps by produceState<List<AppInfo>?>(null) {
        val initial = allowed
        value = withContext(Dispatchers.IO) {
            loadApps(ctx).sortedWith(compareBy({ it.pkg !in initial }, { it.label.lowercase() }))
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Ink) }
            Text("Allowed during locks", color = Ink, style = MaterialTheme.typography.titleLarge)
        }
        val list = apps
        if (list == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                items(list, key = { it.pkg }) { a ->
                    val on = a.pkg in allowed
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                            allowed = if (on) allowed - a.pkg else allowed + a.pkg
                            LockStore.setAllowlist(ctx, allowed)
                        }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(a.icon, null, Modifier.size(36.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(a.label, color = Ink, modifier = Modifier.weight(1f))
                        Checkbox(checked = on, onCheckedChange = null)
                    }
                }
            }
        }
    }
}

// ---------- Helpers ----------

data class AppInfo(val pkg: String, val label: String, val icon: ImageBitmap)

private fun loadApps(ctx: Context): List<AppInfo> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != ctx.packageName && it.activityInfo.packageName !in LockStore.HARD_BLOCKED }
        .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm).toBitmap(108, 108).asImageBitmap()) }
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

private fun formatDuration(min: Int): String {
    val h = min / 60; val m = min % 60
    return when { h > 0 && m > 0 -> "${h}h ${m}m"; h > 0 -> "${h}h"; else -> "${m}m" }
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
