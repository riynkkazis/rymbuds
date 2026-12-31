package com.rymbuds.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rymbuds.app.R
import com.rymbuds.app.ui.theme.CrimsonGlow
import com.rymbuds.app.ui.theme.CrimsonPrimary
import com.rymbuds.app.ui.theme.ObsidianBg
import com.rymbuds.app.ui.theme.TextSecondary

/**
 * Menampilkan animasi visual HTC NE40 asli:
 * - Belum connect: casing tertutup dengan layar standby merah redup.
 * - Saat connect: casing terbuka & headset melayang (breathing levitation + red aura pulse).
 */
@Composable
fun HeroEarbudsView(
    isConnected: Boolean,
    deviceName: String,
    statusText: String,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ne40_float")

    val floatOffsetY by infiniteTransition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_y"
    )

    val auraPulse by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_pulse"
    )

    val ringScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_scale"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(270.dp),
            contentAlignment = Alignment.Center
        ) {
            // Subtle radial crimson backlight
            Canvas(modifier = Modifier.fillMaxSize()) {
                val glowAlpha = if (isConnected) auraPulse * 0.55f else 0.14f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CrimsonGlow.copy(alpha = glowAlpha),
                            CrimsonPrimary.copy(alpha = glowAlpha * 0.35f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.minDimension * 0.52f
                    )
                )
                if (isConnected) {
                    drawCircle(
                        color = CrimsonGlow.copy(alpha = (1.18f - ringScale).coerceIn(0f, 0.45f)),
                        radius = size.minDimension * 0.36f * ringScale
                    )
                }
            }

            AnimatedContent(
                targetState = isConnected,
                transitionSpec = {
                    (fadeIn(tween(500)) + scaleIn(tween(500), initialScale = 0.88f))
                        .togetherWith(fadeOut(tween(400)) + scaleOut(tween(400), targetScale = 0.92f))
                },
                label = "ne40_state"
            ) { connected ->
                if (connected) {
                    Image(
                        painter = painterResource(id = R.drawable.htc_ne40_floating),
                        contentDescription = "HTC NE40 Connected Floating",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(255.dp)
                            .graphicsLayer {
                                translationY = floatOffsetY
                                rotationZ = floatOffsetY * 0.08f
                            }
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.htc_ne40_closed),
                        contentDescription = "HTC NE40 Disconnected Closed",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(230.dp)
                            .alpha(0.92f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isConnected) CrimsonGlow else Color(0xFF55555F))
            )
            Text(
                text = deviceName,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = statusText,
            color = if (isConnected) CrimsonPrimary else TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
