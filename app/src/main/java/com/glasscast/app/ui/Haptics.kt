package com.glasscast.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.platform.LocalContext
import com.glasscast.app.data.HapticStrength
import kotlinx.coroutines.launch
import java.lang.reflect.Constructor
import java.lang.reflect.Method

/**
 * What a touch meant, not what it should feel like.
 *
 * Screens name the intent; this file decides the shape of the buzz and what the
 * motor under it can actually reproduce. That split is the point — otherwise
 * every call site ends up hardcoding a vibration pattern and they drift apart.
 *
 * Everything here is short. The longest pattern is three beats inside ~50ms; a
 * haptic that outlasts the finger stops reading as a response to the tap and
 * starts reading as the phone buzzing at you.
 *
 * What doesn't name one is still felt: a tap that does something gets the
 * light [Tap] ([Haptics.touch]), so no button in the app is dead under a finger.
 */
enum class Haptic {
    /** Lightest beat, for something that repeats while a finger is still down. */
    Tick,

    /** A plain press with no state behind it. */
    Tap,

    /** A discrete choice landing: a tab, a filter pill, the end of a scrub. */
    Select,

    /** A pull that has now gone far enough to count: let go and it happens. */
    Reach,

    /** Turning something on — a light lead-in rising into a firm beat. */
    ToggleOn,

    /** Turning it off — the same pair mirrored, so it falls away. */
    ToggleOff,

    /** Playback starting: swells into the beat that lands. */
    Resume,

    /** Playback stopping: lands first, then releases. */
    Pause,

    /** Jumping forward — an accelerating triplet. */
    SkipForward,

    /** Jumping back — [SkipForward] reversed, which is what makes the pair legible. */
    SkipBack,

    /** Something growing to fill the screen: the mini player opening. */
    Expand,

    /** Held long enough: what was under the finger lifts and its menu opens. The firmest there is. */
    Hold
}

class Haptics internal constructor(context: Context) {
    private val app = context.applicationContext
    /** Off, or at the strength chosen in Settings › Appearance (2.6.5). */
    fun play(haptic: Haptic) {
        val now = SystemClock.uptimeMillis()
        // The same one again at once is one touch told twice (a switch, and the row it's in).
        if (haptic == lately && now - last < TWICE) return
        last = now
        lately = haptic
        val settings = runCatching { (app as com.glasscast.app.GlassCastApp).settings }.getOrNull()
        if (settings != null && !settings.haptics.value) return
        HapticMotor.of(app)?.play(haptic, settings?.hapticStrength?.value ?: HapticStrength.MEDIUM)
    }

    /**
     * A tap that did something, after it has: the light one, unless what it
     * did has just been felt already as something more (play, a switch).
     */
    fun touch() {
        if (SystemClock.uptimeMillis() - last > SAID) play(Haptic.Tap)
    }

    internal companion object {
        /** When the last one played, from anywhere in the app. */
        @Volatile
        private var last = 0L

        @Volatile
        private var lately: Haptic? = null

        /** How long ago a haptic can be and still have been this tap's own. */
        private const val SAID = 90L
        private const val TWICE = 24L

        /** Finds out what the phone can do ahead of the first touch. Not on the main thread. */
        fun warm(context: Context) {
            runCatching { HapticMotor.of(context.applicationContext) }
        }
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val context = LocalContext.current
    return remember(context) { Haptics(context) }
}

// ---- Taps that don't say ----

/** Plays the light tap when [source]'s press is let go of and nothing else has been felt for it ([Haptics.touch]). */
@Composable
internal fun FeltTaps(source: InteractionSource) {
    val haptics = rememberHaptics()
    LaunchedEffect(source) { source.interactions.collect { if (it is PressInteraction.Release) haptics.touch() } }
}

/**
 * Material's theme, and with it the app's own answer to a press, which is the
 * ripple and a light tap. Every theme inside another puts the plain ripple
 * back, so they all go through here.
 */
@Composable
internal fun FeltTheme(colorScheme: ColorScheme, typography: Typography = MaterialTheme.typography, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colorScheme, typography = typography) {
        val seen = LocalIndication.current
        val haptics = rememberHaptics()
        val felt = remember(seen, haptics) { if (seen is IndicationNodeFactory && seen !is FeltIndication) FeltIndication(seen, haptics) else seen }
        CompositionLocalProvider(LocalIndication provides felt, content = content)
    }
}

/** [seen], and felt. */
private data class FeltIndication(private val seen: IndicationNodeFactory, private val haptics: Haptics) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FeltNode(interactionSource, seen.create(interactionSource), haptics)
}

private class FeltNode(private val source: InteractionSource, seen: DelegatableNode, private val haptics: Haptics) : DelegatingNode() {
    init {
        delegate(seen)
    }

