package com.vivan.gt8.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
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
 * Pure Jetpack Compose Canvas procedural animation for the TWS charging case & earbuds.
 * No bitmap/static images are used.
 *
 * - isOpen = false: case lid closed tightly, earbuds tucked inside.
 * - isOpen = true : lid smoothly flips open, both earbuds rise out and gently float/bob.
 */
@Composable
fun AnimatedEarbudsCase(
    isOpen: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp
) {
    // Smooth spring for opening/closing the lid and lifting earbuds out
    val openProgress by animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessLow
        ),
        label = "caseOpenProgress"
    )

    // Delayed lift so the lid starts opening before the earbuds float out
    val floatOutProgress = ((openProgress - 0.18f) / 0.82f).coerceIn(0f, 1f)

    // Continuous gentle hovering motion once earbuds are floating outside
    val infinite = rememberInfiniteTransition(label = "budsHover")
    val hoverPhase by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hoverPhase"
    )
    val glowPulse by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        val caseW = w * 0.62f
        val caseH = h * 0.36f
        val caseLeft = (w - caseW) / 2f
        val caseTop = h * 0.54f
        val corner = caseW * 0.22f

        val lidH = caseH * 0.44f
        val lidTopClosed = caseTop - lidH * 0.26f

        // Ground shadow under charging case
        drawOval(
            color = Color(0xFF141824).copy(alpha = 0.12f),
            topLeft = Offset(caseLeft + caseW * 0.08f, caseTop + caseH - caseH * 0.06f),
            size = Size(caseW * 0.84f, caseH * 0.22f)
        )

        // Subtle aura glow behind floating earbuds when connected
        if (floatOutProgress > 0.05f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF00B894).copy(alpha = 0.16f * floatOutProgress * (glowPulse + 0.5f)),
                        Color.Transparent
                    ),
                    center = Offset(w / 2f, h * 0.33f),
                    radius = w * 0.44f
                ),
                radius = w * 0.44f,
                center = Offset(w / 2f, h * 0.33f)
            )
        }

        // Open lid drawn BEHIND the floating earbuds when flipped back
        val lidLiftY = openProgress * lidH * 1.15f
        val lidSquash = 1f - (openProgress * 0.36f)
        val openLidTop = lidTopClosed - lidLiftY
        if (openProgress > 0.02f) {
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFECEEF3), Color(0xFFD5D9E2)),
                    startY = openLidTop,
                    endY = openLidTop + lidH * lidSquash + lidH * 0.55f
                ),
                topLeft = Offset(caseLeft + caseW * 0.02f, openLidTop),
                size = Size(caseW * 0.96f, lidH * lidSquash + lidH * 0.55f),
                cornerRadius = CornerRadius(corner * 0.85f, corner * 0.85f)
            )
            // Inner lid recessed shell
            drawRoundRect(
                color = Color(0xFF23262F).copy(alpha = 0.85f * openProgress),
                topLeft = Offset(caseLeft + caseW * 0.09f, openLidTop + lidH * 0.22f),
                size = Size(caseW * 0.82f, lidH * lidSquash * 0.72f),
                cornerRadius = CornerRadius(corner * 0.55f, corner * 0.55f)
            )
        }

        // Recessed dark interior cavity of lower case (visible as lid opens)
        val cavityAlpha = openProgress.coerceIn(0f, 1f)
        if (cavityAlpha > 0.02f) {
            drawOval(
                color = Color(0xFF1A1D24).copy(alpha = cavityAlpha),
                topLeft = Offset(caseLeft + caseW * 0.07f, caseTop - caseH * 0.09f),
                size = Size(caseW * 0.86f, caseH * 0.22f)
            )
            // Left & right charging slots
            drawOval(
                color = Color(0xFF0E1015).copy(alpha = cavityAlpha),
                topLeft = Offset(caseLeft + caseW * 0.16f, caseTop - caseH * 0.05f),
                size = Size(caseW * 0.26f, caseH * 0.13f)
            )
            drawOval(
                color = Color(0xFF0E1015).copy(alpha = cavityAlpha),
                topLeft = Offset(caseLeft + caseW * 0.58f, caseTop - caseH * 0.05f),
                size = Size(caseW * 0.26f, caseH * 0.13f)
            )
        }

        // Left & Right floating earbuds
        if (floatOutProgress > 0.01f) {
            val bobLeft = hoverPhase * h * 0.024f * floatOutProgress
            val bobRight = -hoverPhase * h * 0.020f * floatOutProgress
            val riseY = floatOutProgress * h * 0.30f

            val leftCenter = Offset(w * 0.36f, caseTop + h * 0.04f - riseY + bobLeft)
            val rightCenter = Offset(w * 0.64f, caseTop + h * 0.04f - riseY + bobRight)

            // Soft shadows cast into the open case wells
            drawOval(
                color = Color(0xFF000000).copy(alpha = 0.10f * floatOutProgress),
                topLeft = Offset(leftCenter.x - w * 0.05f, caseTop + h * 0.005f),
                size = Size(w * 0.10f, h * 0.025f)
            )
            drawOval(
                color = Color(0xFF000000).copy(alpha = 0.10f * floatOutProgress),
                topLeft = Offset(rightCenter.x - w * 0.05f, caseTop + h * 0.005f),
                size = Size(w * 0.10f, h * 0.025f)
            )

            rotate(degrees = -9f * floatOutProgress + hoverPhase * 1.8f, pivot = leftCenter) {
                drawEarbud(
                    center = leftCenter,
                    scale = w * 0.18f,
                    isLeft = true,
                    alpha = floatOutProgress.coerceIn(0f, 1f)
                )
            }
            rotate(degrees = 9f * floatOutProgress - hoverPhase * 1.8f, pivot = rightCenter) {
                drawEarbud(
                    center = rightCenter,
                    scale = w * 0.18f,
                    isLeft = false,
                    alpha = floatOutProgress.coerceIn(0f, 1f)
                )
            }
        }

        // Lower charging case body (foreground)
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFE7EAF1), Color(0xFFD2D7E2)),
                startY = caseTop,
                endY = caseTop + caseH
            ),
            topLeft = Offset(caseLeft, caseTop),
            size = Size(caseW, caseH),
            cornerRadius = CornerRadius(corner, corner)
        )
        drawRoundRect(
            color = Color(0xFFFFFFFF).copy(alpha = 0.7f),
            topLeft = Offset(caseLeft + 1.5f, caseTop + 1.5f),
            size = Size(caseW - 3f, caseH - 3f),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = 1.6f)
        )

        // Closed lid overlay (fades away as openProgress advances)
        val closedLidAlpha = (1f - openProgress * 2.2f).coerceIn(0f, 1f)
        if (closedLidAlpha > 0.01f) {
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFE8EBF2)),
                    startY = lidTopClosed,
                    endY = lidTopClosed + lidH
                ),
                topLeft = Offset(caseLeft, lidTopClosed),
                size = Size(caseW, lidH),
                cornerRadius = CornerRadius(corner * 0.92f, corner * 0.92f),
                alpha = closedLidAlpha
            )
            // Hinge seam line
            drawLine(
                color = Color(0xFFB7BECE).copy(alpha = 0.9f * closedLidAlpha),
                start = Offset(caseLeft + caseW * 0.06f, caseTop + caseH * 0.06f),
                end = Offset(caseLeft + caseW * 0.94f, caseTop + caseH * 0.06f),
                strokeWidth = 2.2f
            )
        }

        // Front lip notch
        drawRoundRect(
            color = Color(0xFFBCC3D2).copy(alpha = 0.55f),
            topLeft = Offset(w / 2f - caseW * 0.14f, caseTop + caseH * 0.13f),
            size = Size(caseW * 0.28f, caseH * 0.045f),
            cornerRadius = CornerRadius(12f, 12f)
        )

        // Status LED indicator dot
        val ledCenter = Offset(w / 2f, caseTop + caseH * 0.44f)
        val ledColor = if (isOpen) Color(0xFF00C29A) else Color(0xFF9EA5B5)
        if (isOpen) {
            drawCircle(
                color = ledColor.copy(alpha = 0.35f * glowPulse),
                radius = caseW * 0.055f,
                center = ledCenter
            )
        }
        drawCircle(
            color = ledColor,
            radius = caseW * 0.018f,
            center = ledCenter
        )
    }
}

