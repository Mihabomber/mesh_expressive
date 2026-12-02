package ru.mesh.expressive.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Список изменений по версиям. Новые версии добавляются сверху. */
object WhatsNew {
    const val CURRENT_TITLE = "Что нового в 3.3"
    val current: List<String> = listOf(
        "🔠 Размер текста: ползунок в Настройки → Кнопки, стекло и шрифт",
        "🏆 17 достижений с нарисованными значками и итоги недели",
        "🔔 Свой режим звонков: уроки по 40 минут, перемены 15-15-15-10-10-10-5",
        "🎄 Праздничное оформление картинки и поздравление на главной",
        "🖼️ Расписание картинкой теперь с итогами недели"
    )

    /** Показывать ли окно: на первой установке — нет, после обновления — да. */
    fun shouldShow(seenVersion: Int, currentVersion: Int): Boolean =
        seenVersion != -1 && seenVersion < currentVersion
}

@Composable
fun WhatsNewDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(WhatsNew.CURRENT_TITLE, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WhatsNew.current.forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                }
            }
        },
        confirmButton = {
            AppTextButton(onClick = onDismiss) { Text("Понятно") }
        }
    )
}
