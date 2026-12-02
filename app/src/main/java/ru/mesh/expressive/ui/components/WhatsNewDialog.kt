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
    const val CURRENT_TITLE = "Что нового в 3.2"
    val current: List<String> = listOf(
        "🏆 Достижения и серии: «Пять пятёрок подряд», «Неделя без троек» и другие значки",
        "🖼️ Расписание картинкой — в вашем стиле, с достижениями. Можно отправить другу",
        "📴 Работает без интернета: показываем сохранённое и пишем, когда обновлялось",
        "✨ Новые оценки плавно «влетают» на главной",
        "📱 На планшете и складном телефоне экран делится на две колонки",
        "🎨 Выбор значка приложения: несколько цветов (Настройки → Вид)",
        "🧩 Виджет стал красивее: прогресс урока, «через N мин», цветные оценки и домашка"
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
