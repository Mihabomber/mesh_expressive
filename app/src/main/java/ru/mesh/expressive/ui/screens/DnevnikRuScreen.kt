package ru.mesh.expressive.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.mesh.expressive.data.remote.DnevnikRuMark
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DnevnikRuState(
    val marks: List<DnevnikRuMark> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val needsLogin: Boolean = false
)

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale("ru"))

private fun formatDay(date: String): String =
    runCatching { LocalDate.parse(date.take(10)).format(dayFormat) }.getOrDefault(date.take(10))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DnevnikRuScreen(
    state: DnevnikRuState,
    onRefresh: () -> Unit,
    onLogin: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text("Оценки", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Назад") }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !state.loading) {
                        Icon(Icons.Rounded.Refresh, "Обновить")
                    }
                    TextButton(onClick = onLogin) { Text("Войти заново") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.error?.let { message ->
                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = if (state.needsLogin) onLogin else onRefresh) {
                                Text(if (state.needsLogin) "Войти заново" else "Повторить")
                            }
                        }
                    }
                }
            }
            if (state.loaded && state.marks.isEmpty()) {
                item {
                    Text(
                        "За последние 30 дней оценок нет",
                        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            state.marks.groupBy { it.date.take(10) }.forEach { (day, marks) ->
                item {
                    Text(
                        formatDay(day),
                        modifier = Modifier.padding(top = 12.dp, start = 4.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(marks) { MarkCard(it) }
            }
        }
    }
}

@Composable
private fun MarkCard(mark: DnevnikRuMark) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                mark.subject,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.width(12.dp))
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Box(
                    Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 52.dp).padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        mark.value,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}
