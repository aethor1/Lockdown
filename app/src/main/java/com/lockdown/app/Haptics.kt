package com.lockdown.app

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * System-respecting haptics engine for Lockdown.
 *
 * Call [init] once (e.g. from Application, Activity, or AccessibilityService) before triggering
 * effects; all operations are safe no-ops if [init] has not been called, if [enabled] is false,
 * or if the system touch-feedback setting ([Settings.System.HAPTIC_FEEDBACK_ENABLED]) is off.
 *
 * Note: Rich [Vibrator] effects require `<uses-permission android:name="android.permission.VIBRATE"/>`
 * in AndroidManifest.xml. View-based helpers use [View.performHapticFeedback] and need no permission.
 */
object Haptics {
    private const val PREFS_NAME = "lockdown"
    private const val KEY_HAPTICS = "haptics"

    private const val VIEW_THROTTLE_MS = 55L
    private const val DIAL_DETENT_THROTTLE_MS = 25L
    private const val REJECT_THUD_THROTTLE_MS = 600L

    @Volatile
    private var appContext: Context? = null

    private val lastViewFeedbackAt = AtomicLong(Long.MIN_VALUE)
    private val lastDialDetentAt = AtomicLong(Long.MIN_VALUE)
    private val lastRejectThudAt = AtomicLong(Long.MIN_VALUE)

