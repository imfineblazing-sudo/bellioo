package com.example.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.example.model.ScheduleMode
import com.example.model.SchedulePlan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBellioPalette
import com.example.widget.BellioWidgetProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPreviewSheet(
    config: BellioConfig,
    dict: BellioDict,
    nowMs: Long,
    onDismiss: () -> Unit,
    onPinResult: (String) -> Unit = {}
) {
    val palette = LocalBellioPalette.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val plan = remember(config, dict, nowMs / 1000L) {
        ScheduleEngine.plan(nowMs, config, dict)
    }
    val hero = remember(plan, nowMs / 1000L, palette.doneEmoji, dict) {
        ScheduleEngine.heroData(plan, nowMs, palette.doneEmoji, dict)
    }

    val widgetBrush = Brush.linearGradient(
        listOf(palette.widgetBgTop, palette.widgetBgMid, palette.widgetBgBottom)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.bg,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = dict.ui.widgetPreviewTitle,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                if (appWidgetManager.isRequestPinAppWidgetSupported) {
                    Button(
                        onClick = {
                            val provider = ComponentName(context, BellioWidgetProvider::class.java)
                            val requested = appWidgetManager.requestPinAppWidget(provider, null, null)
                            val msg = if (requested) {
                                if (config.lang == "en") "Widget pin requested" else "Запит на додавання віджета надіслано"
                            } else {
                                if (config.lang == "en") "Launcher does not support widget pinning" else "Лаунчер не підтримує додавання віджета"
                            }
                            onPinResult(msg)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = Color(0xFF0D0C0B)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("pin_widget_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = dict.ui.pinWidgetBtn, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            // Small Widget Preview
            WidgetSectionLabel(dict.ui.widgetSmallLabel, palette.muted)
            SmallWidgetMock(
                hero = hero,
                totalPeriods = config.bells.size,
                nowMs = nowMs,
                dict = dict,
                widgetBrush = widgetBrush
            )

            // Medium Widget Preview
            WidgetSectionLabel(dict.ui.widgetMediumLabel, palette.muted)
            MediumWidgetMock(plan = plan, hero = hero, nowMs = nowMs, dict = dict, widgetBrush = widgetBrush)

            // Large Widget Preview
            WidgetSectionLabel(dict.ui.widgetLargeLabel, palette.muted)
            LargeWidgetMock(plan = plan, hero = hero, nowMs = nowMs, dict = dict, widgetBrush = widgetBrush)

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun WidgetSectionLabel(label: String, muted: Color) {
    Text(
        text = label.uppercase(),
        color = muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp
    )
}

@Composable
private fun SmallWidgetMock(
    hero: HeroSummary,
    totalPeriods: Int,
    nowMs: Long,
    dict: BellioDict,
    widgetBrush: Brush
) {
    val palette = LocalBellioPalette.current
    Column(
        modifier = Modifier
            .width(176.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(widgetBrush)
            .border(1.dp, palette.accent.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.accent.copy(alpha = 0.18f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (hero.chip == dict.over) dict.done else hero.chip,
                    color = palette.accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = hero.activeLesson?.let { "${it.index + 1}/$totalPeriods" } ?: "bellio",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = hero.emoji, fontSize = 21.sp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = hero.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (hero.subtitle.isNotBlank()) {
                    Text(
                        text = hero.subtitle,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            if (hero.targetTimeMs != null) {
                Text(
                    text = ScheduleEngine.formatCountdownMmSs(hero.targetTimeMs, nowMs),
                    fontFamily = JetBrainsMonoFamily,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }
            Text(
                text = "made by saint",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 8.sp
            )
        }

        if (hero.progress != null) {
            SegmentedProgressBar(
                progress = hero.progress,
                segments = 14,
                activeColor = palette.accent
            )
        }
    }
}

@Composable
private fun MediumWidgetMock(
    plan: SchedulePlan,
    hero: HeroSummary,
    nowMs: Long,
    dict: BellioDict,
    widgetBrush: Brush
) {
    val palette = LocalBellioPalette.current
    val fromIdx = (hero.activeLesson?.index ?: -1) + 1
    val rest = plan.lessons.filter { it.index >= fromIdx }.take(3)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(widgetBrush)
            .border(1.dp, palette.accent.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.accent.copy(alpha = 0.18f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (hero.chip == dict.over) dict.done else hero.chip,
                        color = palette.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "${hero.emoji} ${hero.title}",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (hero.subtitle.isNotBlank()) {
                    Text(
                        text = hero.subtitle,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                if (hero.targetTimeMs != null) {
                    Text(
                        text = ScheduleEngine.formatCountdownMmSs(hero.targetTimeMs, nowMs),
                        fontFamily = JetBrainsMonoFamily,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (hero.progress != null) {
                    SegmentedProgressBar(
                        progress = hero.progress,
                        segments = 12,
                        activeColor = palette.accent
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (plan.mode == ScheduleMode.OFF) hero.dayName else dict.ui.upcomingHeading,
                        color = palette.accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "bellio",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (rest.isEmpty()) {
                    Text(
                        text = dict.last,
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    rest.forEach { l ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(palette.accent)
                            )
                            Column {
                                Text(
                                    text = "${l.emoji} ${l.name}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOf(l.startText, l.formattedRoom).filter { it.isNotBlank() }.joinToString(" • "),
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(text = "made by saint", color = Color.White.copy(alpha = 0.45f), fontSize = 8.sp)
        }
    }
}

@Composable
private fun LargeWidgetMock(
    plan: SchedulePlan,
    hero: HeroSummary,
    nowMs: Long,
    dict: BellioDict,
    widgetBrush: Brush
) {
    val palette = LocalBellioPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(widgetBrush)
            .border(1.dp, palette.accent.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = hero.dayName,
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = hero.dateLabel,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.accent.copy(alpha = 0.13f))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hero.chip == dict.over) dict.done else hero.chip,
                        color = palette.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${hero.emoji} ${hero.title}",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (hero.targetTimeMs != null) {
                    Text(
                        text = ScheduleEngine.formatCountdownMmSs(hero.targetTimeMs, nowMs),
                        fontFamily = JetBrainsMonoFamily,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (hero.progress != null) {
                SegmentedProgressBar(
                    progress = hero.progress,
                    segments = 24,
                    activeColor = palette.accent
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            plan.lessons.forEach { l: ResolvedLesson ->
                val alpha = if (l.isPast) 0.42f else 1f
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            when {
                                l.isCurrent -> palette.accent.copy(alpha = 0.2f)
                                l.isNext -> palette.accent.copy(alpha = 0.1f)
                                else -> Color.Transparent
                            }
                        )
                        .then(
                            if (l.isCurrent) Modifier.border(1.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                            else Modifier
                        )
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${l.index + 1}",
                        color = palette.accent.copy(alpha = alpha),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.width(18.dp)
                    )
                    Text(
                        text = "${l.emoji} ${l.name}",
                        color = Color.White.copy(alpha = alpha),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (l.formattedRoom.isNotBlank()) {
                        Text(
                            text = l.formattedRoom,
                            color = Color.White.copy(alpha = 0.6f * alpha),
                            fontSize = 10.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = l.startText,
                        fontFamily = JetBrainsMonoFamily,
                        color = Color.White.copy(alpha = alpha),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(text = "made by saint", color = Color.White.copy(alpha = 0.45f), fontSize = 8.sp)
        }
    }
}
