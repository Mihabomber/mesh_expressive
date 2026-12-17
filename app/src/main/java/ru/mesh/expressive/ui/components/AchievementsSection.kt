package ru.mesh.expressive.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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

/** Серии, итоги недели и кнопка «Все достижения» — сам список открывается отдельным окном. */
@Composable
fun AchievementsSection(
    series: MarkSeries,
    achievements: List<Achievement>,
    summaryText: String = "",
    onShareSchedule: () -> Unit
) {
    var showAll by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (showAll) AllAchievementsDialog(achievements) { showAll = false }
    val got = achievements.count { it.unlocked }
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
                    Text("📊 Итоги недели: $summaryText", style = MaterialTheme.typography.bodyMedium)
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Получено достижений: $got из ${achievements.size}", style = MaterialTheme.typography.labelLarge)
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { if (achievements.isEmpty()) 0f else got / achievements.size.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                    )
                }
                AppButton(onClick = { showAll = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("🏆  Все достижения")
                }
                AppFilledTonalButton(onClick = onShareSchedule, modifier = Modifier.fillMaxWidth()) {
                    Text("🖼️  Расписание на завтра картинкой")
                }
            }
        }
    }
}

private val levelTitles = mapOf(1 to "Лёгкие", 2 to "Средние", 3 to "Сложные", 4 to "Легендарные")

/** Полный список достижений по сложности. */
@Composable
private fun AllAchievementsDialog(list: List<Achievement>, onDismiss: () -> Unit) {
    var selected by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Achievement?>(null) }
    selected?.let { AchievementDialog(it) { selected = null } }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Достижения", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Получено ${list.count { it.unlocked }} из ${list.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AppTextButton(onClick = onDismiss) { Text("Закрыть") }
                }
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(104.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    levelTitles.forEach { (level, title) ->
                        val group = list.filter { it.level == level }
                        if (group.isNotEmpty()) {
                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                                Text(
                                    "$title · ${group.count { it.unlocked }}/${group.size}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            items(group, key = { it.id }) { BadgeItem(it) { selected = it } }
                        }
                    }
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
private fun BadgeItem(a: Achievement, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(
                    if (a.unlocked) androidx.compose.ui.graphics.Brush.radialGradient(
                        listOf(Color(0xFF3A4366), Color(0xFF151A2E))
                    ) else androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.surfaceContainerHighest),
                    CircleShape
                )
                .border(
                    3.dp,
                    if (a.unlocked) Color(ru.mesh.expressive.share.AchievementIcons.tint(a.icon)) else MaterialTheme.colorScheme.outlineVariant,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Canvas(Modifier.size(44.dp)) {
                drawIntoCanvas { cv ->
                    ru.mesh.expressive.share.AchievementIcons.draw(
                        cv.nativeCanvas, a.icon, size.width / 2, size.height / 2, size.width / 2 * 0.8f,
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

/** Окно с пояснением: что это за достижение и как его получить. */
@Composable
private fun AchievementDialog(a: Achievement, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            androidx.compose.foundation.Canvas(Modifier.size(88.dp)) {
                drawIntoCanvas { cv ->
                    ru.mesh.expressive.share.AchievementIcons.draw(
                        cv.nativeCanvas, a.icon, size.width / 2, size.height / 2, size.width / 2 * 0.8f,
                        if (a.unlocked) ru.mesh.expressive.share.AchievementIcons.tint(a.icon)
                        else android.graphics.Color.argb(90, 150, 150, 150)
                    )
                }
            }
        },
        title = { Text(a.title, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (a.unlocked) "✅ Получено!" else "🔒 Пока не получено",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text("Как получить", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(a.description, style = MaterialTheme.typography.bodyMedium)
                if (!a.unlocked && a.progress.isNotBlank()) {
                    Text("Сейчас: ${a.progress}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                Text(
                    "Считается автоматически по оценкам в дневнике.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { AppTextButton(onClick = onDismiss) { Text("Понятно") } }
    )
}
