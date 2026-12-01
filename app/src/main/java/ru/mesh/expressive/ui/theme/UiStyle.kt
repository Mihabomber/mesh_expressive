package ru.mesh.expressive.ui.theme

import android.graphics.Typeface
import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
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

fun typographyFor(family: FontFamily?): Typography {
    val base = Typography()
    if (family == null) return base
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = family),
        displayMedium = base.displayMedium.copy(fontFamily = family),
        displaySmall = base.displaySmall.copy(fontFamily = family),
        headlineLarge = base.headlineLarge.copy(fontFamily = family),
        headlineMedium = base.headlineMedium.copy(fontFamily = family),
        headlineSmall = base.headlineSmall.copy(fontFamily = family),
        titleLarge = base.titleLarge.copy(fontFamily = family),
        titleMedium = base.titleMedium.copy(fontFamily = family),
        titleSmall = base.titleSmall.copy(fontFamily = family),
        bodyLarge = base.bodyLarge.copy(fontFamily = family),
        bodyMedium = base.bodyMedium.copy(fontFamily = family),
        bodySmall = base.bodySmall.copy(fontFamily = family),
        labelLarge = base.labelLarge.copy(fontFamily = family),
        labelMedium = base.labelMedium.copy(fontFamily = family),
        labelSmall = base.labelSmall.copy(fontFamily = family)
    )
}
