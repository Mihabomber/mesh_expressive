package ru.mesh.expressive.ui.theme

import android.graphics.Typeface
import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import ru.mesh.expressive.R
import java.io.File

enum class AppFont { STANDARD, UNBOUNDED, CUSTOM }

/** Необязательное оформление. Всё выключено, пока пользователь не включит сам. */
data class UiStyle(
    val gradientEnabled: Boolean = false,
    val gradientStart: Int = 0xFF7C4DFF.toInt(),
    val gradientEnd: Int = 0xFF00B8D4.toInt(),
    val liquidGlass: Boolean = false,
    val font: AppFont = AppFont.STANDARD,
    /** Сдвиг толщины всех надписей: от -300 до +300 с шагом 100. */
    val weightShift: Int = 0,
    /** Размер текста: 0.8..1.6 от обычного. */
    val fontScale: Float = 1f,
    val customFontPath: String = "",
    val customFontName: String = ""
) {
    val skinsButtons: Boolean get() = gradientEnabled || liquidGlass
}

val LocalUiStyle = staticCompositionLocalOf { UiStyle() }

@OptIn(ExperimentalTextApi::class)
val UnboundedFamily: FontFamily by lazy {
    FontFamily(
        listOf(
            FontWeight.Light, FontWeight.Normal, FontWeight.Medium,
            FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold, FontWeight.Black
        ).map { weight ->
            Font(
                resId = R.font.unbounded,
                weight = weight,
                variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
            )
        }
    )
}

/** null, если файл не является шрифтом, который понимает Android. */
fun loadTypeface(file: File): Typeface? = runCatching {
    if (!file.isFile || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) null
    else Typeface.Builder(file).build()
}.getOrNull()

/** Семейство выбранного шрифта; null означает стандартный. */
fun fontFamilyFor(style: UiStyle): FontFamily? = when (style.font) {
    AppFont.STANDARD -> null
    AppFont.UNBOUNDED -> UnboundedFamily
    // Если свой файл пропал или повреждён, остаётся стандартный шрифт
    AppFont.CUSTOM -> loadTypeface(File(style.customFontPath))?.let { FontFamily(it) }
}

fun typographyFor(family: FontFamily?, weightShift: Int = 0): Typography {
    val base = Typography()
    if (family == null && weightShift == 0) return base
    val usedFamily = family ?: FontFamily.Default
    fun TextStyle.styled() = copy(
        fontFamily = usedFamily,
        fontWeight = FontWeight(((fontWeight?.weight ?: 400) + weightShift).coerceIn(100, 900))
    )
    return Typography(
        displayLarge = base.displayLarge.styled(),
        displayMedium = base.displayMedium.styled(),
        displaySmall = base.displaySmall.styled(),
        headlineLarge = base.headlineLarge.styled(),
        headlineMedium = base.headlineMedium.styled(),
        headlineSmall = base.headlineSmall.styled(),
        titleLarge = base.titleLarge.styled(),
        titleMedium = base.titleMedium.styled(),
        titleSmall = base.titleSmall.styled(),
        bodyLarge = base.bodyLarge.styled(),
        bodyMedium = base.bodyMedium.styled(),
        bodySmall = base.bodySmall.styled(),
        labelLarge = base.labelLarge.styled(),
        labelMedium = base.labelMedium.styled(),
        labelSmall = base.labelSmall.styled()
    )
}
