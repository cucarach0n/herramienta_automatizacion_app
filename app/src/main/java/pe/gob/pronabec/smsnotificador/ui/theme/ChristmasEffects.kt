package pe.gob.pronabec.smsnotificador.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private class SnowFlakeData(
    var xNorm: Float,
    var yNorm: Float,
    val radiusDp: Float,
    val speedNormPerSec: Float,
    val driftNorm: Float,
    val alpha: Float,
    var phase: Float,
)

/**
 * Nieve sutil de bajo consumo (Canvas con partículas pre-asignadas).
 * Pensada exclusivamente para fondos oscuros como LoginScreen.
 */
@Composable
fun ChristmasSnowfallOverlay(
    modifier: Modifier = Modifier,
    flakeCount: Int = 28,
) {
    if (!SgdTheme.colors.isChristmas) return

    val flakes = remember(flakeCount) {
        val rng = Random(202612)
        List(flakeCount.coerceIn(8, 36)) {
            SnowFlakeData(
                xNorm = rng.nextFloat(),
                yNorm = rng.nextFloat(),
                radiusDp = 1.3f + rng.nextFloat() * 2.1f,
                speedNormPerSec = 0.032f + rng.nextFloat() * 0.048f,
                driftNorm = 0.008f + rng.nextFloat() * 0.014f,
                alpha = 0.25f + rng.nextFloat() * 0.40f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
            )
        }
    }

    var frameTick by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                }
                lastNanos = frameNanos

                for (f in flakes) {
                    f.phase += dt * 1.15f
                    f.yNorm += f.speedNormPerSec * dt
                    f.xNorm += sin(f.phase) * f.driftNorm * dt
                    if (f.yNorm > 1.03f) {
                        f.yNorm = -0.03f
                    }
                    if (f.xNorm < -0.02f) f.xNorm = 1.02f
                    if (f.xNorm > 1.02f) f.xNorm = -0.02f
                }
                frameTick += dt
            }
        }
    }

    Canvas(modifier = modifier) {
        // Leer frameTick asegura la invalidación limpia del Canvas en cada frame
        val _tick = frameTick
        if (_tick < 0f) return@Canvas

        val w = size.width
        val h = size.height
        val densityPx = density

        for (f in flakes) {
            drawCircle(
                color = Color(0xFFFFFDF5).copy(alpha = f.alpha),
                radius = f.radiusDp * densityPx,
                center = Offset(f.xNorm * w, f.yNorm * h),
            )
        }
    }
}

/**
 * Guirnalda navideña minimalista de 7.dp para el borde inferior del TopAppBar y Login.
 */
@Composable
fun ChristmasGarlandStrip(
    modifier: Modifier = Modifier,
) {
    if (!SgdTheme.colors.isChristmas) return

    val transition = rememberInfiniteTransition(label = "christmas_garland")
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "garland_pulse",
    )

    val bulbColors = remember {
        listOf(
            Color(0xFFFDE68A), // Oro champán
            Color(0xFFFFFFFF), // Blanco nieve
            Color(0xFFE11D48), // Guinda festivo
            Color(0xFFF5C542), // Dorado cálido
        )
    }

    val headerBg = SgdTheme.colors.headerBg

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
            .background(headerBg),
    ) {
        val w = size.width
        val h = size.height
        val segments = 12
        val segW = w / segments

        val wirePath = Path().apply {
            moveTo(0f, h * 0.22f)
            for (i in 0 until segments) {
                val startX = i * segW
                val midX = startX + segW * 0.5f
                val endX = startX + segW
                quadraticTo(midX, h * 0.85f, endX, h * 0.22f)
            }
        }

        drawPath(
            path = wirePath,
            color = Color(0xFFFDE68A).copy(alpha = 0.42f),
            style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round),
        )

        val bulbRadius = 2.0.dp.toPx()
        for (i in 0 until segments) {
            val cx = i * segW + segW * 0.5f
            val cy = if (i % 2 == 0) h * 0.62f else h * 0.52f
            val alpha = if (i % 2 == 0) pulse else (1.55f - pulse).coerceIn(0.55f, 1f)
            drawCircle(
                color = bulbColors[i % bulbColors.size].copy(alpha = alpha),
                radius = bulbRadius,
                center = Offset(cx, cy),
            )
        }
    }
}

/**
 * Emblema de icono institucional con gorro navideño vectorial inclinado cuando está activa la temporada.
 */
@Composable
fun BrandIconWithSantaHat(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    boxSize: Dp = 54.dp,
    iconSize: Dp = 28.dp,
    cornerRadius: Dp = 16.dp,
) {
    val colors = SgdTheme.colors
    val hatWidth = boxSize * 0.60f
    val hatHeight = boxSize * 0.46f

    Box(
        modifier = modifier.size(boxSize),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(boxSize)
                .background(colors.headerIconBoxBg, RoundedCornerShape(cornerRadius))
                .border(
                    width = 1.dp,
                    color = colors.headerIconTint.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(cornerRadius),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.headerIconTint,
                modifier = Modifier.size(iconSize),
            )
        }

        if (colors.isChristmas) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = boxSize * 0.16f, y = -(boxSize * 0.19f))
                    .size(width = hatWidth, height = hatHeight),
            ) {
                val w = size.width
                val h = size.height
                rotate(degrees = 14f, pivot = Offset(w * 0.45f, h * 0.65f)) {
                    // Gorro rojo guinda
                    val capPath = Path().apply {
                        moveTo(w * 0.14f, h * 0.70f)
                        cubicTo(
                            w * 0.25f, h * 0.18f,
                            w * 0.62f, h * 0.12f,
                            w * 0.85f, h * 0.50f,
                        )
                        lineTo(w * 0.70f, h * 0.70f)
                        close()
                    }
                    drawPath(path = capPath, color = colors.festiveHatRed)
                    drawPath(
                        path = capPath,
                        color = Color(0xFF991B1B),
                        style = Stroke(width = 0.8.dp.toPx()),
                    )

                    // Borde de felpa blanca
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(w * 0.08f, h * 0.63f),
                        size = Size(w * 0.66f, h * 0.21f),
                        cornerRadius = CornerRadius(h * 0.10f, h * 0.10f),
                    )
                    drawRoundRect(
                        color = Color(0xFFE2E8F0),
                        topLeft = Offset(w * 0.08f, h * 0.63f),
                        size = Size(w * 0.66f, h * 0.21f),
                        cornerRadius = CornerRadius(h * 0.10f, h * 0.10f),
                        style = Stroke(width = 0.6.dp.toPx()),
                    )

                    // Pompón blanco
                    drawCircle(
                        color = Color.White,
                        radius = h * 0.13f,
                        center = Offset(w * 0.86f, h * 0.52f),
                    )
                    drawCircle(
                        color = Color(0xFFE2E8F0),
                        radius = h * 0.13f,
                        center = Offset(w * 0.86f, h * 0.52f),
                        style = Stroke(width = 0.6.dp.toPx()),
                    )
                }
            }
        }
    }
}
