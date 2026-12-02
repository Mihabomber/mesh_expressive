package ru.mesh.expressive.ui.screens

import ru.mesh.expressive.ui.components.AppTextButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mesh.expressive.data.model.*
import ru.mesh.expressive.ui.components.ExpressiveChipSegmentedToggle
import ru.mesh.expressive.ui.components.ExpressiveHomeworkSegmentCard
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.computeNextSchoolDayInfo
import ru.mesh.expressive.ui.components.expressiveBounceClick
import ru.mesh.expressive.ui.components.formatRussianTasksRemaining
import ru.mesh.expressive.ui.components.formatWeightSuperscript
import ru.mesh.expressive.ui.components.matchesNextSchoolDay
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.DashboardDay
import ru.mesh.expressive.ui.viewmodel.MainTab
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel
import ru.mesh.expressive.ui.components.displayName

@Composable
fun DashboardScreen(
    viewModel: MeshMainViewModel,
    onNavigate: (MainTab) -> Unit
) {
    val profile by viewModel.studentProfile.collectAsState()
    val scheduleToday by viewModel.scheduleToday.collectAsState()
    val scheduleTomorrow by viewModel.scheduleTomorrow.collectAsState()
    val homeworkList by viewModel.homeworkList.collectAsState()
    val meals by viewModel.mealsBalance.collectAsState()
    val dashboardDay by viewModel.dashboardDay.collectAsState()
    val isCompactSchedule by viewModel.isCompactSchedule.collectAsState()
    val hideExtraActivities by viewModel.hideExtraActivities.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val activeGpa by viewModel.activeGpa.collectAsState()
    val epguSyncError by viewModel.epguSyncError.collectAsState()
    val dnevnikRuError by viewModel.dnevnikRuError.collectAsState()
    val subjectSummaries by viewModel.subjectSummaries.collectAsState()
    val isDnevnikRu = ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.isDnevnikRu
    val recentMarks = remember(subjectSummaries) {
        ru.mesh.expressive.data.remote.DnevnikRuApi.recentMarks(subjectSummaries, java.time.LocalDate.now())
    }
    val isCollegeRegion by viewModel.isCollegeRegion.collectAsState()
    val lastSync by viewModel.lastSyncMillis.collectAsState()
    val offline by viewModel.offlineNote.collectAsState()
    val style by viewModel.uiStyle.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val weekSummaryText = remember(subjectSummaries) {
        ru.mesh.expressive.util.Achievements.weekSummary(subjectSummaries).text()
    }
    val achievements = remember(subjectSummaries) {
        if (isDnevnikRu && subjectSummaries.isNotEmpty())
            ru.mesh.expressive.util.Achievements.compute(subjectSummaries) else null
    }

    val filteredToday = remember(scheduleToday, hideExtraActivities) {
        if (hideExtraActivities) scheduleToday.filterNot { it.isExtraActivity } else scheduleToday
    }
    val filteredTomorrow = remember(scheduleTomorrow, hideExtraActivities) {
        if (hideExtraActivities) scheduleTomorrow.filterNot { it.isExtraActivity } else scheduleTomorrow
    }

    DashboardContent(
        profile = profile,
        scheduleToday = filteredToday,
        scheduleTomorrow = filteredTomorrow,
        homeworkList = homeworkList,
        meals = meals,
        dashboardDay = dashboardDay,
        isCompactSchedule = isCompactSchedule,
        isRefreshing = isRefreshing,
        activeGpa = activeGpa,
        epguSyncError = if (isDnevnikRu) dnevnikRuError else epguSyncError,
        recentMarks = if (isDnevnikRu && viewModel.isLoggedIn) recentMarks else null,
        syncLabel = if (isDnevnikRu && viewModel.isLoggedIn) ru.mesh.expressive.util.DateUtils.updatedLabel(lastSync) else "",
        offline = offline,
        achievements = achievements,
        weekSummaryText = weekSummaryText,
        onShareSchedule = {
            val week = viewModel.sessionManager.cachedWeekSchedule ?: emptyMap()
            scope.launch {
                val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    ru.mesh.expressive.share.ScheduleImage.render(
                        context, week, style, achievements?.first, achievements?.second.orEmpty(), weekSummaryText, viewModel.sessionManager.cachedHomeworkList.orEmpty()
                    )
                }
                ru.mesh.expressive.share.ScheduleImage.share(context, bmp)
            }
        },
        onOpenMark = { viewModel.openMarkDetails(it) },
        isCollegeRegion = isCollegeRegion,
        isLoggedIn = viewModel.isLoggedIn,
        onRefresh = { viewModel.refreshData() },
        onNavigate = onNavigate,
        onSelectDashboardDay = { viewModel.selectDashboardDay(it) },
        onOpenLessonDetails = { viewModel.openLessonDetails(it) },
        onOpenHomeworkDetails = { viewModel.openHomeworkDetails(it) },
        onToggleHomework = { viewModel.toggleHomework(it) },
        vacationsCard = {
            ru.mesh.expressive.ui.components.VacationsCard(viewModel = viewModel)
        }
    )
}

