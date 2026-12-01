package ru.mesh.expressive.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import ru.mesh.expressive.ui.theme.LocalUiStyle

/** Мягкие цветные пятна под интерфейсом: без них стеклу нечего пропускать. */
@Composable
fun GlassBackdrop(isDarkTheme: Boolean) {
    val style = LocalUiStyle.current
    val scheme = MaterialTheme.colorScheme
    val base = if (isDarkTheme) scheme.surfaceContainerLowest.copy(alpha = 1f)
    else scheme.surfaceContainerLow.copy(alpha = 1f)
    val first = if (style.gradientEnabled) Color(style.gradientStart) else scheme.primary
    val second = if (style.gradientEnabled) Color(style.gradientEnd) else scheme.tertiary
    val strength = if (isDarkTheme) 0.38f else 0.30f
    Canvas(Modifier.fillMaxSize()) {
        drawRect(base)
        fun blob(color: Color, center: Offset, radius: Float) = drawCircle(
            Brush.radialGradient(
                listOf(color.copy(alpha = strength), Color.Transparent),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
        blob(first, Offset(size.width * 0.05f, size.height * 0.12f), size.width * 0.9f)
        blob(second, Offset(size.width * 1.0f, size.height * 0.45f), size.width * 0.85f)
        blob(first, Offset(size.width * 0.25f, size.height * 0.92f), size.width * 0.8f)
    }
}
