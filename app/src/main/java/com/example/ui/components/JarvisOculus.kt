package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.models.EyeKind
import com.example.data.models.FocusTheme
import com.example.data.models.OculusState
import com.example.ui.animations.Mo
import com.example.ui.theme.ItachiColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)
private data class Projected(val pos: Offset, val z: Float, val scale: Float)

private fun Vec3.rotateX(rad: Float): Vec3 {
    val c = cos(rad)
    val s = sin(rad)
    return Vec3(x, y * c - z * s, y * s + z * c)
}

private fun Vec3.rotateY(rad: Float): Vec3 {
    val c = cos(rad)
    val s = sin(rad)
    return Vec3(x * c + z * s, y, -x * s + z * c)
}

private fun Vec3.rotateZ(rad: Float): Vec3 {
    val c = cos(rad)
    val s = sin(rad)
    return Vec3(x * c - y * s, x * s + y * c, z)
}

private fun Vec3.project(center: Offset, scaleR: Float, fov: Float = 3.2f): Projected {
    val denom = (fov + z).coerceAtLeast(0.45f)
    val k = fov / denom
    return Projected(
        pos = Offset(center.x + x * scaleR * k, center.y + y * scaleR * k),
        z = z,
        scale = k
    )
}

// Deterministic organic iris fibre properties (allocated once, zero per-frame GC)
private val FibrePhase = FloatArray(136) { i ->
    ((i * 137.508f) % 360f) * (PI / 180.0).toFloat()
}
private val FibreInner = FloatArray(136) { i ->
    0.26f + ((i * 73) % 100) / 1000f
}
private val FibreOuter = FloatArray(136) { i ->
    0.84f + ((i * 41) % 110) / 1000f
}
private val FibreBright = FloatArray(136) { i ->
    0.20f + ((i * 59) % 100) / 145f
}
private val FibreWave = FloatArray(136) { i ->
    (((i * 29) % 100) / 100f - 0.5f) * 0.085f
}

/**
 * Photorealistic 3D glossy eye orb floating freely in unboxed AR space:
 * - Deep spherical corneal shading, dark glossy limbal ring, sculpted collarette ridge
 * - 136 organic radial iris stroma fibres & micro-crypts across ALL 3 modes
 * - True 3D optical parallax (pupil sits deep behind the curved glass dome)
 * - Curved studio softbox highlight + subsurface bounce light + Fresnel rim
 * - Unclipped free-floating 3D orbital rings (ZERO square corner brackets, ZERO box feel)
 * - Interactive drag-to-orbit with spring return; tap cycles Cyan -> Crimson -> Deep focus Gold
 * - Crimson 3D renders a 3-blade curved black pinwheel with a crimson center core
 * - Cyan 3D renders a 12-ray wavy solar-flame emblem inside an asymmetric crescent energy ring
 */
