package lk.thisara.s50control.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * A light touch of glass on the original design: plain app background, solid cards,
 * a thin light edge and a faint highlight across the top of each card.
 */
@Composable
fun GlassBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), content = content)
}

/** Card fill: the normal surface colour. */
@Composable
fun glassCardColors(): CardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)

/** Thin light edge. */
@Composable
fun glassBorder(): BorderStroke {
    val dark = isSystemInDarkTheme()
    return BorderStroke(1.dp, Brush.linearGradient(
        if (dark) listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.02f))
        else listOf(Color(0xFFE2E8F0), Color(0xFFF1F5F9)),
    ))
}

/** Faint highlight across the top of a card. */
@Composable
fun glassHighlight(): Brush {
    val dark = isSystemInDarkTheme()
    return Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (dark) 0.04f else 0.0f), Color.Transparent),
    )
}
