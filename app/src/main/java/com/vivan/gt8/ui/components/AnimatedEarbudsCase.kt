package com.vivan.gt8.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure Jetpack Compose Canvas procedural animation modeled after the real
 * matte-black VIVAN Infinity GT8 charging case and flat-stem earbuds.
 * No bitmap/static images are used.
 *
 * States:
 * - Disconnected (isOpen = false, isConnecting = false): case closed tightly.
 * - Connecting   (isConnecting = true): closed case with soft pulsing radar rings.
 * - Connected    (isOpen = true): lid flips open, both black flat-stem earbuds rise out & hover.
 */
@Composable
fun AnimatedEarbudsCase(
    isOpen: Boolean,
    isConnecting: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 230.dp
) {
    val openProgress by animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessLow
        ),
        label = "gt8CaseOpen"
    )
    val floatOut = ((openProgress - 0.16f) / 0.84f).coerceIn(0f, 1f)

    val infinite = rememberInfiniteTransition(label = "gt8Loops")
    val hoverPhase by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hover"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        val caseW = w * 0.64f
        val caseH = h * 0.36f
        val caseLeft = (w - caseW) / 2f
        val caseTop = h * 0.54f
        val corner = caseW * 0.30f
        val lidH = caseH * 0.42f
        val lidTopClosed = caseTop - lidH * 0.14f

        // Pulsing radar rings while searching / connecting
        if (isConnecting && !isOpen) {
            for (i in 0..1) {
                val p = (pulse + i * 0.5f) % 1f
                drawCircle(
                    color = Color(0xFF4D88FF).copy(alpha = (1f - p) * 0.38f),
                    radius = caseW * (0.48f + p * 0.36f),
                    center = Offset(w / 2f, caseTop + caseH * 0.28f),
                    style = Stroke(width = 3.2f)
                )
            }
        }

        // Ground shadow under matte-black pebble case
        drawOval(
            color = Color.Black.copy(alpha = 0.26f),
            topLeft = Offset(caseLeft + caseW * 0.08f, caseTop + caseH - caseH * 0.06f),
            size = Size(caseW * 0.84f, caseH * 0.20f)
        )

        // Subtle cool-blue aura behind floating earbuds when connected
        if (floatOut > 0.05f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF4D88FF).copy(alpha = 0.16f * floatOut),
                        Color.Transparent
                    ),
                    center = Offset(w / 2f, h * 0.34f),
                    radius = w * 0.46f
                ),
                radius = w * 0.46f,
                center = Offset(w / 2f, h * 0.34f)
            )
        }

        // Open lid flipped back (behind floating earbuds)
        if (openProgress > 0.02f) {
            val lidLift = openProgress * lidH * 1.25f
            val openLidTop = lidTopClosed - lidLift
            val openLidH = lidH * (1.28f - openProgress * 0.10f)

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF3E424C), Color(0xFF1A1C22), Color(0xFF0E0F13)),
                    startY = openLidTop,
                    endY = openLidTop + openLidH
                ),
                topLeft = Offset(caseLeft + caseW * 0.02f, openLidTop),
                size = Size(caseW * 0.96f, openLidH),
                cornerRadius = CornerRadius(corner * 0.95f, corner * 0.95f)
            )
            // Inner lid glossy recess
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF282B33), Color(0xFF111216)),
                    startY = openLidTop + openLidH * 0.14f,
                    endY = openLidTop + openLidH * 0.92f
                ),
                topLeft = Offset(caseLeft + caseW * 0.08f, openLidTop + openLidH * 0.14f),
                size = Size(caseW * 0.84f, openLidH * 0.78f),
                cornerRadius = CornerRadius(corner * 0.72f, corner * 0.72f)
            )
            // Rim highlight
            drawRoundRect(
                color = Color.White.copy(alpha = 0.14f * openProgress),
                topLeft = Offset(caseLeft + caseW * 0.02f, openLidTop),
                size = Size(caseW * 0.96f, openLidH),
                cornerRadius = CornerRadius(corner * 0.95f, corner * 0.95f),
                style = Stroke(width = 1.6f)
            )
        }

        // Molded dark interior tray & charging wells (visible when lid opens)
        if (openProgress > 0.02f) {
            drawOval(
                color = Color(0xFF2D3038).copy(alpha = openProgress),
                topLeft = Offset(caseLeft + caseW * 0.04f, caseTop - caseH * 0.12f),
                size = Size(caseW * 0.92f, caseH * 0.30f)
            )
            // Left well
            drawOval(
                color = Color(0xFF0B0C0F).copy(alpha = openProgress),
                topLeft = Offset(caseLeft + caseW * 0.15f, caseTop - caseH * 0.06f),
                size = Size(caseW * 0.27f, caseH * 0.16f)
            )
            // Right well
            drawOval(
                color = Color(0xFF0B0C0F).copy(alpha = openProgress),
                topLeft = Offset(caseLeft + caseW * 0.58f, caseTop - caseH * 0.06f),
                size = Size(caseW * 0.27f, caseH * 0.16f)
            )
            // Center ridge
            drawRoundRect(
                color = Color(0xFF22252C).copy(alpha = openProgress),
                topLeft = Offset(w / 2f - caseW * 0.06f, caseTop - caseH * 0.09f),
                size = Size(caseW * 0.12f, caseH * 0.20f),
                cornerRadius = CornerRadius(10f, 10f)
            )
        }

        // Floating matte-black VIVAN Infinity GT8 flat-stem earbuds
        if (floatOut > 0.01f) {
            val bobL = hoverPhase * h * 0.022f * floatOut
            val bobR = -hoverPhase * h * 0.018f * floatOut
            val riseY = floatOut * h * 0.31f

            val leftCenter = Offset(w * 0.36f, caseTop + h * 0.05f - riseY + bobL)
            val rightCenter = Offset(w * 0.64f, caseTop + h * 0.05f - riseY + bobR)

            // Soft drop shadows on open case
            drawOval(
                color = Color.Black.copy(alpha = 0.24f * floatOut),
                topLeft = Offset(leftCenter.x - w * 0.05f, caseTop + h * 0.01f),
                size = Size(w * 0.10f, h * 0.022f)
            )
            drawOval(
                color = Color.Black.copy(alpha = 0.24f * floatOut),
                topLeft = Offset(rightCenter.x - w * 0.05f, caseTop + h * 0.01f),
                size = Size(w * 0.10f, h * 0.022f)
            )

            rotate(degrees = -7f * floatOut + hoverPhase * 1.6f, pivot = leftCenter) {
                drawGt8Earbud(center = leftCenter, scale = w * 0.19f, isLeft = true, alpha = floatOut)
            }
            rotate(degrees = 7f * floatOut - hoverPhase * 1.6f, pivot = rightCenter) {
                drawGt8Earbud(center = rightCenter, scale = w * 0.19f, isLeft = false, alpha = floatOut)
            }
        }

        // Lower pebble charging case body (matte black with satin specular curve)
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF3A3E47), Color(0xFF1B1D22), Color(0xFF0C0D10)),
                startY = caseTop,
                endY = caseTop + caseH
            ),
            topLeft = Offset(caseLeft, caseTop),
            size = Size(caseW, caseH),
            cornerRadius = CornerRadius(corner, corner)
        )
        // Satin rim reflection across front edge
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.18f),
                    Color.Transparent
                ),
                startX = caseLeft,
                endX = caseLeft + caseW
            ),
            topLeft = Offset(caseLeft + 2f, caseTop + 2f),
            size = Size(caseW - 4f, caseH - 4f),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = 1.8f)
        )

        // Closed pebble lid overlay (fades away as lid opens)
        val closedAlpha = (1f - openProgress * 2.2f).coerceIn(0f, 1f)
        if (closedAlpha > 0.01f) {
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF424650), Color(0xFF21242A), Color(0xFF14161A)),
                    startY = lidTopClosed,
                    endY = lidTopClosed + lidH
                ),
                topLeft = Offset(caseLeft, lidTopClosed),
                size = Size(caseW, lidH),
                cornerRadius = CornerRadius(corner * 0.96f, corner * 0.96f),
                alpha = closedAlpha
            )
            // Subtle specular sheen on top of closed lid
            drawOval(
                color = Color.White.copy(alpha = 0.11f * closedAlpha),
                topLeft = Offset(caseLeft + caseW * 0.20f, lidTopClosed + lidH * 0.14f),
                size = Size(caseW * 0.60f, lidH * 0.28f)
            )
            // Center hinge seam line
            drawLine(
                color = Color.Black.copy(alpha = 0.72f * closedAlpha),
                start = Offset(caseLeft + caseW * 0.04f, caseTop + caseH * 0.04f),
                end = Offset(caseLeft + caseW * 0.96f, caseTop + caseH * 0.04f),
                strokeWidth = 2.6f
            )
        }

        // Front thumb notch
        drawRoundRect(
            color = Color(0xFF0A0B0D).copy(alpha = 0.65f),
            topLeft = Offset(w / 2f - caseW * 0.15f, caseTop + caseH * 0.10f),
            size = Size(caseW * 0.30f, caseH * 0.055f),
            cornerRadius = CornerRadius(12f, 12f)
        )

        // Front LED dot (matches VIVAN Infinity GT8 white-cyan LED)
        val ledCenter = Offset(w / 2f, caseTop + caseH * 0.38f)
        val ledColor = when {
            isOpen -> Color(0xFF69F0D8)
            isConnecting -> Color(0xFF4D88FF)
            else -> Color(0xFF6E7482)
        }
        if (isOpen || isConnecting) {
            drawCircle(
                color = ledColor.copy(alpha = if (isConnecting) 0.45f * (1f - pulse) else 0.30f),
                radius = caseW * 0.058f,
                center = ledCenter
            )
        }
        drawRoundRect(
            color = ledColor,
            topLeft = Offset(ledCenter.x - caseW * 0.032f, ledCenter.y - caseW * 0.011f),
            size = Size(caseW * 0.064f, caseW * 0.022f),
            cornerRadius = CornerRadius(6f, 6f)
        )
    }
}