@Composable
fun JarvisOculusDial(
    state: OculusState,
    deepFocus: Boolean,
    eyeKind: EyeKind,
    lessMotion: Boolean,
    voiceLevels: List<Float>,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 320.dp,
    bootProgress: Float = 1f,
    onClick: () -> Unit = {}
) {
    val focusTheme = LocalFocusTheme.current
    val accent = activeAccent(deepFocus)
    val ink = activeInk(deepFocus)

    var targetYaw by remember { mutableFloatStateOf(0f) }
    var targetPitch by remember { mutableFloatStateOf(0f) }
    val userYaw by animateFloatAsState(
        targetValue = targetYaw,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.72f),
        label = "eye_yaw"
    )
    val userPitch by animateFloatAsState(
        targetValue = targetPitch,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.72f),
        label = "eye_pitch"
    )

    val phase = if (!lessMotion) {
        val transition = rememberInfiniteTransition(label = "eye_phase")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (state) {
                        OculusState.Thinking -> 5400
                        OculusState.Listening, OculusState.Speaking -> 11000
                        OculusState.Ambient -> 18000
                    },
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase_rad"
        )
        value
    } else {
        0.4f
    }

    val pulse = if (!lessMotion && (state == OculusState.Listening || state == OculusState.Speaking)) {
        val transition = rememberInfiniteTransition(label = "eye_pulse")
        val value by transition.animateFloat(
            initialValue = 0.92f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        )
        value
    } else {
        1f
    }

    Canvas(
        modifier = modifier
            .size(sizeDp)
            .aspectRatio(1f)
            .graphicsLayer { clip = false }
            .testTag("jarvis_oculus")
            .semantics { contentDescription = "JARVIS 3D floating eye, ${state.label}, ${focusTheme.label}" }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClick() })
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        targetYaw = 0f
                        targetPitch = 0f
                    },
                    onDragCancel = {
                        targetYaw = 0f
                        targetPitch = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        targetYaw = (targetYaw + dragAmount.x * 0.008f).coerceIn(-0.68f, 0.68f)
                        targetPitch = (targetPitch - dragAmount.y * 0.007f).coerceIn(-0.52f, 0.52f)
                    }
                )
            }
    ) {
        val q = Mo.out(bootProgress)
        val bobY = if (lessMotion) 0f else sin(phase * 2f) * (size.minDimension * 0.015f)
        val center = Offset(size.width / 2f, size.height * 0.48f + bobY)
        val irisR = size.minDimension * 0.305f * (0.80f + 0.20f * q)

        // Gentle organic gaze drift + interactive drag tilt
        val yaw = userYaw + if (lessMotion) 0f else sin(phase) * 0.14f
        val pitch = userPitch + if (lessMotion) 0f else cos(phase * 0.8f) * 0.10f

        // Seamless unboxed volumetric halo fading strictly to zero alpha before canvas edges
        val haloR = (size.minDimension * 0.495f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to when (focusTheme) {
                        FocusTheme.Crimson -> Color(0x66FF1E26)
                        FocusTheme.DeepGold -> Color(0x52FFA326)
                        FocusTheme.Standard -> Color(0x4D1E90FF)
                    },
                    0.46f to accent.copy(alpha = 0.16f * q),
                    0.78f to accent.copy(alpha = 0.04f * q),
                    1.0f to Color.Transparent
                ),
                center = center,
                radius = haloR
            ),
            radius = haloR,
            center = center
        )

        // Rear 3D orbital rings passing behind the floating eye
        drawFreeOrbitalRings(center, irisR * 1.44f, phase, yaw, pitch, accent, ink, backPass = true, q = q)

        // Soft levitation shadow pool far below in free space
        val poolY = (center.y + irisR * 1.38f).coerceAtMost(size.height * 0.90f)
        val poolW = irisR * 1.65f
        val poolH = irisR * 0.18f
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.22f * q), Color.Transparent),
                center = Offset(center.x, poolY),
                radius = poolW * 0.52f
            ),
            topLeft = Offset(center.x - poolW / 2f, poolY - poolH / 2f),
            size = Size(poolW, poolH)
        )

        // Eye body itself
        if (eyeKind == EyeKind.ApertureIris) {
            drawPhotorealAperture(center, irisR, phase, yaw, pitch, focusTheme, accent, ink, pulse)
        } else {
            drawPhotorealIris(center, irisR, state, focusTheme, phase, yaw, pitch, accent, ink, pulse)
        }

        // Front 3D orbital rings sweeping gracefully across open space in front of the eye
        drawFreeOrbitalRings(center, irisR * 1.44f, phase, yaw, pitch, accent, ink, backPass = false, q = q)

        // Subtle curved 3D voice halo when Listening / Speaking
        if (state == OculusState.Listening || state == OculusState.Speaking) {
            draw3DVoiceHalo(center, irisR * 1.26f, phase, yaw, pitch, voiceLevels, accent, pulse)
        }

        // Soft horizontal optical anamorphic flare fading smoothly to zero at canvas edges
        if (deepFocus) {
            val flareHalfW = size.width * 0.49f
            drawOval(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.18f to accent.copy(alpha = 0.16f * q),
                        0.46f to accent.copy(alpha = 0.42f * q),
                        0.50f to Color.White.copy(alpha = 0.55f * q),
                        0.54f to accent.copy(alpha = 0.42f * q),
                        0.82f to accent.copy(alpha = 0.16f * q),
                        1.0f to Color.Transparent
                    ),
                    startX = center.x - flareHalfW,
                    endX = center.x + flareHalfW
                ),
                topLeft = Offset(center.x - flareHalfW, center.y - irisR * 0.042f),
                size = Size(flareHalfW * 2f, irisR * 0.084f)
            )
        }
    }
}