    override fun onAttach() {
        coroutineScope.launch { source.interactions.collect { if (it is PressInteraction.Release) haptics.touch() } }
    }
}

// ---- What each one is ----

/**
 * One beat: which short primitive to strike, how hard relative to its nominal
 * strength, and how long to wait after the previous beat.
 *
 * Only genuinely short primitives are used. The platform also offers rises,
 * falls and thuds, and those run 80–500ms — long enough that a two-beat pattern
 * built from them would still be going after the screen had finished
 * responding.
 *
 * The pulses are for a motor that has none of them. It needs ten milliseconds
 * or more just to get moving: at 8 and 14 a tick was next to nothing.
 */
private class Beat(val kind: Kind, val scale: Float, val gapMs: Long) {
    enum class Kind(val pulseMs: Long, val amplitude: Int) {
        Tick(12, 150),
        LowTick(14, 130),
        Click(20, 235)
    }
}

private fun rhythmOf(haptic: Haptic): List<Beat> = when (haptic) {
    Haptic.Tick -> listOf(Beat(Beat.Kind.Tick, 0.45f, 0))
    Haptic.Tap -> listOf(Beat(Beat.Kind.Click, 0.45f, 0))
    Haptic.Select -> listOf(
        Beat(Beat.Kind.Tick, 0.40f, 0),
        Beat(Beat.Kind.Click, 0.75f, 18)
    )
    Haptic.Reach -> listOf(Beat(Beat.Kind.Click, 0.70f, 0))
    Haptic.ToggleOn -> listOf(
        Beat(Beat.Kind.Tick, 0.40f, 0),
        Beat(Beat.Kind.Click, 0.90f, 14)
    )
    Haptic.ToggleOff -> listOf(
        Beat(Beat.Kind.Click, 0.75f, 0),
        Beat(Beat.Kind.Tick, 0.30f, 14)
    )
    Haptic.Resume -> listOf(
        Beat(Beat.Kind.LowTick, 0.50f, 0),
        Beat(Beat.Kind.Click, 0.90f, 22)
    )
    Haptic.Pause -> listOf(
        Beat(Beat.Kind.Click, 0.90f, 0),
        Beat(Beat.Kind.LowTick, 0.40f, 22)
    )
    Haptic.SkipForward -> listOf(
        Beat(Beat.Kind.Tick, 0.40f, 0),
        Beat(Beat.Kind.Tick, 0.55f, 16),
        Beat(Beat.Kind.Click, 0.70f, 16)
    )
    Haptic.SkipBack -> listOf(
        Beat(Beat.Kind.Click, 0.70f, 0),
        Beat(Beat.Kind.Tick, 0.55f, 16),
        Beat(Beat.Kind.Tick, 0.40f, 16)
    )
    Haptic.Expand -> listOf(
        Beat(Beat.Kind.Tick, 0.30f, 0),
        Beat(Beat.Kind.Tick, 0.45f, 12),
        Beat(Beat.Kind.Click, 0.60f, 12)
    )
    Haptic.Hold -> listOf(
        Beat(Beat.Kind.LowTick, 0.60f, 0),
        Beat(Beat.Kind.Click, 1f, 10)
    )
}

/**
 * The same, for a phone that plays whole effects of its own rather than beats:
 * how firm, on [PhoneMotor]'s nine steps from 0, and for some a second one
 * just behind the first. Two that are about forty milliseconds apart are felt
 * as one with a shape to it; any closer and the motor is still busy.
 */
private class Steps(val first: Int, val second: Int = -1, val gapMs: Long = 0)

private fun stepsOf(haptic: Haptic): Steps = when (haptic) {
    Haptic.Tick -> Steps(2)
    Haptic.Tap -> Steps(4)
    Haptic.Select -> Steps(5)
    Haptic.Reach -> Steps(5)
    Haptic.ToggleOn -> Steps(3, 7, 42)
    Haptic.ToggleOff -> Steps(5, 2, 42)
    Haptic.Resume -> Steps(8)
    Haptic.Pause -> Steps(7)
    Haptic.SkipForward -> Steps(3, 6, 46)
    Haptic.SkipBack -> Steps(6, 3, 46)
    Haptic.Expand -> Steps(7)
    Haptic.Hold -> Steps(8)
}

private const val TOP = 8

/**
 * The motor of an OPPO, OnePlus or realme phone, asked the way the phone's own
 * screens ask.
 *
 * Android's short primitives aren't there on these phones, and that left the
 * app with pulses so short that the motor had hardly got going when they were
 * over. The rest of the phone felt fine all the while, because it plays a
 * library of effects made for that motor, through a service of the system's
 * own ("linearmotor"). It isn't part of Android's SDK, so it's found by name,
 * and everything here is ready for it not to be there or not to answer: then
 * it's Android's own effects ([HapticMotor]).
 */