@Composable
fun DashboardContent(
    profile: StudentProfile,
    scheduleToday: List<LessonScheduleItem>,
    scheduleTomorrow: List<LessonScheduleItem>,
    homeworkList: List<HomeworkItem>,
    meals: MealsBalance,
    dashboardDay: DashboardDay,
    isCompactSchedule: Boolean,
    isRefreshing: Boolean,
    activeGpa: Double,
    epguSyncError: String? = null,
    recentMarks: List<ru.mesh.expressive.data.model.MarkItem>? = null,
    onOpenMark: (ru.mesh.expressive.data.model.MarkItem) -> Unit = {},
    syncLabel: String = "",
    offline: Boolean = false,
    achievements: Pair<ru.mesh.expressive.util.MarkSeries, List<ru.mesh.expressive.util.Achievement>>? = null,
    onShareSchedule: () -> Unit = {},
    weekSummaryText: String = "",
    isCollegeRegion: Boolean = false,
    isLoggedIn: Boolean,
    onRefresh: () -> Unit,
    onNavigate: (MainTab) -> Unit,
    onSelectDashboardDay: (DashboardDay) -> Unit,
    onOpenLessonDetails: (LessonScheduleItem) -> Unit,
    onOpenHomeworkDetails: (HomeworkItem) -> Unit,
    onToggleHomework: (String) -> Unit,
    vacationsCard: @Composable () -> Unit = {}
) {
    val nextSchoolDayInfo = remember { computeNextSchoolDayInfo() }
    val dayTitle = nextSchoolDayInfo.dayTitle

    val tomorrowAllHw = remember(homeworkList, nextSchoolDayInfo) {
        homeworkList.filter { it.matchesNextSchoolDay(nextSchoolDayInfo) }
    }
    val tomorrowPendingHw = remember(tomorrowAllHw) {
        tomorrowAllHw.filter { !it.isDone }
    }
    val allPendingHw = remember(homeworkList) {
        homeworkList.filter { !it.isDone }
    }

    val hasTomorrowSection = tomorrowAllHw.isNotEmpty()
    val sectionTitle = if (hasTomorrowSection) "Домашка $dayTitle" else "Ближайшие задания"
    val displayedHw = remember(hasTomorrowSection, tomorrowPendingHw, allPendingHw) {
        if (hasTomorrowSection) tomorrowPendingHw.take(3) else allPendingHw.take(3)
    }
    val totalInSectionPool = if (hasTomorrowSection) tomorrowPendingHw.size else allPendingHw.size
    val remainingCount = (totalInSectionPool - displayedHw.size).coerceAtLeast(0)

    ExpressivePullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
        val rightSide = setOf("schedule_header", "schedule_empty", "homework_section", "vacations_card")
        val sections: androidx.compose.foundation.lazy.LazyListScope.(Int) -> Unit = { part ->
            fun androidx.compose.foundation.lazy.LazyListScope.pitem(
                key: String,
                content: @Composable androidx.compose.foundation.lazy.LazyItemScope.() -> Unit
            ) {
                val side = if (key in rightSide) 1 else 0
                if (!wide || side == part) item(key = key, content = content)
            }
            if (!epguSyncError.isNullOrBlank()) {
                pitem("epgu_sync_error") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = epguSyncError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            AppTextButton(onClick = onRefresh) {
                                Text("Повторить")
                            }
                        }
                    }
                }
            }

            // Demo Mode Banner
            if (!isLoggedIn) {
                pitem("demo_banner") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ExpressiveCardShape)
                            .clickable { onNavigate(MainTab.AUTH) },
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Демонстрационный режим",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = "Данные вымышлены. Нажмите для входа через mos.ru",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            // 1. Expressive Header
            pitem("sync_status") {
                ru.mesh.expressive.util.Seasons.current()?.let { season ->
                    Text(
                        season.greeting,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (syncLabel.isNotBlank() || offline) {
                    Text(
                        text = buildString {
                            if (offline) append("Нет связи — показаны сохранённые данные. ")
                            append(syncLabel)
                        }.trim().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (offline) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            pitem("profile_header") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveHeroShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 7-Sided Cookie Avatar
                    ru.mesh.expressive.ui.components.StudentAvatar(
                        profile = profile,
                        shape = M3Cookie7Shape(7),
                        modifier = Modifier.size(64.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        textStyle = MaterialTheme.typography.titleLarge
                    )

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.isDnevnikRu) {
                                profile.displayName.ifBlank { "Ученик" }
                            } else if (profile.firstName.isNotBlank()) "Привет, ${profile.firstName}!" else "Дневник МЭШ",
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (profile.className.isNotBlank() || profile.schoolName.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (profile.className.isNotBlank()) {
                                    Surface(
                                        shape = PillShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = profile.className,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                if (profile.schoolName.isNotBlank()) {
                                    Text(
                                        text = profile.schoolName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = if (ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.isDnevnikRu) "Электронный дневник" else "Московская электронная школа",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }

        // 2. Overview Row: GPA & Moskvionok Balance
        pitem("overview_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // GPA Card
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .expressiveBounceClick { onNavigate(MainTab.MARKS) },
                    shape = ExpressiveCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Ср. балл",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = Icons.Rounded.TrendingUp,
                                    contentDescription = null,
                                    tint = ScoreGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (activeGpa > 0.0) String.format(java.util.Locale.getDefault(), "%.2f", activeGpa) else "—",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (activeGpa > 0.0) ScoreGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = if (activeGpa > 0.0) "Текущий период" else "Оценок пока нет",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.supportsMeals) {
                    // Москвёнок (Питание) Card
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .expressiveBounceClick { onNavigate(MainTab.MEALS) },
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Москвёнок",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Restaurant,
                                        contentDescription = null,
                                        tint = MoskvionokBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = String.format(java.util.Locale.getDefault(), "%.2f ₽", meals.clientBalanceRub),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(22.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = if (meals.hotMealSubscribed) "Горячее питание" else "Баланс счёта",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isCollegeRegion) {
            pitem("college_quick_actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .expressiveBounceClick { onNavigate(MainTab.STUDENT_CARD) },
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Badge,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Студенческий",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "QR и билет",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .expressiveBounceClick { onNavigate(MainTab.GRADEBOOK) },
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Зачётка",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = if (profile.gradeBookNumber.isNotBlank()) "№ ${profile.gradeBookNumber}" else "Аттестация и ГИА",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        if (recentMarks != null) {
            pitem("recent_marks") {
                RecentMarksSection(marks = recentMarks, onOpenMark = onOpenMark)
            }
        }

        // 4. Schedule Section with Segmented Toggle (Сегодня / Завтра)
        if (achievements != null) {
            pitem("achievements") {
                ru.mesh.expressive.ui.components.AchievementsSection(
                    series = achievements.first,
                    achievements = achievements.second,
                    summaryText = weekSummaryText,
                    onShareSchedule = onShareSchedule
                )
            }
        }

        pitem("schedule_header") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Расписание",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    // Expressive Chip Segmented Selector (Чипсины)
                    ExpressiveChipSegmentedToggle(
                        items = listOf(DashboardDay.TODAY, DashboardDay.TOMORROW),
                        selectedItem = dashboardDay,
                        onItemSelected = onSelectDashboardDay,
                        label = { when (it) { DashboardDay.TODAY -> "Сегодня"; DashboardDay.TOMORROW -> "Завтра" } }
                    )
                }
            }
        }

        val currentSchedule = if (dashboardDay == DashboardDay.TODAY) scheduleToday else scheduleTomorrow
        if (currentSchedule.isEmpty()) {
            pitem("schedule_empty") {
                ru.mesh.expressive.ui.components.ExpressiveEmptyState(
                    title = "Здесь ничего нет",
                    subtitle = "На выбранный день уроков в расписании нет",
                    icon = Icons.Rounded.EventBusy
                )
            }
        } else {
            itemsIndexed(
                items = currentSchedule,
                key = { index, it -> "${index}_${it.id.ifBlank { "${dashboardDay.name}_${it.lessonNumber}_${it.startTime}_${it.subject}" }}" },
                contentType = { _, _ -> "lesson" }
            ) { _, lesson ->
                LessonCard(
                    lesson = lesson,
                    isCompact = isCompactSchedule,
                    onClick = { onOpenLessonDetails(lesson) }
                )
            }
        }


        pitem("homework_section") {
            Spacer(modifier = Modifier.height(6.dp))
            DashboardHomeworkSection(
                sectionTitle = sectionTitle,
                dayTitle = dayTitle,
                hasTomorrowSection = hasTomorrowSection,
                tomorrowAllHw = tomorrowAllHw,
                tomorrowPendingHw = tomorrowPendingHw,
                allPendingHw = allPendingHw,
                displayedHw = displayedHw,
                remainingCount = remainingCount,
                totalHomeworkCount = homeworkList.size,
                onNavigateToHomework = { onNavigate(MainTab.HOMEWORK) },
                onOpenHomeworkDetails = onOpenHomeworkDetails,
                onToggleHomework = onToggleHomework
            )
        }

        // Каникулы и учебные периоды внизу экрана
        pitem("vacations_card") {
            Spacer(modifier = Modifier.height(6.dp))
            vacationsCard()
        }
        }
        if (wide) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                for (part in 0..1) {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp)
                    ) { sections(part) }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp)
            ) { sections(0) }
        }
    }
}

@Composable
private fun RecentMarksSection(
    marks: List<ru.mesh.expressive.data.model.MarkItem>,
    onOpenMark: (ru.mesh.expressive.data.model.MarkItem) -> Unit
) {
    var expanded by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(false)
    }
    val shown = if (expanded) marks else marks.take(5)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Свежие оценки",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = ExpressiveCardShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(Modifier.padding(vertical = 8.dp)) {
                if (marks.isEmpty()) {
                    Text(
                        text = "За последние 14 дней оценок нет",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                shown.forEachIndexed { index, mark ->
                    // Оценки плавно «влетают» справа по очереди
                    var visible by remember(mark.id) { mutableStateOf(false) }
                    LaunchedEffect(mark.id) {
                        delay(80L * index.coerceAtMost(8))
                        visible = true
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = visible,
                        enter = androidx.compose.animation.slideInHorizontally(
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = 0.65f, stiffness = 260f
                            ),
                            initialOffsetX = { it }
                        ) + androidx.compose.animation.fadeIn()
                    ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenMark(mark) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = mark.subject,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ru.mesh.expressive.util.DateUtils.formatRelativeDate(mark.date),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        ru.mesh.expressive.ui.components.ExpressiveMarkPlaque(
                            mark = mark,
                            onClick = { onOpenMark(mark) }
                        )
                    }
                    }
                }
                if (marks.size > 5) {
                    AppTextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(if (expanded) "Свернуть" else "Показать все (${marks.size})")
                    }
                }
            }
        }
    }
}