    private val legacyAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .build()
    }

    /**
     * Initializes the haptics engine with an application [Context]. Safe to call multiple times
     * from any component (Activity, AccessibilityService, etc.).
     */
    fun init(context: Context) {
        appContext = context.applicationContext ?: context
    }

    /**
     * Persisted user toggle for app haptics (SharedPreferences `"lockdown"`, key `"haptics"`,
     * defaults to `true`). Safe no-op on write if [init] has not been called.
     */
    var enabled: Boolean
        get() = appContext?.let { prefs(it).getBoolean(KEY_HAPTICS, true) } ?: true
        set(value) {
            val ctx = appContext ?: return
            prefs(ctx).edit().putBoolean(KEY_HAPTICS, value).apply()
        }

    // -------------------------------------------------------------------------
    // Simple View feedback (throttled to 55 ms)
    // -------------------------------------------------------------------------

    /** Light virtual-key tap feedback on a [View]. */
    fun click(view: View) {
        performViewFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
    }

    /** Subtle clock-tick feedback on a [View]. */
    fun tick(view: View) {
        performViewFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Confirmation feedback on a [View] (`CONFIRM` on API 30+, else `LONG_PRESS`). */
    fun confirm(view: View) {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        performViewFeedback(view, constant)
    }

    // -------------------------------------------------------------------------
    // Rich Vibrator effects (usable from any Context, including AccessibilityService)
    // -------------------------------------------------------------------------

    /**
     * Tactile dial detent for time/duration pickers (throttled to 25 ms).
     *
     * @param major `true` for major stops (e.g. on the hour), `false` for minor detents.
     */
    fun dialDetent(major: Boolean) {
        val vibrator = activeVibrator() ?: return
        if (!tryAcquireThrottle(lastDialDetentAt, DIAL_DETENT_THROTTLE_MS)) return

        runVibratorEffect(vibrator) { v ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val primitive = if (major) {
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                } else {
                    VibrationEffect.Composition.PRIMITIVE_TICK
                }
                if (v.areAllPrimitivesSupported(primitive)) {
                    val scale = if (major) 0.85f else 0.45f
                    return@runVibratorEffect VibrationEffect.startComposition()
                        .addPrimitive(primitive, scale)
                        .compose()
                }
            }
            val fallback = if (major) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK
            VibrationEffect.createPredefined(fallback)
        }
    }

    /**
     * Single ramp pulse intended to be called roughly every ~90 ms while the user holds a button,
     * producing a rising buzz as [progress] moves from `0f` to `1f`.
     */
    fun holdRamp(progress: Float) {
        val vibrator = activeVibrator() ?: return
        val clampedProgress = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
        val scale = (0.08 + 0.9 * clampedProgress.toDouble().pow(1.6)).toFloat().coerceIn(0f, 1f)

        runVibratorEffect(vibrator) { v ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
            ) {
                return@runVibratorEffect VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, scale)
                    .compose()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)
            ) {
                return@runVibratorEffect VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, scale)
                    .compose()
            }
            if (v.hasAmplitudeControl()) {
                val amplitude = (scale * 255f).roundToInt().coerceIn(1, 255)
                VibrationEffect.createWaveform(longArrayOf(0L, 18L), intArrayOf(0, amplitude), -1)
            } else {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            }
        }
    }

    /** Heavy mechanical latch clunk played when a lock engages. */
    fun lockClunk() {
        val vibrator = activeVibrator() ?: return

        runVibratorEffect(vibrator) { v ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                v.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_THUD,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                )
            ) {
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 45)
                    .compose()
            } else {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            }
        }
    }

    /** Cancels any ongoing vibration and plays a quick fall-off cue when an action is aborted. */
    fun abort() {
        val vibrator = activeVibrator() ?: return

        runVibratorEffect(vibrator, cancelFirst = true) { v ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL)
            ) {
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 0.5f)
                    .compose()
            } else {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            }
        }
    }

    /** Firm double-thud rejection cue when a blocked app/action is intercepted (throttled to 600 ms). */
    fun rejectThud() {
        val vibrator = activeVibrator() ?: return
        if (!tryAcquireThrottle(lastRejectThudAt, REJECT_THUD_THROTTLE_MS)) return

        runVibratorEffect(vibrator) { v ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD)
            ) {
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.9f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.9f, 110)
                    .compose()
            } else {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
            }
        }
    }

    /** Low, steady tick for countdown transitions. */
    fun countdownTick() {
        val vibrator = activeVibrator() ?: return

        runVibratorEffect(vibrator) { v ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
            ) {
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.55f)
                    .compose()
            } else {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            }
        }
    }

    /** Rising three-part flourish played when a lock completes and unlocks. */
    fun unlockFlourish() {
        val vibrator = activeVibrator() ?: return

        runVibratorEffect(vibrator) { v ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                v.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_SLOW_RISE,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                )
            ) {
                return@runVibratorEffect VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_SLOW_RISE, 0.5f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.85f, 40)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 30)
                    .compose()
            }
            if (v.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 40L, 60L, 40L),
                    intArrayOf(0, 110, 0, 240),
                    -1,
                )
            } else {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Internals
    // -------------------------------------------------------------------------

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun isHapticsAllowed(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_HAPTICS, true) && isSystemHapticsEnabled(ctx)

    @Suppress("DEPRECATION")
    private fun isSystemHapticsEnabled(ctx: Context): Boolean = try {
        Settings.System.getInt(
            ctx.contentResolver,
            Settings.System.HAPTIC_FEEDBACK_ENABLED,
            1,
        ) != 0
    } catch (_: Throwable) {
        true
    }

    private fun performViewFeedback(view: View, constant: Int) {
        val ctx = appContext ?: return
        if (!isHapticsAllowed(ctx)) return
        if (!tryAcquireThrottle(lastViewFeedbackAt, VIEW_THROTTLE_MS)) return
        try {
            view.performHapticFeedback(constant)
        } catch (_: Throwable) {
            // Ignore unexpected platform errors.
        }
    }

    private fun activeVibrator(): Vibrator? {
        val ctx = appContext ?: return null
        if (!isHapticsAllowed(ctx)) return null
        val vibrator = getVibrator(ctx) ?: return null
        return try {
            if (vibrator.hasVibrator()) vibrator else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun getVibrator(ctx: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Throwable) {
        null
    }

    private inline fun runVibratorEffect(
        vibrator: Vibrator,
        cancelFirst: Boolean = false,
        buildEffect: (Vibrator) -> VibrationEffect?,
    ) {
        try {
            if (cancelFirst) {
                vibrator.cancel()
            }
            val effect = buildEffect(vibrator) ?: return
            play(vibrator, effect)
        } catch (_: Throwable) {
            // Ignore SecurityException (e.g., missing VIBRATE permission) or OEM vibrator errors.
        }
    }

    private fun play(vibrator: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)
            vibrator.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, legacyAudioAttributes)
        }
    }

    private fun tryAcquireThrottle(lastTimestamp: AtomicLong, minIntervalMs: Long): Boolean {
        while (true) {
            val prev = lastTimestamp.get()
            val now = SystemClock.elapsedRealtime()
            if (prev != Long.MIN_VALUE && now - prev < minIntervalMs) return false
            if (lastTimestamp.compareAndSet(prev, now)) return true
        }
    }
}