private class PhoneMotor private constructor(private val service: Any, private val strike: Method, private val effects: List<Any>) {
    /** False once it has refused: it won't be asked again. */
    fun play(step: Int): Boolean = runCatching { strike.invoke(service, effects[step.coerceIn(0, TOP)]) }.isSuccess

    companion object {
        private const val EFFECT = "com.oplus.os.WaveformEffect"

        @SuppressLint("WrongConstant", "PrivateApi")
        fun find(context: Context): PhoneMotor? = runCatching {
            val service = context.getSystemService("linearmotor") ?: return null
            val effect = Class.forName(EFFECT)
            val maker = Class.forName("$EFFECT\$Builder")
            val new: Constructor<*> = maker.getDeclaredConstructor()
            val type = maker.getMethod("setEffectType", Int::class.javaPrimitiveType)
            val force = maker.getMethod("setEffectStrength", Int::class.javaPrimitiveType)
            val aside = runCatching { maker.getMethod("setAsynchronous", Boolean::class.javaPrimitiveType) }.getOrNull()
            val build = maker.getMethod("build")
            val strike = service.javaClass.methods.first { it.name == "vibrate" && it.parameterTypes.size == 1 && it.parameterTypes[0].isAssignableFrom(effect) }
            fun number(name: String, usual: Int) = runCatching { effect.getField(name).getInt(null) }.getOrDefault(usual)
            // Weakest to firmest: three effects, each at three strengths.
            val kinds = listOf(number("EFFECT_WEAKEST_SHORT_VIBRATE_ONCE", 0), number("EFFECT_WEAK_SHORT_VIBRATE_ONCE", 1), number("EFFECT_MODERATE_SHORT_VIBRATE_ONCE", 2))
            val forces = listOf(number("STRENGTH_LIGHT", 0), number("STRENGTH_MEDIUM", 1), number("STRENGTH_STRONG", 2))
            val effects = kinds.flatMap { k ->
                forces.map { f ->
                    val b = new.newInstance()
                    type.invoke(b, k)
                    force.invoke(b, f)
                    aside?.let { runCatching { it.invoke(b, true) } }
                    build.invoke(b)!!
                }
            }
            PhoneMotor(service, strike, effects)
        }.getOrNull()
    }
}

/**
 * Works out once what this phone can do, then renders every [Haptic] into the
 * best effect available to it:
 *
 *  1. **The phone's own effects** (OPPO, OnePlus, realme; [PhoneMotor]).
 *  2. **Composition** (API 30+ with primitive support). Real rhythmic haptics —
 *     the beats go to the vibrator as primitives and it reproduces their
 *     character, not just their timing.
 *  3. **Android's named effects**, where the phone says it has them: a tick, a
 *     click and a heavy click, each made for its motor. One a haptic, no rhythm.
 *  4. **Waveform with amplitude control.** The same rhythm as on-pulses of
 *     varying strength. Cruder, still clearly a pattern.
 *  5. **Plain waveform.** One volume, so only timing survives, and the pulses
 *     have to be longer to be felt at all — which is why this tier drops a
 *     three-beat pattern to its outer two rather than running past ~80ms.
 *
 * Effects are immutable, so each is compiled on first use and kept.
 */
