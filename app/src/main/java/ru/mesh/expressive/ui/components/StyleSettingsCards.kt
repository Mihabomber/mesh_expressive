package ru.mesh.expressive.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import ru.mesh.expressive.ui.theme.AppFont
import ru.mesh.expressive.ui.theme.PillShape
import ru.mesh.expressive.ui.theme.UiStyle

/** "#RRGGBB" или "RRGGBB" в непрозрачный цвет; иначе null. */
internal fun parseHexColor(text: String): Int? {
    val clean = text.trim().removePrefix("#")
    if (clean.length != 6) return null
    return clean.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
}

private fun toHex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

private val gradientPresets = listOf(
    0xFF7C4DFF to 0xFF00B8D4,
    0xFFFF512F to 0xFFDD2476,
    0xFF11998E to 0xFF38EF7D,
    0xFFF7971E to 0xFFFFD200,
    0xFF2193B0 to 0xFF6DD5ED,
    0xFF232526 to 0xFF6B6F75
).map { it.first.toInt() to it.second.toInt() }

/** Выбор любого цвета: оттенок, насыщенность, яркость или код цвета. */
@Composable
private fun AnyColorPicker(color: Int, onChange: (Int) -> Unit) {
    // Оттенок храним отдельно: из серого цвета его обратно не получить
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var brightness by remember { mutableFloatStateOf(hsv[2]) }
    var hex by remember { mutableStateOf(toHex(color)) }

    fun publish() {
        val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))
        hex = toHex(argb)
        onChange(argb)
    }

    @Composable
    fun channel(title: String, value: Float, range: ClosedFloatingPointRange<Float>, set: (Float) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(64.dp))
            Slider(
                value = value,
                onValueChange = { set(it); publish() },
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = Color(color),
                    activeTrackColor = Color(color)
                ),
                modifier = Modifier.weight(1f).height(36.dp)
            )
        }
    }

    Column {
        channel("Цвет", hue, 0f..360f) { hue = it }
        channel("Сочность", saturation, 0f..1f) { saturation = it }
        channel("Яркость", brightness, 0f..1f) { brightness = it }
        OutlinedTextField(
            value = hex,
            onValueChange = { text ->
                hex = text.take(7)
                parseHexColor(text)?.let { argb ->
                    val next = FloatArray(3).also { android.graphics.Color.colorToHSV(argb, it) }
                    hue = next[0]
                    saturation = next[1]
                    brightness = next[2]
                    onChange(argb)
                }
            },
            label = { Text("Код цвета") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun GradientEditor(style: UiStyle, onChange: ((UiStyle) -> UiStyle) -> Unit) {
    var editingStart by remember { mutableStateOf(true) }
    // Меняется при выборе готовой пары, чтобы ползунки перечитали цвет
    var presetVersion by remember { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(PillShape)
                .background(Brush.horizontalGradient(listOf(Color(style.gradientStart), Color(style.gradientEnd)))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Пример кнопки",
                color = skinContentColor(style),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            gradientPresets.forEach { (start, end) ->
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(start), Color(end))))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable {
                            onChange { it.copy(gradientStart = start, gradientEnd = end) }
                            presetVersion++
                        }
                )
            }
        }
        val ends = listOf(true to "Первый цвет", false to "Второй цвет")
        M3ConnectedButtonGroup(
            items = ends,
            selectedItem = ends.first { it.first == editingStart },
            onItemSelected = { editingStart = it.first },
            label = { it.second },
            scrollable = false
        )
        key(editingStart, presetVersion) {
            AnyColorPicker(
                color = if (editingStart) style.gradientStart else style.gradientEnd,
                onChange = { argb ->
                    val first = editingStart
                    onChange { if (first) it.copy(gradientStart = argb) else it.copy(gradientEnd = argb) }
                }
            )
        }
    }
}

@Composable
fun FontPicker(
    style: UiStyle,
    onSelect: (AppFont) -> Unit,
    onFilePicked: (android.net.Uri) -> Unit,
    onWeightShift: (Int) -> Unit = {},
    onFontScale: (Float) -> Unit = {}
) {
    // У файлов шрифтов в разных телефонах разные MIME-типы, поэтому тип не ограничиваем
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onFilePicked(uri)
    }
    val options = listOf(
        AppFont.STANDARD to "Стандартный",
        AppFont.UNBOUNDED to "Unbounded",
        AppFont.CUSTOM to "Свой"
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        M3ConnectedButtonGroup(
            items = options,
            selectedItem = options.first { it.first == style.font },
            onItemSelected = { (font, _) ->
                if (font == AppFont.CUSTOM && style.customFontPath.isBlank()) {
                    picker.launch(arrayOf("*/*"))
                } else {
                    onSelect(font)
                }
            },
            label = { it.second },
            scrollable = true
        )
        AppFilledTonalButton(
            onClick = { picker.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth(),
            shape = PillShape
        ) {
            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Загрузить шрифт (.ttf, .otf)", maxLines = 1)
        }
        val weightLabel = when {
            style.weightShift == 0 -> "обычная"
            style.weightShift > 0 -> "тоньше → жирнее: +${style.weightShift}"
            else -> "тоньше: ${style.weightShift}"
        }
        Text(
            "Толщина шрифта: $weightLabel",
            style = MaterialTheme.typography.labelMedium
        )
        Slider(
            value = style.weightShift / 100f,
            onValueChange = { onWeightShift((it.roundToInt()) * 100) },
            valueRange = -3f..3f,
            steps = 5,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Размер текста: ${(style.fontScale * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelLarge
        )
        Slider(
            value = style.fontScale,
            onValueChange = { onFontScale((it * 20).roundToInt() / 20f) },
            valueRange = 0.8f..1.6f,
            modifier = Modifier.fillMaxWidth()
        )
        if (style.customFontName.isNotBlank()) {
            Text(
                "Загружен: ${style.customFontName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