@Composable
fun SegmentedPill(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
        label = "pillBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "pillText"
    )

    Box(
        modifier = Modifier
            .clip(PillShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = textColor
        )
    }
}

private fun isLessonCurrentlyOngoing(lesson: LessonScheduleItem): Boolean {
    if (lesson.isCanceled) return false
    if (lesson.isOngoing) return true
    return try {
        val now = java.util.Calendar.getInstance()
        if (lesson.date.isNotBlank()) {
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(now.time)
            if (lesson.date != today) return false
        }
        val currentSeconds = now.get(java.util.Calendar.HOUR_OF_DAY) * 3600 +
            now.get(java.util.Calendar.MINUTE) * 60 +
            now.get(java.util.Calendar.SECOND)
        val startParts = lesson.startTime.split(":")
        val endParts = lesson.endTime.split(":")
        if (startParts.size >= 2 && endParts.size >= 2) {
            val startSeconds = (startParts[0].trim().toInt() * 60 + startParts[1].trim().toInt()) * 60
            val endSeconds = (endParts[0].trim().toInt() * 60 + endParts[1].trim().toInt()) * 60
            currentSeconds in startSeconds until endSeconds
        } else {
            false
        }
    } catch (_: Exception) {
        false
    }
}

private fun calculateLessonProgress(startTime: String, endTime: String): Float {
    return try {
        val now = java.util.Calendar.getInstance()
        val currentSeconds = now.get(java.util.Calendar.HOUR_OF_DAY) * 3600 +
            now.get(java.util.Calendar.MINUTE) * 60 +
            now.get(java.util.Calendar.SECOND)
        val startParts = startTime.split(":")
        val endParts = endTime.split(":")
        if (startParts.size >= 2 && endParts.size >= 2) {
            val startSeconds = (startParts[0].trim().toInt() * 60 + startParts[1].trim().toInt()) * 60
            val endSeconds = (endParts[0].trim().toInt() * 60 + endParts[1].trim().toInt()) * 60
            if (endSeconds > startSeconds) {
                return ((currentSeconds - startSeconds).toFloat() / (endSeconds - startSeconds).toFloat())
                    .coerceIn(0f, 1f)
            }
        }
        0f
    } catch (_: Exception) {
        0f
    }
}

