package ru.mesh.expressive.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalMinimumInteractiveComponentEnforcement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import ru.mesh.expressive.ui.theme.LocalUiStyle
import ru.mesh.expressive.ui.theme.UiStyle

/** Цвет надписей поверх градиента или стекла. */
@Composable
fun skinContentColor(style: UiStyle = LocalUiStyle.current): Color = when {
    style.gradientEnabled -> {
        val middle = lerp(Color(style.gradientStart), Color(style.gradientEnd), 0.5f)
        if (middle.luminance() > 0.4f) Color(0xFF111111) else Color.White
    }
    else -> MaterialTheme.colorScheme.onSurface
}

/**
 * Фон кнопки по настройкам: градиент, «жидкое стекло» или оба сразу. Стекло здесь имитация:
 * полупрозрачная заливка, блик и светлая кромка, без настоящего размытия фона.
 */
@Composable
fun Modifier.buttonSkin(shape: Shape, enabled: Boolean = true, filled: Boolean = true): Modifier {
    val style = LocalUiStyle.current
    if (!style.skinsButtons) return this
    var result = clip(shape)
    if (filled && style.gradientEnabled) {
        val alpha = when {
            !enabled -> 0.38f
            style.liquidGlass -> 0.78f
            else -> 1f
        }
        result = result.background(
            Brush.linearGradient(listOf(Color(style.gradientStart), Color(style.gradientEnd))),
            alpha = alpha
        )
    } else if (style.liquidGlass) {
        val tint = if (filled) MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 0.30f else 0.12f)
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
        result = result.background(tint)
    }
    if (filled && style.gradientEnabled && !style.liquidGlass) {
        // Без стекла градиент выглядел плоско и грубо: добавляем мягкий верхний свет и тёмный низ
        result = result.background(
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.18f),
                0.5f to Color.Transparent,
                1.0f to Color.Black.copy(alpha = 0.10f)
            )
        )
    }
    if (style.liquidGlass) {
        result = result
            .background(
                Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = 0.34f),
                    0.45f to Color.White.copy(alpha = 0.08f),
                    0.55f to Color.Transparent,
                    1.0f to Color.White.copy(alpha = 0.14f)
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.85f),
                        Color.White.copy(alpha = 0.12f),
                        Color.White.copy(alpha = 0.55f)
                    )
                ),
                shape
            )
    }
    return result
}

@Composable
private fun skinnedColors(style: UiStyle, filled: Boolean): ButtonColors {
    val content = if (filled) skinContentColor(style) else MaterialTheme.colorScheme.onSurface
    return ButtonDefaults.buttonColors(
        containerColor = Color.Transparent,
        contentColor = content,
        disabledContainerColor = Color.Transparent,
        disabledContentColor = content.copy(alpha = 0.55f).compositeOver(MaterialTheme.colorScheme.outline)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkinnedButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    shape: Shape,
    contentPadding: PaddingValues,
    interactionSource: MutableInteractionSource,
    filled: Boolean,
    content: @Composable RowScope.() -> Unit
) {
    val style = LocalUiStyle.current
    // Область нажатия 48dp оставляем снаружи, чтобы фон совпадал с видимой кнопкой
    val outer = modifier.minimumInteractiveComponentSize().buttonSkin(shape, enabled, filled)
    val colors = skinnedColors(style, filled)
    CompositionLocalProvider(LocalMinimumInteractiveComponentEnforcement provides false) {
        Button(
            onClick = onClick,
            modifier = outer,
            enabled = enabled,
            shape = shape,
            colors = colors,
            elevation = null,
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = content
        )
    }
}

@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    if (LocalUiStyle.current.skinsButtons) {
        SkinnedButton(onClick, modifier, enabled, shape, contentPadding, interactionSource, true, content)
    } else {
        Button(onClick, modifier, enabled, shape, colors, elevation, border, contentPadding, interactionSource, content)
    }
}

@Composable
fun AppFilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.filledTonalShape,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    elevation: ButtonElevation? = ButtonDefaults.filledTonalButtonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    if (LocalUiStyle.current.skinsButtons) {
        SkinnedButton(onClick, modifier, enabled, shape, contentPadding, interactionSource, true, content)
    } else {
        FilledTonalButton(onClick, modifier, enabled, shape, colors, elevation, border, contentPadding, interactionSource, content)
    }
}

@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    if (LocalUiStyle.current.skinsButtons) {
        SkinnedButton(onClick, modifier, enabled, shape, contentPadding, interactionSource, true, content)
    } else {
        OutlinedButton(onClick, modifier, enabled, shape, colors, elevation, border, contentPadding, interactionSource, content)
    }
}

@Composable
fun AppTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    if (LocalUiStyle.current.skinsButtons) {
        SkinnedButton(onClick, modifier, enabled, shape, contentPadding, interactionSource, true, content)
    } else {
        TextButton(onClick, modifier, enabled, shape, colors, elevation, border, contentPadding, interactionSource, content)
    }
}
