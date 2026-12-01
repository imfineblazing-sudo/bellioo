package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BellioConfig
import com.example.model.BellioDict
import com.example.model.HeroSummary
import com.example.model.ResolvedLesson
import com.example.model.ScheduleEngine
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBellioPalette

@Composable
fun ScheduleScreen(
    config: BellioConfig,
    dict: BellioDict,
    nowMs: Long,
    onOpenSettings: () -> Unit,
    onOpenWidgetPreview: () -> Unit
) {
    val palette = LocalBellioPalette.current
    val livePlan = remember(config, dict, nowMs / 1000L) {
        ScheduleEngine.plan(nowMs, config, dict)
    }
    val hero = remember(livePlan, nowMs / 1000L, palette.doneEmoji, dict) {
        ScheduleEngine.heroData(livePlan, nowMs, palette.doneEmoji, dict)
    }

    // null = live auto day, 0..4 = Mon..Fri manual inspection
    var selectedDayOverride by remember { mutableStateOf<Int?>(null) }

    val displayedLessons = remember(selectedDayOverride, livePlan, config, dict, nowMs / 1000L) {
        val override = selectedDayOverride
        if (override == null) livePlan.lessons
        else ScheduleEngine.planForDayIndex(override, config, dict, nowMs)
    }

    val initialPage = remember(selectedDayOverride, livePlan) {
        if (selectedDayOverride != null) 0
        else {
            val activeIdx = livePlan.lessons.indexOfFirst { it.isCurrent || it.isNext }
            if (activeIdx >= 0) activeIdx else 0
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 700.dp

        if (isExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HeroSummaryCard(
                        hero = hero,
                        nowMs = nowMs,
                        dict = dict,
                        onOpenWidgetPreview = onOpenWidgetPreview
                    )
                    DayFilterBar(
                        selectedDayOverride = selectedDayOverride,
                        dict = dict,
                        onSelectDay = { selectedDayOverride = it }
                    )
                }

                Box(modifier = Modifier.weight(0.55f).fillMaxHeight()) {
                    if (displayedLessons.isEmpty()) {
                        EmptyScheduleCard(dict = dict, onOpenSettings = onOpenSettings)
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(displayedLessons, key = { it.index }) { lesson ->
                                LessonDeckCard(
                                    lesson = lesson,
                                    nowMs = nowMs,
                                    dict = dict,
                                    isCompactHeight = true
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                HeroSummaryCard(
                    hero = hero,
                    nowMs = nowMs,
                    dict = dict,
                    onOpenWidgetPreview = onOpenWidgetPreview
                )
                Spacer(modifier = Modifier.height(10.dp))
                DayFilterBar(
                    selectedDayOverride = selectedDayOverride,
                    dict = dict,
                    onSelectDay = { selectedDayOverride = it }
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (displayedLessons.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyScheduleCard(dict = dict, onOpenSettings = onOpenSettings)
                    }
                } else {
                    val pagerState = rememberPagerState(
                        initialPage = initialPage.coerceIn(0, (displayedLessons.size - 1).coerceAtLeast(0)),
                        pageCount = { displayedLessons.size }
                    )
                    LaunchedEffect(selectedDayOverride) {
                        val target = initialPage.coerceIn(0, (displayedLessons.size - 1).coerceAtLeast(0))
                        pagerState.scrollToPage(target)
                    }

                    VerticalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        pageSpacing = 12.dp
                    ) { page ->
                        val lesson = displayedLessons[page]
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            LessonDeckCard(
                                lesson = lesson,
                                nowMs = nowMs,
                                dict = dict,
                                isCompactHeight = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroSummaryCard(
    hero: HeroSummary,
    nowMs: Long,
    dict: BellioDict,
    onOpenWidgetPreview: () -> Unit
) {
    val palette = LocalBellioPalette.current
    val chipText = if (hero.chip == dict.over) dict.done else hero.chip

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.widgetBgTop, palette.widgetBgMid, palette.widgetBgBottom)
                )
            )
            .border(1.dp, palette.accent.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accent.copy(alpha = 0.2f))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = chipText,
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                if (!hero.extra.isNullOrBlank()) {
                    Text(
                        text = hero.extra,
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${hero.dayName} • ${hero.dateLabel}",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = onOpenWidgetPreview,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("widget_preview_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = dict.ui.widgetPreviewTitle,
                        tint = palette.accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = hero.emoji, fontSize = 26.sp)
                Column {
                    Text(
                        text = hero.title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hero.subtitle.isNotBlank()) {
                        Text(
                            text = hero.subtitle,
                            color = palette.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (hero.targetTimeMs != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = ScheduleEngine.formatCountdownMmSs(hero.targetTimeMs, nowMs),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = Color.White
                    )
                    Text(
                        text = hero.countdownLabel.orEmpty(),
                        color = palette.countdown,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (hero.progress != null) {
            SegmentedProgressBar(
                progress = hero.progress,
                segments = 22,
                activeColor = palette.accent
            )
        }
    }
}

@Composable
private fun DayFilterBar(
    selectedDayOverride: Int?,
    dict: BellioDict,
    onSelectDay: (Int?) -> Unit
) {
    val palette = LocalBellioPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DayChip(
            label = dict.ui.todayBadge,
            selected = selectedDayOverride == null,
            accent = palette.accent,
            panel = palette.panel,
            muted = palette.muted,
            modifier = Modifier
                .weight(1.25f)
                .testTag("day_filter_today"),
            onClick = { onSelectDay(null) }
        )
        dict.ui.weekDaysShort.forEachIndexed { idx, label ->
            DayChip(
                label = label,
                selected = selectedDayOverride == idx,
                accent = palette.accent,
                panel = palette.panel,
                muted = palette.muted,
                modifier = Modifier
                    .weight(1f)
                    .testTag("day_filter_$idx"),
                onClick = { onSelectDay(idx) }
            )
        }
    }
}

@Composable
private fun DayChip(
    label: String,
    selected: Boolean,
    accent: Color,
    panel: Color,
    muted: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent else panel)
            .border(
                width = 1.dp,
                color = if (selected) accent else Color.White.copy(alpha = 0.09f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF0D0C0B) else muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun LessonDeckCard(
    lesson: ResolvedLesson,
    nowMs: Long,
    dict: BellioDict,
    isCompactHeight: Boolean
) {
    val palette = LocalBellioPalette.current
    val u = dict.ui

    val statusText = when {
        lesson.isCurrent -> u.statusNow
        lesson.isNext -> u.statusNext
        lesson.isPast -> u.statusPast
        else -> u.statusUpcoming
    }

    val (rawProgress, countdownText) = when {
        nowMs in lesson.startMs until lesson.endMs -> {
            val span = (lesson.endMs - lesson.startMs).coerceAtLeast(1L)
            val p = ((nowMs - lesson.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            val mins = ScheduleEngine.formatMinutesRemaining(lesson.endMs, nowMs)
            p to u.minToEnd.replace("{m}", mins.toString())
        }
        nowMs < lesson.startMs -> {
            val mins = ScheduleEngine.formatMinutesRemaining(lesson.startMs, nowMs)
            0f to u.minToStart.replace("{m}", mins.toString())
        }
        else -> {
            1f to u.finished
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(stiffness = 300f),
        label = "lesson_progress"
    )

    val cardBrush = if (lesson.isCurrent) {
        Brush.linearGradient(listOf(palette.currentCardStart, palette.currentCardMid, palette.cardEnd))
    } else {
        Brush.linearGradient(listOf(palette.cardStart, palette.cardMid, palette.cardEnd))
    }

    val borderColor = if (lesson.isCurrent) palette.accent else Color.White.copy(alpha = 0.09f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isCompactHeight) Modifier.height(230.dp) else Modifier.fillMaxHeight(0.86f))
            .clip(RoundedCornerShape(27.dp))
            .background(cardBrush)
            .border(1.dp, borderColor, RoundedCornerShape(27.dp))
            .padding(24.dp)
            .testTag("lesson_card_${lesson.index}"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "${u.lessonLabelPrefix} ${String.format("%02d", lesson.index + 1)}",
                fontFamily = JetBrainsMonoFamily,
                color = palette.muted,
                fontSize = 11.sp,
                letterSpacing = 3.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = statusText,
                color = palette.accent,
                fontSize = 11.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Black
            )
        }

        Column {
            Text(
                text = lesson.emoji,
                fontSize = if (isCompactHeight) 36.sp else 46.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = lesson.name,
                color = Color.White,
                fontSize = if (isCompactHeight) 22.sp else 27.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 32.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (lesson.formattedRoom.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = lesson.formattedRoom,
                    color = palette.muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Column {
            Text(
                text = "${lesson.startText} — ${lesson.endText}",
                fontFamily = JetBrainsMonoFamily,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = countdownText,
                color = palette.countdown,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(listOf(palette.barStart, palette.barEnd))
                        )
                )
            }
        }
    }
}

@Composable
private fun EmptyScheduleCard(
    dict: BellioDict,
    onOpenSettings: () -> Unit
) {
    val palette = LocalBellioPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(27.dp))
            .background(
                Brush.linearGradient(listOf(palette.cardStart, palette.cardMid, palette.cardEnd))
            )
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(27.dp))
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "😴", fontSize = 48.sp)
        Text(
            text = dict.noLessons,
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = dict.tapToSetup,
            color = palette.muted,
            style = MaterialTheme.typography.bodyMedium
        )
        Button(
            onClick = onOpenSettings,
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = Color(0xFF0D0C0B)
            ),
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = dict.ui.tabSettings, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SegmentedProgressBar(
    progress: Float,
    segments: Int,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    val activeCount = ((progress.coerceIn(0f, 1f)) * segments).toInt()
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp)
    ) {
        repeat(segments) { idx ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (idx < activeCount) activeColor else Color.White.copy(alpha = 0.14f)
                    )
            )
        }
    }
}
