package ru.mesh.expressive.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mesh.expressive.util.Achievement
import ru.mesh.expressive.util.MarkSeries

/** Серии и значки-достижения, как в играх, плюс кнопка «Поделиться расписанием». */
@Composable
fun AchievementsSection(
    series: MarkSeries,
    achievements: List<Achievement>,
    summaryText: String = "",
    onShareSchedule: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Серии и достижения",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = ru.mesh.expressive.ui.theme.ExpressiveCardShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SeriesTile("🔥", "${series.currentFives}", "пятёрок подряд", Modifier.weight(1f))
                    SeriesTile("🛡️", "${series.daysWithoutLow}", "дней без троек", Modifier.weight(1f))
                }
                if (summaryText.isNotBlank()) {
                    Text(
                        "📊 Итоги недели: $summaryText",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(achievements, key = { it.id }) { BadgeItem(it) }
                }
                AppFilledTonalButton(onClick = onShareSchedule, modifier = Modifier.fillMaxWidth()) {
                    Text("🖼️  Поделиться расписанием картинкой")
                }
            }
        }
    }
}

@Composable
private fun SeriesTile(emoji: String, value: String, label: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.secondaryContainer, androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
            .padding(12.dp)
    ) {
        Text("$emoji $value", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun BadgeItem(a: Achievement) {
    val gold = Color(0xFFFFC107)
    Column(
        modifier = Modifier.width(92.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(
                    if (a.unlocked) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                    CircleShape
                )
                .border(3.dp, if (a.unlocked) gold else MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Canvas(Modifier.size(36.dp)) {
                drawIntoCanvas { cv ->
                    ru.mesh.expressive.share.AchievementIcons.draw(
                        cv.nativeCanvas, a.icon, size.width / 2, size.height / 2, size.width / 2 * 0.92f,
                        if (a.unlocked) ru.mesh.expressive.share.AchievementIcons.tint(a.icon)
                        else android.graphics.Color.argb(90, 150, 150, 150)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            a.title,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (a.unlocked) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.alpha(if (a.unlocked) 1f else 0.6f)
        )
        if (!a.unlocked && a.progress.isNotBlank()) {
            Text(a.progress, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}
