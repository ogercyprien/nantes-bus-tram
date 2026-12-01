package com.bustramnantes.app.presentation.common.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bustramnantes.app.presentation.common.theme.extendedColors

/** Core diameter: sized to the 13-15 sp text it sits beside. */
val LIVE_DOT_SIZE = 6.4.dp

/** Space between the dot and its text. */
val LIVE_DOT_GAP = 10.dp

/** Length of one ring cycle. */
private const val LIVE_CYCLE_MS = 1_500

/** Part of the cycle a ring is visible for (it grows and fades over it, then waits). */
private const val RING_VISIBLE_FRACTION = 0.75f

/** The second ring starts this far into the cycle after the first (0.675 s of 1.5 s). */
private const val SECOND_RING_DELAY = 0.45f

private const val RING_START_ALPHA = 0.8f
private const val RING_END_SCALE = 2.8f
private const val GLOW_ALPHA = 0.6f

/** Ring diameter at the start of its growth: the core plus 1.6 dp on every side. */
private val RING_GROWTH = 1.6.dp

/** How far the glow reaches beyond the core's edge. */
private val GLOW_REACH = 8.dp

/**
 * The real-time cue: a green dot that blinks like a status beacon, emitting rings of fading light.
 * Its only meaning is "this time is live"; the time itself says the rest (bold, `primary`), and a
 * theoretical time is written "17:43 · théorique", so the difference is not carried by colour and
 * motion alone.
 *
 * - core: a filled [size] circle in `extendedColors.live` (the same green in both themes), always
 *   shown;
 * - glow: a soft halo of the same colour, from 60 % alpha at the core's edge to transparent
 *   [GLOW_REACH] further out;
 * - two rings, starting 1.6 dp larger than the core on every side, each over [LIVE_CYCLE_MS]: scale
 *   1 to 2.8 and alpha 0.8 to 0 over the first 75 % of the cycle (eased out), invisible for the
 *   rest; the second starts 45 % of a cycle after the first. One infinite transition drives both,
 *   so a list of rows costs one animated value per dot.
 *
 * The composable **measures as the core only** and draws the glow and rings outside its bounds
 * (they reach about 27 dp across), so rows keep their height; callers leave [LIVE_DOT_GAP] before
 * the text so the rings don't sit on it. Nothing between it and its card may
 * clip. With system animations off ([rememberSystemAnimationsEnabled]) only the core and the glow.
 */
@Composable
fun LiveDot(
    modifier: Modifier = Modifier,
    size: Dp = LIVE_DOT_SIZE,
    color: Color = MaterialTheme.extendedColors.live,
) {
    val animate = rememberSystemAnimationsEnabled()
    val progress: State<Float>? = if (animate) {
        rememberInfiniteTransition(label = "live").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = LIVE_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "live-rings",
        )
    } else {
        null
    }
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Temps réel" },
    ) {
        val coreRadius = this.size.minDimension / 2f
        val glowReach = GLOW_REACH.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                0f to color.copy(alpha = GLOW_ALPHA),
                (coreRadius / (coreRadius + glowReach)) to color.copy(alpha = GLOW_ALPHA),
                1f to Color.Transparent,
                center = center,
                radius = coreRadius + glowReach,
            ),
            radius = coreRadius + glowReach,
        )
        // Read the animated value here, in the draw phase: the rings redraw, nothing recomposes.
        progress?.value?.let { t ->
            val ringRadius = coreRadius + RING_GROWTH.toPx()
            drawRing(t, ringRadius, color)
            drawRing((t + (1f - SECOND_RING_DELAY)) % 1f, ringRadius, color)
        }
        drawCircle(color = color, radius = coreRadius)
    }
}

/** One ring at cycle position [t] (0..1): growing and fading until [RING_VISIBLE_FRACTION], then gone. */
private fun DrawScope.drawRing(t: Float, startRadius: Float, color: Color) {
    if (t >= RING_VISIBLE_FRACTION) return
    val eased = LinearOutSlowInEasing.transform(t / RING_VISIBLE_FRACTION)
    drawCircle(
        color = color.copy(alpha = RING_START_ALPHA * (1f - eased)),
        radius = startRadius * (1f + (RING_END_SCALE - 1f) * eased),
    )
}