private fun DrawScope.drawPhotorealIris(
    center: Offset,
    R: Float,
    state: OculusState,
    focusTheme: FocusTheme,
    phase: Float,
    yaw: Float,
    pitch: Float,
    accent: Color,
    ink: Color,
    pulse: Float
) {
    // Realistic subtle 3D eyeball dome shift for iris + deeper shift for recessed pupil
    val irisCenter = Vec3(0f, 0f, -0.08f).rotateX(pitch).rotateY(yaw).project(center, R).pos
    val pupilCenter = Vec3(0f, 0f, -0.22f).rotateX(pitch).rotateY(yaw).project(center, R).pos

    // 1. Soft dark glossy scleral socket / ambient occlusion cushion so orb floats cleanly
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF040102), Color(0xCC010205), Color.Transparent),
            center = center,
            radius = R * 1.16f
        ),
        radius = R * 1.16f,
        center = center
    )

    // Color palette per mode modeled after real high-contrast macro iris photography
    val coreHighlight: Color
    val midIris: Color
    val outerVelvet: Color
    val limbalColor: Color
    val fibreHi: Color
    val fibreLo: Color

    when (focusTheme) {
        FocusTheme.Crimson -> {
            coreHighlight = Color(0xFFFF3A3F)
            midIris = Color(0xFFC40C14)
            outerVelvet = Color(0xFF5A0307)
            limbalColor = Color(0xFF090001)
            fibreHi = Color(0xFFFF6D63)
            fibreLo = Color(0xFF3E0004)
        }
        FocusTheme.DeepGold -> {
            coreHighlight = Color(0xFFFFCA55)
            midIris = Color(0xFFD17A12)
            outerVelvet = Color(0xFF4F2702)
            limbalColor = Color(0xFF0D0601)
            fibreHi = Color(0xFFFFE59E)
            fibreLo = Color(0xFF3B1B00)
        }
        FocusTheme.Standard -> {
            coreHighlight = Color(0xFF5BD4FF)
            midIris = Color(0xFF0B6BD6)
            outerVelvet = Color(0xFF031F4E)
            limbalColor = Color(0xFF010812)
            fibreHi = Color(0xFFA6EAFF)
            fibreLo = Color(0xFF021330)
        }
    }

    // Clip all iris layers strictly inside the smooth spherical eye aperture
    val sphereClip = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(center = center, radius = R))
    }

    clipPath(sphereClip) {
        // 2. Deep radial iris base gradient (centered slightly on irisCenter for 3D depth)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to coreHighlight,
                    0.28f to coreHighlight,
                    0.54f to midIris,
                    0.82f to outerVelvet,
                    0.94f to limbalColor,
                    1.0f to limbalColor
                ),
                center = irisCenter,
                radius = R * 1.06f
            ),
            radius = R * 1.08f,
            center = center
        )

        // 3. 136 Organic curved radial iris stroma fibres & micro-crypts
        val spinSlow = phase * 0.08f
        for (i in 0 until 136) {
            val angle = FibrePhase[i] + spinSlow
            val ca = cos(angle)
            val sa = sin(angle)
            val perpX = -sa
            val perpY = ca
            val rIn = R * FibreInner[i]
            val rOut = R * FibreOuter[i]
            val rMid = (rIn + rOut) * 0.52f
            val wave = R * FibreWave[i]

            val p0 = Offset(irisCenter.x + ca * rIn, irisCenter.y + sa * rIn)
            val pm = Offset(irisCenter.x + ca * rMid + perpX * wave, irisCenter.y + sa * rMid + perpY * wave)
            val p1 = Offset(irisCenter.x + ca * rOut, irisCenter.y + sa * rOut)

            val isHighlight = (i % 3 != 0)
            val strokeColor = if (isHighlight) {
                fibreHi.copy(alpha = FibreBright[i] * 0.42f)
            } else {
                fibreLo.copy(alpha = FibreBright[i] * 0.58f)
            }
            val path = Path().apply {
                moveTo(p0.x, p0.y)
                quadraticTo(pm.x, pm.y, p1.x, p1.y)
            }
            drawPath(
                path = path,
                color = strokeColor,
                style = Stroke(width = (if (isHighlight) 1.35f else 1.9f), cap = StrokeCap.Round)
            )
        }

        // 4. Sculpted concentric collarette ring ridge (subtle glossy raised lip like a real eye)
        val ridgeR = R * 0.52f
        drawCircle(
            color = limbalColor.copy(alpha = 0.55f),
            radius = ridgeR + 3.dp.toPx(),
            center = irisCenter,
            style = Stroke(width = 4.dp.toPx())
        )
        drawCircle(
            color = fibreHi.copy(alpha = 0.28f),
            radius = ridgeR - 1.dp.toPx(),
            center = irisCenter,
            style = Stroke(width = 1.6.dp.toPx())
        )

        // 5. Mode-specific sculpted optical overlay recessed deep INSIDE the glossy eye dome
        // Centered on pupilCenter (deeper optical plane) so drag/gaze reveals real 3D cornea parallax.
        when (focusTheme) {
            FocusTheme.Crimson -> {
                // First reference image: scaled-down 3-blade curved pinwheel nestled inside the
                // crimson iris stroma with a recessed crimson center core.
                val pinwheelSpin = (phase * 180f / PI.toFloat()) * 0.42f
                drawCrimsonPinwheelEmblem(
                    center = pupilCenter,
                    radius = R,
                    spinDeg = pinwheelSpin,
                    state = state,
                    pulse = pulse
                )
            }

            FocusTheme.DeepGold -> {
                // MIT-licensed golden 12-point geometric lattice projected delicately inside the golden iris
                val latR = R * 0.68f
                val spin = phase * 0.25f
                val pts = Array(12) { j ->
                    val t = spin + j * (2f * PI.toFloat() / 12f)
                    Vec3(sin(t) * 0.96f, -cos(t) * 0.96f, -0.05f)
                        .rotateX(pitch * 0.6f)
                        .rotateY(yaw * 0.6f)
                        .project(irisCenter, latR).pos
                }
                for (j in 0 until 12) {
                    val p1 = pts[j]
                    val p2 = pts[(j + 5) % 12]
                    drawLine(
                        color = Color(0xFFFFD166).copy(alpha = 0.68f),
                        start = p1,
                        end = p2,
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color(0xFFFFF1C1),
                        radius = 2.0.dp.toPx(),
                        center = p1
                    )
                }
            }

            FocusTheme.Standard -> {
                // Second reference image: scaled-down 12-ray wavy solar-flame emblem + compact
                // crescent energy ring + glowing core disc, strictly in the existing Cyan/Blue palette.
                val flameSpin = (phase * 180f / PI.toFloat()) * 0.28f
                drawBlueSolarFlameEmblem(
                    center = pupilCenter,
                    radius = R,
                    spinDeg = flameSpin,
                    state = state,
                    pulse = pulse,
                    coreHighlight = coreHighlight,
                    midIris = midIris,
                    outerVelvet = outerVelvet,
                    fibreHi = fibreHi,
                    limbalColor = limbalColor
                )
            }
        }

        // Subtle curved glass cornea veil resting over the emblems so they clearly sit INSIDE the eye
        if (focusTheme == FocusTheme.Crimson || focusTheme == FocusTheme.Standard) {
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to coreHighlight.copy(alpha = 0.14f),
                        0.52f to Color.Transparent,
                        0.84f to limbalColor.copy(alpha = 0.26f),
                        1.0f to limbalColor.copy(alpha = 0.42f)
                    ),
                    center = Offset(center.x - R * 0.10f, center.y - R * 0.12f),
                    radius = R
                ),
                radius = R,
                center = center
            )
            // Soft radial stroma sheen drifting delicately across the recessed emblem
            val glazeSpin = phase * 0.08f
            for (i in 0 until 48) {
                val idx = i * 2 + 1
                val angle = FibrePhase[idx] + glazeSpin
                val ca = cos(angle)
                val sa = sin(angle)
                val rIn = R * 0.22f
                val rOut = R * 0.72f
                drawLine(
                    color = fibreHi.copy(alpha = FibreBright[idx] * 0.11f),
                    start = Offset(irisCenter.x + ca * rIn, irisCenter.y + sa * rIn),
                    end = Offset(irisCenter.x + ca * rOut, irisCenter.y + sa * rOut),
                    strokeWidth = 1.0f,
                    cap = StrokeCap.Round
                )
            }
        }

        // 6. Deep recessed jet-black 3D pupil for DeepGold mode only (Crimson & Standard draw
        // their reference-matched center cores directly inside their emblem helpers above).
        if (focusTheme == FocusTheme.DeepGold) {
            val pupilScale = when (state) {
                OculusState.Listening -> 0.31f * (0.94f + 0.08f * pulse)
                OculusState.Thinking -> 0.21f
                OculusState.Speaking -> 0.27f * (0.95f + 0.07f * pulse)
                OculusState.Ambient -> 0.25f
            }
            val pupilR = R * pupilScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF000000), Color(0xFF000000), Color(0x66000000), Color.Transparent),
                    center = pupilCenter,
                    radius = pupilR * 1.48f
                ),
                radius = pupilR * 1.48f,
                center = pupilCenter
            )
            drawCircle(color = Color(0xFF000000), radius = pupilR, center = pupilCenter)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(pupilCenter.x - pupilR * 0.16f, pupilCenter.y - pupilR * 0.16f),
                    radius = pupilR * 0.65f
                ),
                radius = pupilR * 0.65f,
                center = pupilCenter
            )
        }

        // 7. Heavy spherical outer shadow (limbal ring) wrapping the curved edge of the eyeball
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.72f to Color.Transparent,
                    0.88f to limbalColor.copy(alpha = 0.72f),
                    0.96f to limbalColor.copy(alpha = 0.96f),
                    1.0f to limbalColor
                ),
                center = center,
                radius = R
            ),
            radius = R,
            center = center
        )

        // 8. Photorealistic curved corneal glass dome reflections
        // Upper-left studio window softbox reflection (curved teardrop arc)
        val softbox = Path().apply {
            moveTo(center.x - R * 0.56f, center.y - R * 0.18f)
            quadraticTo(
                center.x - R * 0.44f, center.y - R * 0.64f,
                center.x - R * 0.08f, center.y - R * 0.68f
            )
            quadraticTo(
                center.x - R * 0.24f, center.y - R * 0.42f,
                center.x - R * 0.42f, center.y - R * 0.12f
            )
            close()
        }
        drawPath(
            path = softbox,
            brush = Brush.linearGradient(
                colors = listOf(Color.White.copy(alpha = 0.74f), Color.White.copy(alpha = 0.18f)),
                start = Offset(center.x - R * 0.52f, center.y - R * 0.66f),
                end = Offset(center.x - R * 0.18f, center.y - R * 0.14f)
            )
        )
        // Secondary crisp pinpoint corneal catchlight
        drawCircle(
            color = Color.White.copy(alpha = 0.88f),
            radius = R * 0.048f,
            center = Offset(center.x - R * 0.22f, center.y - R * 0.26f)
        )
        // Lower-right subsurface bounce light curving along the bottom glass edge
        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, fibreHi.copy(alpha = 0.42f), Color.Transparent),
                start = Offset(center.x - R * 0.2f, center.y + R * 0.8f),
                end = Offset(center.x + R * 0.85f, center.y + R * 0.1f)
            ),
            startAngle = 15f,
            sweepAngle = 78f,
            useCenter = false,
            topLeft = Offset(center.x - R * 0.86f, center.y - R * 0.86f),
            size = Size(R * 1.72f, R * 1.72f),
            style = Stroke(width = (R * 0.06f).coerceAtLeast(3f), cap = StrokeCap.Round)
        )
    }

    // Razor-thin Fresnel rim catching light around the dark outer limbal border (consistent across all eyes)
    drawCircle(
        color = limbalColor,
        radius = R,
        center = center,
        style = Stroke(width = (R * 0.045f).coerceAtLeast(2.2f))
    )
    drawCircle(
        color = ink.copy(alpha = 0.38f),
        radius = R + 1.dp.toPx(),
        center = center,
        style = Stroke(width = 1.dp.toPx())
    )
}

