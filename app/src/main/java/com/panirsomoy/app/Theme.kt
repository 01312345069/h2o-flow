package com.panirsomoy.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

private val Teal = Color(0xFF0E7490)
private val Deep = Color(0xFF083344)
private val Aqua = Color(0xFFCFF4FA)

private val Light = lightColorScheme(
    primary = Teal, onPrimary = Color.White,
    primaryContainer = Aqua, onPrimaryContainer = Deep,
    background = Color(0xFFF2FAFB), onBackground = Deep,
    surface = Color.White, onSurface = Deep, onSurfaceVariant = Color(0xFF3F6570),
    surfaceContainerHighest = Color(0xFFDDEFF3), outline = Color(0xFF5B8390))

private val Dark = darkColorScheme(
    primary = Color(0xFF67C7DB), onPrimary = Deep,
    primaryContainer = Color(0xFF0B4A5A), onPrimaryContainer = Aqua,
    background = Color(0xFF062733), onBackground = Color(0xFFE6F6F9),
    surface = Deep, onSurface = Color(0xFFE6F6F9), onSurfaceVariant = Color(0xFFA9CBD4),
    surfaceContainerHighest = Color(0xFF12495A), outline = Color(0xFF7FA6B1))

private val Hind = FontFamily(
    Font(R.font.hind_siliguri_regular),
    Font(R.font.hind_siliguri_medium, FontWeight.Medium))

/** Bangla has marks above and below the letters, so every line gets extra height. */
private fun TextStyle.hind(weight: FontWeight = FontWeight.Normal) =
    copy(fontFamily = Hind, fontWeight = weight, lineHeight = fontSize * 1.55f, letterSpacing = 0.sp)

private val Type = Typography().run {
    copy(
        displayMedium = displayMedium.hind(FontWeight.Medium).copy(lineHeight = displayMedium.fontSize * 1.3f),
        headlineMedium = headlineMedium.hind(FontWeight.Medium),
        titleLarge = titleLarge.hind(FontWeight.Medium),
        titleMedium = titleMedium.hind(FontWeight.Medium),
        bodyLarge = bodyLarge.hind(),
        bodyMedium = bodyMedium.hind(),
        bodySmall = bodySmall.hind(),
        labelLarge = labelLarge.copy(fontSize = 16.sp).hind(FontWeight.Medium))
}

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)

/** The picture has a fixed size, so its text follows the phone's font size only up to 1.2x. */
@Composable
fun WaterDrop(content: @Composable () -> Unit) {
    val shift by rememberInfiniteTransition(label = "wave").animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "shift")
    Box(Modifier.size(224.dp, 300.dp).semantics(mergeDescendants = true) {},
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.height / 2.81f
            val cx = size.width / 2
            val cy = size.height - r
            val drop = Path().apply {
                moveTo(cx, 0f)
                cubicTo(cx, 0f, cx - r, cy * 0.585f, cx - r, cy)
                arcTo(Rect(cx - r, cy - r, cx + r, cy + r), 180f, -180f, false)
                cubicTo(cx + r, cy * 0.585f, cx, 0f, cx, 0f)
                close()
            }
            fun wave(level: Float, phase: Float) = Path().apply {
                moveTo(0f, size.height)
                for (n in 0..40) {
                    val x = size.width * n / 40
                    lineTo(x, size.height * level + 6.dp.toPx() * sin(n / 40f * 2 * PI.toFloat() + phase))
                }
                lineTo(size.width, size.height)
                close()
            }
            drawPath(drop, Teal)
            clipPath(drop) {
                drawPath(wave(0.86f, shift), Color(0xFF1593B0))
                drawPath(wave(0.91f, -shift), Color(0xFF3DB4CC))
            }
        }
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.2f)),
            content = content)
    }
}
