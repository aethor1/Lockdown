package com.lockdown.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/** days: bit 0 = Monday ... bit 6 = Sunday. start/end: minutes after midnight. end <= start means it runs past midnight. */
data class Schedule(val id: Long, val days: Int, val start: Int, val end: Int)

object LockStore {
    val DEFAULT_ALLOW = setOf(
        "com.google.android.apps.messaging",
        "com.google.android.apps.youtube.music",
        "com.google.android.dialer",
        "com.google.android.deskclock",
        "com.google.android.apps.maps",
    )

    /** Escape hatches: never usable during a lock, even if allow-listed. */
    val HARD_BLOCKED = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.android.vending",
    )

    /** System surfaces that always keep working (shade, calls, emergency). */
    val ALWAYS_ALLOWED = setOf(
        "android",
        "com.android.systemui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
    )

    private fun p(c: Context) = c.getSharedPreferences("lockdown", Context.MODE_PRIVATE)

    fun startManual(c: Context, durationMs: Long) {
        val end = System.currentTimeMillis() + durationMs
        val cur = p(c).getLong("manual_end", 0L)
        p(c).edit().putLong("manual_end", maxOf(end, cur)).commit()
    }

    fun allowlist(c: Context): Set<String> =
        p(c).getStringSet("allow", null)?.toSet() ?: DEFAULT_ALLOW

    fun setAllowlist(c: Context, s: Set<String>) {
        if (isLocked(c)) return
        p(c).edit().putStringSet("allow", HashSet(s - HARD_BLOCKED)).commit()
    }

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

    /** End of the current lock in epoch ms, or 0 if not locked. */
    fun lockEnd(c: Context, now: Long = System.currentTimeMillis()): Long {
        val manual = p(c).getLong("manual_end", 0L).takeIf { it > now } ?: 0L
        val sched = schedules(c).maxOfOrNull { activeEnd(it, now) } ?: 0L
        return maxOf(manual, sched)
    }

    fun isLocked(c: Context, now: Long = System.currentTimeMillis()) = lockEnd(c, now) > now

    /** If [s] is running at [now], when it ends; else 0. */
    fun activeEnd(s: Schedule, now: Long): Long {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (back in 0L..1L) { // a window that started today, or last night
            val day = today.minusDays(back)
            if (s.days and (1 shl (day.dayOfWeek.value - 1)) == 0) continue
            val start = day.atStartOfDay(zone).plusMinutes(s.start.toLong()).toInstant().toEpochMilli()
            val endDay = if (s.end <= s.start) day.plusDays(1) else day
            val end = endDay.atStartOfDay(zone).plusMinutes(s.end.toLong()).toInstant().toEpochMilli()
            if (now in start until end) return end
        }
        return 0L
    }

    /** Next scheduled start after [now], or null. */
    fun nextStart(list: List<Schedule>, now: Long): Long? {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return list.flatMap { s ->
            (0L..7L).mapNotNull { d ->
                val day = today.plusDays(d)
                if (s.days and (1 shl (day.dayOfWeek.value - 1)) == 0) null
                else day.atStartOfDay(zone).plusMinutes(s.start.toLong()).toInstant().toEpochMilli()
            }
        }.filter { it > now }.minOrNull()
    }
}