/**
 * First reference image (Red Eye): compact 3-blade curved pinwheel nestled deep INSIDE the
 * crimson iris chamber (0.63R max) with soft depth shadow, translucent obsidian body, and a
 * recessed crimson center pupil so the surrounding iris fibres stay clearly visible.
 */
private fun DrawScope.drawCrimsonPinwheelEmblem(
    center: Offset,
    radius: Float,
    spinDeg: Float,
    state: OculusState,
    pulse: Float
) {
    val scaleR = radius * 0.63f
    val pupilScale = when (state) {
        OculusState.Listening -> 0.132f * (0.95f + 0.06f * pulse)
        OculusState.Thinking -> 0.098f
        OculusState.Speaking -> 0.122f * (0.95f + 0.06f * pulse)
        OculusState.Ambient -> 0.112f
    }

    // Soft ambient depth well under the emblem so it floats recessed beneath the glass cornea
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x88100002), Color(0x44080001), Color.Transparent),
            center = center,
            radius = scaleR * 1.15f
        ),
        radius = scaleR * 1.15f,
        center = center
    )

    rotate(degrees = spinDeg, pivot = center) {
        val pinwheel = Path().apply {
            val armCount = 3
            val step = (2.0 * PI / armCount).toFloat()
            val startBase = (-PI / 2.0 + 0.24).toFloat()

            fun polar(r: Float, angle: Float): Offset =
                Offset(center.x + cos(angle) * r, center.y + sin(angle) * r)

            val firstValley = polar(scaleR * 0.31f, startBase - 0.86f)
            moveTo(firstValley.x, firstValley.y)

            for (k in 0 until armCount) {
                val tipAngle = startBase + k * step
                val tip = polar(scaleR * 1.0f, tipAngle)

                val outC1 = polar(scaleR * 0.56f, tipAngle - 0.66f)
                val outC2 = polar(scaleR * 0.84f, tipAngle - 0.34f)
                cubicTo(outC1.x, outC1.y, outC2.x, outC2.y, tip.x, tip.y)

                val nextValleyAngle = startBase + (k + 1) * step - 0.86f
                val inC1 = polar(scaleR * 0.72f, tipAngle - 0.02f)
                val inC2 = polar(scaleR * 0.39f, tipAngle + 0.44f)
                val nextValley = polar(scaleR * 0.31f, nextValleyAngle)
                cubicTo(inC1.x, inC1.y, inC2.x, inC2.y, nextValley.x, nextValley.y)
            }
            close()
        }

        // Translucent velvet-obsidian shading blending naturally into the red iris fibres
        drawPath(
            path = pinwheel,
            brush = Brush.radialGradient(
                colors = listOf(Color(0xEB070001), Color(0xDC120003), Color(0xC2240105)),
                center = center,
                radius = scaleR
            )
        )
        drawPath(
            path = pinwheel,
            color = Color(0xFFFF4A4E).copy(alpha = 0.22f),
            style = Stroke(width = 0.85.dp.toPx())
        )
    }

    // Recessed crimson center core matching the first reference image
    val pupilR = radius * pupilScale
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFE02028), Color(0xFF9C050C), Color(0xFF420003)),
            center = Offset(center.x - pupilR * 0.14f, center.y - pupilR * 0.14f),
            radius = pupilR * 1.15f
        ),
        radius = pupilR,
        center = center
    )
    drawCircle(
        color = Color(0xCC060001),
        radius = pupilR,
        center = center,
        style = Stroke(width = (radius * 0.012f).coerceAtLeast(1.0f))
    )
}

