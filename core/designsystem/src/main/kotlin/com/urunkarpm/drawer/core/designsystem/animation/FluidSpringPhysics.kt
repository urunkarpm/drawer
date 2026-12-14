package com.urunkarpm.drawer.core.designsystem.animation

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationResult
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign

/**
 * iOS-grade fluid physics and spring animation system.
 *
 * Core Principles:
 * 1. Fluid Spring Timings: Apple's core design language uses critically damped and underdamped
 *    spring systems with settling duration around 320ms.
 * 2. Velocity Interruption & Momentum Handoff: Mid-motion interruptions capture the exact
 *    pixel-per-second momentum of the touch interaction and inject it as the initialVelocity
 *    of the concluding animation.
 * 3. Rubber-Banding: When dragged past limits, structural limits are enforced using Apple's
 *    non-linear curve: d = (x * c) / (x + c).
 */
object FluidSpringPhysics {

    /**
     * Target settling duration around 320ms.
     */
    const val FLUID_SETTLING_DURATION_MS = 320

    /**
     * Stiffness calculated for ~320ms settling time in second-order differential equation.
     */
    const val FLUID_STIFFNESS = 380f

    /**
     * Underdamped ratio providing natural Apple-like fluid feel with minimal settling bounce.
     */
    const val FLUID_DAMPING_RATIO = 0.82f

    /**
     * Critically damped ratio (zeta = 1.0f) for 100% bounce-free, crisp settling.
     */
    const val CRITICALLY_DAMPED_RATIO = Spring.DampingRatioNoBouncy // 1.0f

    /**
     * Creates a fluid underdamped spring spec settling around 320ms.
     */
    fun <T> fluidSpring(
        dampingRatio: Float = FLUID_DAMPING_RATIO,
        stiffness: Float = FLUID_STIFFNESS,
        visibilityThreshold: T? = null
    ): SpringSpec<T> = spring(
        dampingRatio = dampingRatio,
        stiffness = stiffness,
        visibilityThreshold = visibilityThreshold
    )

    /**
     * Creates a critically damped spring spec settling around 320ms without overshoot.
     */
    fun <T> criticallyDampedSpring(
        stiffness: Float = FLUID_STIFFNESS,
        visibilityThreshold: T? = null
    ): SpringSpec<T> = spring(
        dampingRatio = CRITICALLY_DAMPED_RATIO,
        stiffness = stiffness,
        visibilityThreshold = visibilityThreshold
    )

    /**
     * Apple's non-linear rubber-band displacement formula:
     * d = (x * c) / (x + c)
     *
     * Properties:
     * - At x = 0, d = 0.
     * - As x -> infinity, d -> c (asymptote / structural limit).
     * - Near 0, derivative is 1 (feels 1:1 to finger touch, then progressively resists).
     *
     * @param distance Actual finger distance past the boundary (x >= 0)
     * @param coefficient Structural limit coefficient (c > 0)
     * @return Visible rubber-band displacement (d)
     */
    fun rubberBand(distance: Float, coefficient: Float = 360f): Float {
        if (distance <= 0f) return 0f
        return (distance * coefficient) / (distance + coefficient)
    }

    /**
     * Bidirectional signed rubber-banding for a single displacement offset from 0.
     */
    fun signedRubberBand(distance: Float, coefficient: Float = 360f): Float {
        val magnitude = abs(distance)
        val rb = rubberBand(magnitude, coefficient)
        return sign(distance) * rb
    }

    /**
     * Clamps displacement within [minLimit, maxLimit] with rubber-banding resistance past the limits.
     *
     * @param value Current raw position
     * @param minLimit Lower boundary
     * @param maxLimit Upper boundary
     * @param coefficient Resistance coefficient
     */
    fun boundedRubberBand(
        value: Float,
        minLimit: Float,
        maxLimit: Float,
        coefficient: Float = 360f
    ): Float {
        return when {
            value < minLimit -> minLimit - rubberBand(minLimit - value, coefficient)
            value > maxLimit -> maxLimit + rubberBand(value - maxLimit, coefficient)
            else -> value
        }
    }

    /**
     * Smooth C1-continuous cosine bell curve in [0f, 1f] for proximity magnification
     * (e.g., AlphabetIndexBar wave scrubbing, DockBar hover magnification).
     * Returns 1f at distance = 0, decaying smoothly to 0f at distance >= radiusPx.
     */
    fun cosineWaveWeight(distancePx: Float, radiusPx: Float): Float {
        if (radiusPx <= 0f) return 0f
        val d = abs(distancePx)
        if (d >= radiusPx) return 0f
        return 0.5f * (1f + cos((PI * d / radiusPx).toFloat()))
    }

    /**
     * Capped per-item stagger delay (ms) so long lists stay responsive.
     */
    fun staggerDelayMs(index: Int, perItemMs: Int = 18, maxDelayMs: Int = 120): Int {
        if (index <= 0 || perItemMs <= 0 || maxDelayMs <= 0) return 0
        return (index * perItemMs).coerceAtMost(maxDelayMs)
    }
}

/**
 * Returns false when the system animator duration scale is explicitly set to 0
 * (e.g., Developer Options / Accessibility "Remove animations"), allowing
 * motion-heavy effects to degrade cleanly to instant/crossfade.
 * Refreshes on ON_RESUME so changes in System Settings take effect immediately
 * without per-frame or per-scroll binder calls.
 */
@Composable
fun rememberMotionEnabled(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var motionEnabled by remember(context) {
        mutableStateOf(readAnimatorScaleEnabled(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                motionEnabled = readAnimatorScaleEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return motionEnabled
}

/**
 * Tracks whether the host lifecycle is currently RESUMED so ambient/infinite
 * animations can pause immediately on screen-off or backgrounding for zero
 * idle battery drain.
 */
@Composable
fun rememberIsResumed(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return isResumed
}

private fun readAnimatorScaleEnabled(context: android.content.Context): Boolean {
    return try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) > 0f
    } catch (_: Throwable) {
        true
    }
}

/**
 * Concludes an animation with seamless velocity handoff, injecting finger momentum (px/sec)
 * as the initialVelocity of the spring.
 */
suspend fun Animatable<Float, AnimationVector1D>.animateWithVelocityHandoff(
    targetValue: Float,
    initialVelocity: Float = 0f,
    dampingRatio: Float = FluidSpringPhysics.FLUID_DAMPING_RATIO,
    stiffness: Float = FluidSpringPhysics.FLUID_STIFFNESS
): AnimationResult<Float, AnimationVector1D> {
    return animateTo(
        targetValue = targetValue,
        animationSpec = spring(
            dampingRatio = dampingRatio,
            stiffness = stiffness
        ),
        initialVelocity = initialVelocity
    )
}