/** Draws a single matte-black flat-stem VIVAN Infinity GT8 earbud procedurally. */
private fun DrawScope.drawGt8Earbud(
    center: Offset,
    scale: Float,
    isLeft: Boolean,
    alpha: Float
) {
    val dir = if (isLeft) -1f else 1f

    // Acoustic bulb behind stem
    val headCenter = Offset(center.x - dir * scale * 0.22f, center.y - scale * 0.06f)
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF4A4F5A), Color(0xFF1F2229), Color(0xFF0E1014)),
            center = Offset(headCenter.x - scale * 0.10f, headCenter.y - scale * 0.14f),
            radius = scale * 0.72f
        ),
        topLeft = Offset(headCenter.x - scale * 0.42f, headCenter.y - scale * 0.38f),
        size = Size(scale * 0.84f, scale * 0.76f),
        alpha = alpha
    )

    // Angled speaker nozzle / ear-tip shadow facing inward
    val tipPath = Path().apply {
        val tx = headCenter.x - dir * scale * 0.32f
        moveTo(tx, headCenter.y - scale * 0.20f)
        lineTo(tx - dir * scale * 0.14f, headCenter.y - scale * 0.12f)
        lineTo(tx - dir * scale * 0.14f, headCenter.y + scale * 0.12f)
        lineTo(tx, headCenter.y + scale * 0.20f)
        close()
    }
    drawPath(tipPath, color = Color(0xFF090A0D).copy(alpha = 0.92f * alpha))

    // Flat metallic-bezel outer stem (signature GT8 look)
    val stemW = scale * 0.34f
    val stemH = scale * 1.18f
    val stemLeft = center.x - stemW / 2f
    val stemTop = center.y - scale * 0.18f
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF6B717F), Color(0xFF282B33), Color(0xFF111318)),
            startX = stemLeft,
            endX = stemLeft + stemW
        ),
        topLeft = Offset(stemLeft, stemTop),
        size = Size(stemW, stemH),
        cornerRadius = CornerRadius(stemW * 0.48f, stemW * 0.48f),
        alpha = alpha
    )

    // Dark recessed center strip on flat stem
    val innerPad = stemW * 0.16f
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF262931), Color(0xFF101216)),
            startY = stemTop + innerPad,
            endY = stemTop + stemH - innerPad
        ),
        topLeft = Offset(stemLeft + innerPad, stemTop + innerPad),
        size = Size(stemW - innerPad * 2f, stemH - innerPad * 2f),
        cornerRadius = CornerRadius(stemW * 0.32f, stemW * 0.32f),
        alpha = alpha
    )

    // Tiny status LED / mic pinhole on upper stem
    drawCircle(
        color = Color(0xFFDDE3EE).copy(alpha = 0.78f * alpha),
        radius = stemW * 0.085f,
        center = Offset(stemLeft + stemW / 2f, stemTop + stemH * 0.18f)
    )

    // Bottom metallic rim highlight
    drawRoundRect(
        color = Color.White.copy(alpha = 0.22f * alpha),
        topLeft = Offset(stemLeft + 1f, stemTop + 1f),
        size = Size(stemW - 2f, stemH - 2f),
        cornerRadius = CornerRadius(stemW * 0.48f, stemW * 0.48f),
        style = Stroke(width = 1.1f)
    )
}