/**
 * Second reference image (Blue Eye): compact 12-ray wavy dark solar-flame starburst + delicate
 * inner crescent energy arc + glowing core disc, nestled deep INSIDE the blue iris (0.68R max)
 * so the original photorealistic Cyan/Blue eye stays completely recognizable and untouched in color.
 */
private fun DrawScope.drawBlueSolarFlameEmblem(
    center: Offset,
    radius: Float,
    spinDeg: Float,
    state: OculusState,
    pulse: Float,
    coreHighlight: Color,
    midIris: Color,
    outerVelvet: Color,
    fibreHi: Color,
    limbalColor: Color
) {
    val crestR = radius * 0.67f
    val sunR = radius * 0.57f

    // Soft ambient depth socket under the emblem so it floats beneath the curved glass dome
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(limbalColor.copy(alpha = 0.55f), outerVelvet.copy(alpha = 0.28f), Color.Transparent),
            center = center,
            radius = crestR * 1.14f
        ),
        radius = crestR * 1.14f,
        center = center
    )

    // 1. Compact asymmetric crescent energy ring sitting smoothly inside the iris collarette
    val crescentOuter = Path().apply {
        val segs = 64
        val startA = (-PI * 0.90).toFloat()
        val endA = (PI * 1.06).toFloat()
        for (i in 0..segs) {
            val t = i.toFloat() / segs
            val a = startA + t * (endA - startA)
            val thickness = if (a in -0.55f..1.95f) {
                val peak = sin(((a + 0.55f) / 2.50f) * PI.toFloat()).coerceIn(0f, 1f)
                0.025f + peak * 0.095f
            } else {
                0.014f
            }
            val r = crestR * (1.0f + thickness * 0.22f)
            val px = center.x + cos(a) * r
            val py = center.y + sin(a) * r
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        for (i in segs downTo 0) {
            val t = i.toFloat() / segs
            val a = startA + t * (endA - startA)
            val thickness = if (a in -0.55f..1.95f) {
                val peak = sin(((a + 0.55f) / 2.50f) * PI.toFloat()).coerceIn(0f, 1f)
                0.025f + peak * 0.105f
            } else {
                0.009f
            }
            val r = crestR * (0.98f - thickness * 0.88f)
            val px = center.x + cos(a) * r
            val py = center.y + sin(a) * r
            lineTo(px, py)
        }
        close()
    }
    drawPath(
        path = crescentOuter,
        brush = Brush.sweepGradient(
            colors = listOf(
                coreHighlight.copy(alpha = 0.50f),
                fibreHi.copy(alpha = 0.62f),
                midIris.copy(alpha = 0.56f),
                outerVelvet.copy(alpha = 0.42f),
                coreHighlight.copy(alpha = 0.50f)
            ),
            center = center
        )
    )
    drawCircle(
        color = fibreHi.copy(alpha = 0.28f),
        radius = crestR,
        center = center,
        style = Stroke(width = 0.9.dp.toPx())
    )
    val wispPath = Path().apply {
        moveTo(center.x - crestR * 0.05f, center.y + crestR * 0.84f)
        quadraticTo(center.x - crestR * 0.01f, center.y + crestR * 1.03f, center.x + crestR * 0.01f, center.y + crestR * 1.08f)
        quadraticTo(center.x + crestR * 0.04f, center.y + crestR * 0.96f, center.x + crestR * 0.06f, center.y + crestR * 0.84f)
        close()
        moveTo(center.x - crestR * 0.62f, center.y + crestR * 0.58f)
        quadraticTo(center.x - crestR * 0.76f, center.y + crestR * 0.76f, center.x - crestR * 0.69f, center.y + crestR * 0.88f)
        quadraticTo(center.x - crestR * 0.60f, center.y + crestR * 0.72f, center.x - crestR * 0.48f, center.y + crestR * 0.64f)
        close()
    }
    drawPath(path = wispPath, color = fibreHi.copy(alpha = 0.40f))

    // 2. Compact 12-ray wavy dark solar-flame starburst blending organically into the blue iris
    rotate(degrees = spinDeg, pivot = center) {
        val rays = 12
        val step = (2.0 * PI / rays).toFloat()
        val sunPath = Path().apply {
            val baseR = sunR * 0.52f
            for (i in 0 until rays) {
                val a0 = i * step
                val aMid = a0 + step * 0.5f
                val a1 = (i + 1) * step
                val isMajor = (i % 2 == 0)
                val tipR = sunR * (if (isMajor) 1.0f else 0.82f)
                val whip = if (isMajor) 0.19f else -0.15f
                val waistR = sunR * 0.72f

                val start = Offset(
                    center.x + cos(a0 + step * 0.14f) * baseR,
                    center.y + sin(a0 + step * 0.14f) * baseR
                )
                val waistLeft = Offset(
                    center.x + cos(aMid - step * 0.22f - whip * 0.35f) * waistR,
                    center.y + sin(aMid - step * 0.22f - whip * 0.35f) * waistR
                )
                val tip = Offset(
                    center.x + cos(aMid + whip) * tipR,
                    center.y + sin(aMid + whip) * tipR
                )
                val waistRight = Offset(
                    center.x + cos(aMid + step * 0.24f + whip * 0.25f) * (waistR * 1.04f),
                    center.y + sin(aMid + step * 0.24f + whip * 0.25f) * (waistR * 1.04f)
                )
                val end = Offset(
                    center.x + cos(a1 - step * 0.14f) * baseR,
                    center.y + sin(a1 - step * 0.14f) * baseR
                )

                if (i == 0) moveTo(start.x, start.y) else lineTo(start.x, start.y)
                quadraticTo(waistLeft.x, waistLeft.y, tip.x, tip.y)
                quadraticTo(waistRight.x, waistRight.y, end.x, end.y)
            }
            close()
        }

        drawPath(
            path = sunPath,
            brush = Brush.radialGradient(
                colors = listOf(Color(0xE8010714), limbalColor.copy(alpha = 0.88f), Color(0xBA021433)),
                center = center,
                radius = sunR
            )
        )
        drawPath(
            path = sunPath,
            color = coreHighlight.copy(alpha = 0.42f),
            style = Stroke(width = 0.9.dp.toPx())
        )

        for (i in 0 until rays) {
            val a = i * step + step * 0.5f
            val rIn = sunR * 0.40f
            val rOut = sunR * 0.48f
            drawLine(
                color = fibreHi.copy(alpha = 0.24f),
                start = Offset(center.x + cos(a) * rIn, center.y + sin(a) * rIn),
                end = Offset(center.x + cos(a + 0.05f) * rOut, center.y + sin(a + 0.05f) * rOut),
                strokeWidth = 0.85.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }

    // 3. Recessed luminous circular core disc inside the solar flames (exact Blue Eye palette)
    val coreScale = when (state) {
        OculusState.Listening -> 0.172f * (0.95f + 0.06f * pulse)
        OculusState.Thinking -> 0.132f
        OculusState.Speaking -> 0.160f * (0.95f + 0.06f * pulse)
        OculusState.Ambient -> 0.148f
    }
    val coreR = radius * coreScale
    drawCircle(
        color = limbalColor.copy(alpha = 0.90f),
        radius = coreR + radius * 0.028f,
        center = center
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFD9F7FF), coreHighlight, midIris.copy(alpha = 0.92f)),
            center = Offset(center.x - coreR * 0.14f, center.y - coreR * 0.14f),
            radius = coreR * 1.15f
        ),
        radius = coreR,
        center = center
    )
    drawCircle(
        color = fibreHi.copy(alpha = 0.72f),
        radius = coreR,
        center = center,
        style = Stroke(width = 1.0.dp.toPx())
    )
}