@Composable
private fun rememberLessonProgress(startTime: String, endTime: String): Float {
    var rawProgress by remember(startTime, endTime) {
        mutableFloatStateOf(calculateLessonProgress(startTime, endTime))
    }
    LaunchedEffect(startTime, endTime) {
        while (true) {
            rawProgress = calculateLessonProgress(startTime, endTime)
            kotlinx.coroutines.delay(10_000L)
        }
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessLow
        ),
        label = "lesson_progress"
    )
    return animatedProgress
}

@Composable
private fun TeacherReplacedBadge(isDark: Boolean) {
    val replaceColor = if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100)
    val replaceBg = if (isDark) Color(0xFF2C2218) else Color(0xFFFFF3E0)
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = replaceBg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = replaceColor
            )
            Text(
                text = "Замена учителя",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = replaceColor
            )
        }
    }
}

@Composable
private fun LessonMarkBadgeItem(
    text: String,
    isPoint: Boolean,
    compact: Boolean
) {
    Surface(
        shape = RoundedCornerShape(if (compact) 8.dp else 10.dp),
        color = if (isPoint) ScoreOrangeContainer else MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(
                horizontal = 8.dp,
                vertical = if (compact) 2.dp else 4.dp
            ),
            fontWeight = FontWeight.Bold,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
            color = if (isPoint) ScoreOrange else MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

@Composable
private fun LessonMarksRow(
    lesson: LessonScheduleItem,
    compact: Boolean
) {
    if (lesson.marks.isNotEmpty()) {
        val showPrefix = !compact && lesson.marks.size == 1
        lesson.marks.forEach { m ->
            val isPt = m.isPoint || m.rawValue.endsWith(".") || m.rawValue == "."
            val baseText = when {
                m.rawValue.isNotBlank() -> m.rawValue
                isPt -> if (m.value > 0) "${m.value}." else "•"
                m.value > 0 -> "${m.value}"
                else -> "•"
            }
            val weightSuper = if (m.weight > 1.0) formatWeightSuperscript(m.weight) else ""
            val prefix = if (showPrefix) (if (isPt) "Точка: " else "Оценка: ") else ""
            LessonMarkBadgeItem(
                text = "$prefix$baseText$weightSuper",
                isPoint = isPt,
                compact = compact
            )
        }
    } else {
        val hasMark = lesson.mark != null || lesson.isPoint || !lesson.rawMark.isNullOrBlank()
        if (hasMark) {
            val isPt = lesson.isPoint || lesson.rawMark?.endsWith(".") == true || lesson.rawMark == "."
            val baseText = when {
                !lesson.rawMark.isNullOrBlank() -> lesson.rawMark!!
                isPt -> if (lesson.mark != null) "${lesson.mark}." else "•"
                lesson.mark != null -> "${lesson.mark}"
                else -> "•"
            }
            val weightSuper = if (lesson.markWeight > 1.0) formatWeightSuperscript(lesson.markWeight) else ""
            val prefix = if (!compact) (if (isPt) "Точка: " else "Оценка: ") else ""
            LessonMarkBadgeItem(
                text = "$prefix$baseText$weightSuper",
                isPoint = isPt,
                compact = compact
            )
        }
    }
}

@Composable
fun LessonCard(
    lesson: LessonScheduleItem,
    isCompact: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val isDark = isSystemInDarkTheme()
    var isOngoing by remember(lesson.id, lesson.date, lesson.startTime, lesson.endTime, lesson.isOngoing, lesson.isCanceled) {
        mutableStateOf(isLessonCurrentlyOngoing(lesson))
    }
    LaunchedEffect(lesson.id, lesson.date, lesson.startTime, lesson.endTime, lesson.isOngoing, lesson.isCanceled) {
        while (true) {
            isOngoing = isLessonCurrentlyOngoing(lesson)
            kotlinx.coroutines.delay(10_000L)
        }
    }
    if (isCompact) {
        val compactShape = RoundedCornerShape(14.dp)
        val compactColor = if (isOngoing)
            MaterialTheme.colorScheme.primaryContainer
        else
            MaterialTheme.colorScheme.surfaceContainerLow
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(compactShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            shape = compactShape,
            colors = CardDefaults.cardColors(
                containerColor = if (isOngoing)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (isOngoing) {
                    val progress = rememberLessonProgress(lesson.startTime, lesson.endTime)
                    Box(modifier = Modifier.matchParentSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction = progress)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                        )
                    }
                    Box(
                        modifier = Modifier.matchParentSize(),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction = progress)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)
                                    )
                            )
                        }
                    }
                }
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (lesson.isOngoing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${lesson.lessonNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lesson.isOngoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${lesson.startTime}–${lesson.endTime}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (lesson.room.isNotBlank() && lesson.room != "—") {
                            Text(
                                text = " • ${lesson.room}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = lesson.subject,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LessonAttendanceBadge(status = lesson.attendanceStatus, compact = true)
                        LessonMarksRow(lesson = lesson, compact = true)
                    }
                }

                if (lesson.isReplaced && !lesson.isCanceled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TeacherReplacedBadge(isDark = isDark)
                }

                if (!lesson.homework.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    ru.mesh.expressive.ui.components.LinkifiedText(
                        text = "ДЗ: ${lesson.homework}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
    } else {
        // Standard view: cabinet moved to time row, teacher removed completely
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ExpressiveCardShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            shape = ExpressiveCardShape,
            colors = CardDefaults.cardColors(
                containerColor = if (isOngoing)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (isOngoing) {
                    val progress = rememberLessonProgress(lesson.startTime, lesson.endTime)
                    Box(modifier = Modifier.matchParentSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction = progress)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                        )
                    }
                    Box(
                        modifier = Modifier.matchParentSize(),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.5.dp)
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction = progress)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)
                                    )
                            )
                        }
                    }
                }
                Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (lesson.isOngoing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${lesson.lessonNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lesson.isOngoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        val timeAndRoom = buildString {
                            append("${lesson.startTime} – ${lesson.endTime}")
                            if (lesson.room.isNotBlank() && lesson.room != "—") {
                                append(" • ${lesson.room}")
                            }
                        }
                        Text(
                            text = timeAndRoom,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LessonAttendanceBadge(status = lesson.attendanceStatus, compact = false)
                        LessonMarksRow(lesson = lesson, compact = false)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = lesson.subject,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (lesson.isOngoing) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = "ИДЕТ СЕЙЧАС",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                if (lesson.isReplaced && !lesson.isCanceled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TeacherReplacedBadge(isDark = isDark)
                }

                if (!lesson.homework.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ДЗ: ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            ru.mesh.expressive.ui.components.LinkifiedText(
                                text = lesson.homework,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun DashboardHomeworkSection(
    sectionTitle: String,
    dayTitle: String,
    hasTomorrowSection: Boolean,
    tomorrowAllHw: List<HomeworkItem>,
    tomorrowPendingHw: List<HomeworkItem>,
    allPendingHw: List<HomeworkItem>,
    displayedHw: List<HomeworkItem>,
    remainingCount: Int,
    totalHomeworkCount: Int,
    onNavigateToHomework: () -> Unit,
    onOpenHomeworkDetails: (HomeworkItem) -> Unit,
    onToggleHomework: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sectionTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                val subtitle = when {
                    hasTomorrowSection -> {
                        val doneCount = tomorrowAllHw.size - tomorrowPendingHw.size
                        if (tomorrowPendingHw.isEmpty()) {
                            "Все ${tomorrowAllHw.size} выполнены"
                        } else {
                            "Выполнено $doneCount из ${tomorrowAllHw.size}"
                        }
                    }
                    allPendingHw.isNotEmpty() -> "${formatRussianTasksRemaining(allPendingHw.size)} активно"
                    totalHomeworkCount > 0 -> "Все задания выполнены"
                    else -> ""
                }
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (totalHomeworkCount > 0) {
                Surface(
                    onClick = onNavigateToHomework,
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Все · $totalHomeworkCount",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        if (hasTomorrowSection && tomorrowPendingHw.isEmpty()) {
            Surface(
                onClick = onNavigateToHomework,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Всё $dayTitle сделано",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Готово ${tomorrowAllHw.size} из ${tomorrowAllHw.size} — открыть меню домашки",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else if (displayedHw.isEmpty()) {
            ru.mesh.expressive.ui.components.ExpressiveEmptyState(
                title = "Здесь ничего нет",
                subtitle = if (totalHomeworkCount == 0) "Домашних заданий не найдено" else "Все задания выполнены",
                icon = Icons.Rounded.CheckCircleOutline
            )
        } else {
            val showMoreFooter = remainingCount > 0
            val totalSegments = displayedHw.size + (if (showMoreFooter) 1 else 0)
            var segCursor = 0
            val pendingVisualDone = remember { mutableStateMapOf<String, Boolean>() }
            val toggleScope = rememberCoroutineScope()

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                displayedHw.forEach { hw ->
                    val shape = expressiveSheetSegmentShape(segCursor++, totalSegments)
                    key(hw.id) {
                        val visualHw = pendingVisualDone[hw.id]?.let { hw.copy(isDone = it) } ?: hw
                        ExpressiveHomeworkSegmentCard(
                            homework = visualHw,
                            shape = shape,
                            onClick = { onOpenHomeworkDetails(hw) },
                            onToggle = {
                                if (hw.id !in pendingVisualDone) {
                                    pendingVisualDone[hw.id] = !hw.isDone
                                    toggleScope.launch {
                                        delay(340L)
                                        pendingVisualDone.remove(hw.id)
                                        onToggleHomework(hw.id)
                                    }
                                }
                            },
                            maxDescriptionLines = 2,
                            showDateBadge = !hasTomorrowSection
                        )
                    }
                }

                if (showMoreFooter) {
                    Surface(
                        onClick = onNavigateToHomework,
                        modifier = Modifier.fillMaxWidth(),
                        shape = expressiveSheetSegmentShape(segCursor, totalSegments),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ещё ${formatRussianTasksRemaining(remainingCount)} — открыть все",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HomeworkCard(
    homework: HomeworkItem,
    onClick: () -> Unit = {},
    onToggle: () -> Unit
) {
    ExpressiveHomeworkSegmentCard(
        homework = homework,
        shape = ExpressiveCardShape,
        onClick = onClick,
        onToggle = onToggle,
        maxDescriptionLines = 2
    )
}

@Preview(showBackground = true, device = "id:pixel_8")
@Composable
fun DashboardScreenPreview() {
    MeshExpressiveTheme(dynamicColor = false) {
        DashboardContent(
            profile = StudentProfile(
                firstName = "Александр",
                lastName = "Смирнов",
                className = "10 \"А\"",
                schoolName = "Школа № 1502",
                gpa = 4.82
            ),
            scheduleToday = listOf(
                LessonScheduleItem(
                    id = "1",
                    subject = "Алгебра и начала анализа",
                    room = "304",
                    startTime = "08:30",
                    endTime = "09:15",
                    teacherName = "Иванова Е. В.",
                    isOngoing = false
                ),
                LessonScheduleItem(
                    id = "2",
                    subject = "Информатика",
                    room = "214",
                    startTime = "09:30",
                    endTime = "10:15",
                    teacherName = "Петров С. А.",
                    isOngoing = true
                ),
                LessonScheduleItem(
                    id = "3",
                    subject = "Физика",
                    room = "108",
                    startTime = "10:30",
                    endTime = "11:15",
                    teacherName = "Сидорова М. Н.",
                    isOngoing = false
                )
            ),
            scheduleTomorrow = emptyList(),
            homeworkList = listOf(
                HomeworkItem(
                    id = "101",
                    subject = "Алгебра",
                    description = "Параграф 14, № 14.1 – 14.8 решить в тетради",
                    targetDate = "Завтра",
                    dueDate = "Завтра",
                    isDone = false,
                    hasDigitalTest = true
                ),
                HomeworkItem(
                    id = "102",
                    subject = "Физика",
                    description = "Подготовиться к лабораторной работе №3 и повторить формулы",
                    targetDate = "Завтра",
                    dueDate = "Завтра",
                    isDone = false,
                    attachments = listOf(HomeworkAttachmentItem(name = "lab_3.pdf", url = "https://example.com"))
                ),
                HomeworkItem(
                    id = "103",
                    subject = "Литература",
                    description = "Прочитать главы 4–6 романа «Преступление и наказание»",
                    targetDate = "Завтра",
                    dueDate = "Завтра",
                    isDone = true
                )
            ),
            meals = MealsBalance(
                clientBalanceRub = 450.50
            ),
            dashboardDay = DashboardDay.TODAY,
            isCompactSchedule = false,
            isRefreshing = false,
            activeGpa = 4.82,
            isLoggedIn = true,
            onRefresh = {},
            onNavigate = {},
            onSelectDashboardDay = {},
            onOpenLessonDetails = {},
            onOpenHomeworkDetails = {},
            onToggleHomework = {},
            vacationsCard = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_NO)
@Composable
fun DashboardHomeworkSectionPreviewLight() {
    val allTomorrow = listOf(
        HomeworkItem(
            id = "101",
            subject = "Алгебра и начала анализа",
            description = "Параграф 14, № 14.1 – 14.8 решить в тетради",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = false,
            hasDigitalTest = true
        ),
        HomeworkItem(
            id = "102",
            subject = "Физика",
            description = "Подготовиться к лабораторной работе №3 и повторить формулы",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = false,
            attachments = listOf(HomeworkAttachmentItem(name = "lab_3.pdf", url = "https://example.com"))
        ),
        HomeworkItem(
            id = "103",
            subject = "Английский язык",
            description = "Выучить слова из Unit 4 и сделать упр. 5 на стр. 48",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = false
        ),
        HomeworkItem(
            id = "104",
            subject = "Литература",
            description = "Прочитать главы 4–6",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = true
        )
    )
    MeshExpressiveTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(16.dp)) {
                DashboardHomeworkSection(
                    sectionTitle = "Домашка на завтра",
                    dayTitle = "на завтра",
                    hasTomorrowSection = true,
                    tomorrowAllHw = allTomorrow,
                    tomorrowPendingHw = allTomorrow.filter { !it.isDone },
                    allPendingHw = allTomorrow.filter { !it.isDone },
                    displayedHw = allTomorrow.filter { !it.isDone }.take(2),
                    remainingCount = 1,
                    totalHomeworkCount = 6,
                    onNavigateToHomework = {},
                    onOpenHomeworkDetails = {},
                    onToggleHomework = {}
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 412, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
fun DashboardHomeworkSectionPreviewDark() {
    val allTomorrow = listOf(
        HomeworkItem(
            id = "101",
            subject = "Алгебра",
            description = "Цифровой тест ЦДЗ",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = true,
            hasDigitalTest = true
        ),
        HomeworkItem(
            id = "102",
            subject = "Физика",
            description = "Закон сохранения импульса",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = true
        )
    )
    MeshExpressiveTheme(darkTheme = true, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(16.dp)) {
                DashboardHomeworkSection(
                    sectionTitle = "Домашка на завтра",
                    dayTitle = "на завтра",
                    hasTomorrowSection = true,
                    tomorrowAllHw = allTomorrow,
                    tomorrowPendingHw = emptyList(),
                    allPendingHw = emptyList(),
                    displayedHw = emptyList(),
                    remainingCount = 0,
                    totalHomeworkCount = 2,
                    onNavigateToHomework = {},
                    onOpenHomeworkDetails = {},
                    onToggleHomework = {}
                )
            }
        }
    }
}
