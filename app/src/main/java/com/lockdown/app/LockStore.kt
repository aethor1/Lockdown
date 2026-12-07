package com.lockdown.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** days: bit 0 = Monday ... bit 6 = Sunday. start/end: minutes after midnight. end <= start means it runs past midnight. */
data class Schedule(val id: Long, val days: Int, val start: Int, val end: Int)

object LockStore {
    val DEFAULT_BLOCK = setOf(
        "com.google.android.youtube",
        "com.android.chrome",
        "com.instagram.android",
        "com.instagram.barcelona",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.reddit.frontpage",
        "com.twitter.android",
        "com.snapchat.android",
        "com.facebook.katana",
        "com.discord",
        "com.netflix.mediaclient",
        "tv.twitch.android.app",
        "com.pinterest",
    )

    val HARD_BLOCKED = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.android.vending",
    )

    private fun p(c: Context) = c.getSharedPreferences("lockdown", Context.MODE_PRIVATE)

    fun startManual(c: Context, durationMs: Long) {
        val now = System.currentTimeMillis()
        val cur = p(c).getLong("manual_end", 0L)
        val e = p(c).edit().putLong("manual_end", maxOf(now + durationMs, cur))
        if (cur <= now) e.putLong("manual_start", now)
        e.commit()
    }

    fun blocklist(c: Context): Set<String> =
        p(c).getStringSet("block", null)?.toSet()
            ?: DEFAULT_BLOCK.filter { c.packageManager.getLaunchIntentForPackage(it) != null }.toSet()
                .also { p(c).edit().putStringSet("block", it).apply() }

    fun setBlocklist(c: Context, s: Set<String>) {
        if (isLocked(c)) return
        p(c).edit().putStringSet("block", HashSet(s - HARD_BLOCKED)).commit()
    }

    fun isBlocked(c: Context, pkg: String) =
        pkg != c.packageName && (pkg in HARD_BLOCKED || pkg in blocklist(c))

    fun schedules(c: Context): List<Schedule> {
        val arr = JSONArray(p(c).getString("schedules", "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Schedule(o.getLong("id"), o.getInt("days"), o.getInt("start"), o.getInt("end"))
        }
    }

    fun setSchedules(c: Context, list: List<Schedule>) {
        if (isLocked(c)) return
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("days", it.days).put("start", it.start).put("end", it.end))
        }
        p(c).edit().putString("schedules", arr.toString()).commit()
    }

    /** Current lock as (start, end) epoch ms, or null if not locked. */
    fun lockSpan(c: Context, now: Long = System.currentTimeMillis()): Pair<Long, Long>? {
        val spans = schedules(c).mapNotNull { activeWindow(it, now) }.toMutableList()
        val manualEnd = p(c).getLong("manual_end", 0L)
        if (manualEnd > now) spans += p(c).getLong("manual_start", now) to manualEnd
        if (spans.isEmpty()) return null
        return spans.minOf { it.first } to spans.maxOf { it.second }
    }

    /** End of the current lock in epoch ms, or 0 if not locked. */
    fun lockEnd(c: Context, now: Long = System.currentTimeMillis()): Long = lockSpan(c, now)?.second ?: 0L

    fun isLocked(c: Context, now: Long = System.currentTimeMillis()) = lockEnd(c, now) > now

    /** If [s] is running at [now], its (start, end); else null. */
    fun activeWindow(s: Schedule, now: Long): Pair<Long, Long>? {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (back in 0L..1L) { // a window that started today, or last night
            val day = today.minusDays(back)
            if (s.days and (1 shl (day.dayOfWeek.value - 1)) == 0) continue
            val start = wallClock(day, s.start, zone)
            val end = wallClock(if (s.end <= s.start) day.plusDays(1) else day, s.end, zone)
            if (now in start until end) return start to end
        }
        return null
    }

    /** [minute] of [day] as wall-clock time (not "midnight + N min", which is off by an hour on DST days). */
    private fun wallClock(day: LocalDate, minute: Int, zone: ZoneId): Long =
        day.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()

    /** Next scheduled start after [now], or null. */
    fun nextStart(list: List<Schedule>, now: Long): Long? {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return list.flatMap { s ->
            (0L..7L).mapNotNull { d ->
                val day = today.plusDays(d)
                if (s.days and (1 shl (day.dayOfWeek.value - 1)) == 0) null
                else wallClock(day, s.start, zone)
            }
        }.filter { it > now }.minOrNull()
    }
}