/**
 * Brushed dark metallic 9-blade Aperture camera iris under a glossy curved glass lens dome.
 */
private fun DrawScope.drawPhotorealAperture(
    center: Offset,
    R: Float,
    phase: Float,
    yaw: Float,
    pitch: Float,
    focusTheme: FocusTheme,
    accent: Color,
    ink: Color,
    pulse: Float
) {
    val pupilCenter = Vec3(0f, 0f, -0.18f).rotateX(pitch).rotateY(yaw).project(center, R).pos
    val coreColor = when (focusTheme) {
        FocusTheme.Crimson -> ItachiColors.Crimson
        FocusTheme.DeepGold -> ItachiColors.Gold
        FocusTheme.Standard -> ItachiColors.Signal
    }
    val bladeEdge = when (focusTheme) {
        FocusTheme.Crimson -> Color(0xFFFF7A7A)
        FocusTheme.DeepGold -> Color(0xFFFFD884)
        FocusTheme.Standard -> Color(0xFF9BE6FF)
    }

    val clip = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center = center, radius = R)) }
    clipPath(clip) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF20262D), Color(0xFF0C0F13), Color(0xFF030508)),
                center = center,
                radius = R
            ),
            radius = R,
            center = center
        )
        rotate(degrees = (phase * 180f / PI.toFloat()) * 0.35f, pivot = center) {
            for (i in 0 until 9) {
                rotate(degrees = i * 40f, pivot = center) {
                    val blade = Path().apply {
                        moveTo(center.x, center.y - R * 1.02f)
                        quadraticTo(center.x + R * 0.62f, center.y - R * 0.86f, center.x + R * 0.66f, center.y - R * 0.42f)
                        lineTo(center.x + R * 0.16f, center.y - R * 0.28f * pulse)
                        lineTo(center.x - R * 0.22f, center.y - R * 0.94f)
                        close()
                    }
                    drawPath(
                        path = blade,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFF1F252C), Color(0xFF0A0D11)),
                            start = Offset(center.x, center.y - R),
                            end = Offset(center.x + R * 0.4f, center.y - R * 0.2f)
                        )
                    )
                    drawPath(path = blade, color = bladeEdge.copy(alpha = 0.28f), style = Stroke(1.2.dp.toPx()))
                }
            }
        }
        drawCircle(color = Color.Black, radius = R * 0.28f * pulse, center = pupilCenter)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, coreColor, Color.Transparent),
                center = pupilCenter,
                radius = R * 0.24f * pulse
            ),
            radius = R * 0.24f * pulse,
            center = pupilCenter
        )
        // Curved glass reflection over lens
        drawOval(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(center.x - R * 0.56f, center.y - R * 0.64f),
            size = Size(R * 0.58f, R * 0.18f)
        )
    }
    drawCircle(color = accent.copy(alpha = 0.65f), radius = R, center = center, style = Stroke(1.8.dp.toPx()))
    drawCircle(color = ink.copy(alpha = 0.35f), radius = R + 2.dp.toPx(), center = center, style = Stroke(0.9.dp.toPx()))
}

