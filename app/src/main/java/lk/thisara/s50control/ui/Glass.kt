package lk.thisara.s50control.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.ui.theme.Fuchsia
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Teal

/**
 * Glass look: a softly blurred, colourful background with translucent cards on top.
 * Real backdrop blur isn't available on every Android version, so the background itself is
 * blurred (or drawn with soft radial gradients on older phones) and the cards are see-through.
 */
@Composable
fun GlassBackground(content: @Composable BoxScope.() -> Unit) {
    val dark = isSystemInDarkTheme()
    val base = if (dark) listOf(Color(0xFF070B1A), Color(0xFF0D1330), Color(0xFF0A1424))
    else listOf(Color(0xFFEEF2FF), Color(0xFFF5F3FF), Color(0xFFE0F2FE))
    val blobAlpha = if (dark) 0.45f else 0.35f
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(base))) {
        Canvas(
            Modifier.fillMaxSize()
                .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(60.dp) else Modifier),
        ) {
            fun blob(color: Color, x: Float, y: Float, r: Float) = drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = blobAlpha), Color.Transparent),
                    center = Offset(size.width * x, size.height * y), radius = size.minDimension * r),
                radius = size.minDimension * r, center = Offset(size.width * x, size.height * y),
            )
            blob(Indigo, 0.15f, 0.18f, 0.75f)
            blob(Teal, 0.95f, 0.45f, 0.7f)
            blob(Fuchsia, 0.2f, 0.85f, 0.65f)
            blob(Sky, 0.85f, 0.05f, 0.5f)
        }
        content()
    }
}

/** Translucent card fill. */
@Composable
fun glassCardColors(): CardColors {
    val dark = isSystemInDarkTheme()
    return CardDefaults.cardColors(containerColor = if (dark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.62f))
}

/** Thin light edge that makes the glass visible. */
@Composable
fun glassBorder(): BorderStroke {
    val dark = isSystemInDarkTheme()
    return BorderStroke(1.dp, Brush.linearGradient(
        if (dark) listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f))
        else listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.35f)),
    ))
}

/** Soft highlight across the top of a glass surface. */
@Composable
fun glassHighlight(): Brush {
    val dark = isSystemInDarkTheme()
    return Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (dark) 0.06f else 0.35f), Color.Transparent),
    )
}