private fun DrawScope.drawEarbud(
    center: Offset,
    scale: Float,
    isLeft: Boolean,
    alpha: Float
) {
    val dir = if (isLeft) -1f else 1f

    // Stem (rounded glossy cylinder)
    val stemW = scale * 0.26f
    val stemH = scale * 1.15f
    val stemLeft = center.x - stemW / 2f
    val stemTop = center.y + scale * 0.06f
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFFDFE3EC), Color(0xFFFFFFFF), Color(0xFFD0D5E0)),
            startX = stemLeft,
            endX = stemLeft + stemW
        ),
        topLeft = Offset(stemLeft, stemTop),
        size = Size(stemW, stemH),
        cornerRadius = CornerRadius(stemW / 2f, stemW / 2f),
        alpha = alpha
    )

    // Metallic charging contact ring at bottom of stem
    drawRoundRect(
        color = Color(0xFF8B93A4).copy(alpha = 0.85f * alpha),
        topLeft = Offset(stemLeft + stemW * 0.16f, stemTop + stemH - stemW * 0.48f),
        size = Size(stemW * 0.68f, stemW * 0.26f),
        cornerRadius = CornerRadius(stemW * 0.15f, stemW * 0.15f)
    )

    // Acoustic head bulb
    val headCenter = Offset(center.x - dir * scale * 0.18f, center.y)
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0xFFE7EAF1), Color(0xFFCFD4E0)),
            center = Offset(headCenter.x - scale * 0.10f, headCenter.y - scale * 0.12f),
            radius = scale * 0.65f
        ),
        topLeft = Offset(headCenter.x - scale * 0.44f, headCenter.y - scale * 0.36f),
        size = Size(scale * 0.88f, scale * 0.72f),
        alpha = alpha
    )

    // Silicone ear-tip nozzle facing inward
    val tipX = headCenter.x - dir * scale * 0.36f
    val tipPath = Path().apply {
        moveTo(tipX, headCenter.y - scale * 0.22f)
        lineTo(tipX - dir * scale * 0.18f, headCenter.y - scale * 0.16f)
        lineTo(tipX - dir * scale * 0.18f, headCenter.y + scale * 0.16f)
        lineTo(tipX, headCenter.y + scale * 0.22f)
        close()
    }
    drawPath(tipPath, color = Color(0xFF2B2F3A).copy(alpha = 0.90f * alpha))

    // Subtle dark speaker mesh / touch sensor accent on outer stem
    drawRoundRect(
        color = Color(0xFF232732).copy(alpha = 0.80f * alpha),
        topLeft = Offset(center.x + dir * scale * 0.03f - stemW * 0.16f, center.y + scale * 0.26f),
        size = Size(stemW * 0.32f, stemH * 0.20f),
        cornerRadius = CornerRadius(stemW * 0.16f, stemW * 0.16f)
    )
}