/**
 * Unboxed free-floating thin 3D orbital rings sweeping gracefully around the eye in open space.
 */
private fun DrawScope.drawFreeOrbitalRings(
    center: Offset,
    R: Float,
    phase: Float,
    yaw: Float,
    pitch: Float,
    accent: Color,
    ink: Color,
    backPass: Boolean,
    q: Float
) {
    // Sleek wide tilted orbital ring 1
    draw3DArcSegment(center, R, 1.0f, 0f, 360f, pitch + 1.05f, yaw + phase * 0.30f, 0f, accent.copy(alpha = 0.22f * q), 0.9.dp.toPx(), backPass, 48)
    for (i in 0..1) {
        draw3DArcSegment(center, R, 1.0f, i * 180f + 14f, 68f, pitch + 1.05f, yaw + phase * 0.30f, 0f, ink.copy(alpha = 0.85f * q), 2.1.dp.toPx(), backPass, 16)
    }

    // Counter-tilted delicate orbital ring 2
    draw3DArcSegment(center, R, 0.88f, 0f, 360f, pitch - 0.86f, yaw - phase * 0.42f, 0.3f, accent.copy(alpha = 0.18f * q), 0.8.dp.toPx(), backPass, 44)
    draw3DArcSegment(center, R, 0.88f, 40f, 84f, pitch - 0.86f, yaw - phase * 0.42f, 0.3f, accent.copy(alpha = 0.80f * q), 2.4.dp.toPx(), backPass, 18)
    draw3DArcSegment(center, R, 0.88f, 220f, 62f, pitch - 0.86f, yaw - phase * 0.42f, 0.3f, ink.copy(alpha = 0.65f * q), 1.6.dp.toPx(), backPass, 14)

    // Floating faint outer halo arc
    draw3DArcSegment(center, R, 1.15f, 15f, 110f, pitch + 0.35f, yaw + 0.2f, phase * 0.5f, ink.copy(alpha = 0.34f * q), 1.1.dp.toPx(), backPass, 20)
}