private class HapticMotor private constructor(
    private val vibrator: Vibrator,
    private var own: PhoneMotor?,
    private val canCompose: Boolean,
    private val hasNamed: Boolean,
    private val canScaleAmplitude: Boolean
) {
    private val compiled = HashMap<Pair<Haptic, HapticStrength>, VibrationEffect>()

    /** Where a second effect waits for its moment. */
    private val later by lazy { Handler(HandlerThread("haptics").apply { start() }.looper) }

    /**
     * How much harder to strike than the nominal strengths (2.5), where an
     * OPPO, OnePlus or realme phone is left with primitives or pulses: they
     * come out far softer there than on others.
     */
    private val gain: Float = if (Build.MANUFACTURER.lowercase(java.util.Locale.ROOT) in Softer) 1.8f else 1f

    fun play(haptic: Haptic, strength: HapticStrength) {
        own?.let { motor ->
            val steps = stepsOf(haptic)
            val shift = shiftOf(strength)
            if (motor.play(steps.first + shift)) {
                if (steps.second >= 0) later.postDelayed({ motor.play(steps.second + shift) }, steps.gapMs)
                return
            }
            own = null
            Log.i("GlassCast", "Haptics: the phone's own motor didn't answer")
        }
        val effect = synchronized(compiled) {
            compiled.getOrPut(haptic to strength) { compile(haptic, strength) }
        }
        runCatching { vibrator.vibrate(effect) }
    }

    /** Which way, and how far, along the steps each strength is from as tuned. */
    private fun shiftOf(strength: HapticStrength): Int = when (strength) {
        HapticStrength.SOFT -> -2
        HapticStrength.MEDIUM -> 0
        HapticStrength.STRONG -> 2
    }

    /** How much harder than as tuned each strength strikes. */
    private fun factorOf(strength: HapticStrength): Float = when (strength) {
        HapticStrength.SOFT -> 0.55f
        HapticStrength.MEDIUM -> 1f
        HapticStrength.STRONG -> 2.4f
    }

    private fun compile(haptic: Haptic, strength: HapticStrength): VibrationEffect = when {
        canCompose && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> composed(rhythmOf(haptic), strength)
        hasNamed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> named(stepsOf(haptic), strength)
        canScaleAmplitude -> waveform(rhythmOf(haptic), coarse = false, strength = strength)
        else -> waveform(rhythmOf(haptic), coarse = true, strength = strength)
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun composed(beats: List<Beat>, strength: HapticStrength): VibrationEffect {
        val builder = VibrationEffect.startComposition()
        val factor = factorOf(strength)
        beats.forEach { beat ->
            // Strong: every beat a click, the firmest short primitive. A tick
            // at full strength is still a tick, and on some motors that's
            // hardly there at all.
            val primitive = when {
                strength == HapticStrength.STRONG -> VibrationEffect.Composition.PRIMITIVE_CLICK
                beat.kind == Beat.Kind.Tick -> VibrationEffect.Composition.PRIMITIVE_TICK
                beat.kind == Beat.Kind.LowTick -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                else -> VibrationEffect.Composition.PRIMITIVE_CLICK
            }
            builder.addPrimitive(primitive, (beat.scale * gain * factor).coerceIn(0.05f, 1f), beat.gapMs.toInt())
        }
        return builder.compose()
    }

    /** The firmer of its two steps, as one of three. */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun named(steps: Steps, strength: HapticStrength): VibrationEffect {
        val step = maxOf(steps.first, steps.second) + shiftOf(strength)
        return VibrationEffect.createPredefined(
            when {
                step <= 2 -> VibrationEffect.EFFECT_TICK
                step <= 6 -> VibrationEffect.EFFECT_CLICK
                else -> VibrationEffect.EFFECT_HEAVY_CLICK
            }
        )
    }

    private fun waveform(beats: List<Beat>, coarse: Boolean, strength: HapticStrength): VibrationEffect {
        val factor = factorOf(strength)
        // On a single-volume motor a short pulse is below the threshold of
        // feeling, so pulses are stretched — and a three-beat pattern loses its
        // middle beat rather than becoming a long rumble.
        val used = if (coarse && beats.size > 2) listOf(beats.first(), beats.last()) else beats

        val timings = ArrayList<Long>()
        val amplitudes = ArrayList<Int>()
        used.forEachIndexed { index, beat ->
            if (index > 0 || beat.gapMs > 0) {
                timings.add(beat.gapMs.coerceAtLeast(if (index == 0) 0 else 1))
                amplitudes.add(0)
            }
            // One volume: only the length can say how hard.
            timings.add(if (coarse) (beat.kind.pulseMs * 1.4f * factor.coerceIn(0.75f, 1.5f)).toLong() else beat.kind.pulseMs)
            amplitudes.add(
                if (coarse) 255
                else (beat.kind.amplitude * beat.scale * gain * factor).toInt().coerceIn(1, 255)
            )
        }

        return if (canScaleAmplitude && !coarse) {
            VibrationEffect.createWaveform(timings.toLongArray(), amplitudes.toIntArray(), -1)
        } else {
            VibrationEffect.createWaveform(timings.toLongArray(), -1)
        }
    }

    companion object {
        private val Softer = setOf("oppo", "oneplus", "realme")

        private var cached: HapticMotor? = null
        private var probed = false

        @Synchronized
        fun of(context: Context): HapticMotor? {
            if (probed) return cached
            probed = true

            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                    ?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            if (vibrator == null || !vibrator.hasVibrator()) return null

            val canCompose = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                runCatching {
                    vibrator.areAllPrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                        VibrationEffect.Composition.PRIMITIVE_CLICK
                    )
                }.getOrDefault(false)
            val hasNamed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                runCatching {
                    vibrator.areAllEffectsSupported(
                        VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_CLICK, VibrationEffect.EFFECT_HEAVY_CLICK
                    ) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
                }.getOrDefault(false)
            val own = if (Build.MANUFACTURER.lowercase(java.util.Locale.ROOT) in Softer) PhoneMotor.find(context) else null

            // Which it is, for a phone that isn't felt as it should be.
            Log.i("GlassCast", "Haptics: " + when {
                own != null -> "the phone's own motor"
                canCompose -> "primitives"
                hasNamed -> "named effects"
                else -> "pulses"
            })
            cached = HapticMotor(vibrator, own, canCompose, hasNamed, vibrator.hasAmplitudeControl())
            return cached
        }
    }
}