private fun DrawScope.draw3DArcSegment(
    center: Offset,
    scaleR: Float,
    ringRadiusNorm: Float,
    startDeg: Float,
    sweepDeg: Float,
    rx: Float,
    ry: Float,
    rz: Float,
    color: Color,
    strokeWidth: Float,
    backPass: Boolean,
    segments: Int
) {
    val step = sweepDeg / segments
    for (i in 0 until segments) {
        val a0 = ((startDeg + i * step) * PI / 180.0).toFloat()
        val a1 = ((startDeg + (i + 1) * step) * PI / 180.0).toFloat()
        val v0 = Vec3(cos(a0) * ringRadiusNorm, sin(a0) * ringRadiusNorm, 0f).rotateZ(rz).rotateX(rx).rotateY(ry)
        val v1 = Vec3(cos(a1) * ringRadiusNorm, sin(a1) * ringRadiusNorm, 0f).rotateZ(rz).rotateX(rx).rotateY(ry)
        val avgZ = (v0.z + v1.z) * 0.5f
        if ((avgZ > 0f) != backPass) continue
        val p0 = v0.project(center, scaleR)
        val p1 = v1.project(center, scaleR)
        val depthFade = (1f - avgZ * 0.45f).coerceIn(0.16f, 1f)
        drawLine(
            color = color.copy(alpha = (color.alpha * depthFade).coerceIn(0f, 1f)),
            start = p0.pos,
            end = p1.pos,
            strokeWidth = (strokeWidth * ((p0.scale + p1.scale) * 0.5f)).coerceAtLeast(0.7f),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.draw3DVoiceHalo(
    center: Offset,
    R: Float,
    phase: Float,
    yaw: Float,
    pitch: Float,
    voiceLevels: List<Float>,
    accent: Color,
    pulse: Float
) {
    val barCount = 44
    for (i in 0 until barCount) {
        val lv = voiceLevels[i % voiceLevels.size].coerceIn(0.04f, 1f) * pulse
        val theta = (i.toFloat() / barCount) * (2f * PI.toFloat()) + phase * 0.14f
        val inner = Vec3(cos(theta) * 0.94f, sin(theta) * 0.94f, 0f).rotateX(pitch + 0.18f).rotateY(yaw)
        val outer = Vec3(cos(theta) * (0.98f + lv * 0.28f), sin(theta) * (0.98f + lv * 0.28f), 0f).rotateX(pitch + 0.18f).rotateY(yaw)
        val p0 = inner.project(center, R)
        val p1 = outer.project(center, R)
        drawLine(
            color = accent.copy(alpha = (0.28f + 0.62f * lv) * (1f - inner.z * 0.3f).coerceIn(0.24f, 1f)),
            start = p0.pos,
            end = p1.pos,
            strokeWidth = (1.9.dp.toPx() * p0.scale).coerceAtLeast(1.1f),
            cap = StrokeCap.Round
        )
    }
}
