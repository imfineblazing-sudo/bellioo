package com.example.model

import java.util.Calendar
import kotlin.math.ceil

enum class ScheduleMode {
    LESSON,
    BREAK,
    BEFORE,
    OFF
}

data class ResolvedLesson(
    val index: Int,
    val name: String,
    val room: String,
    val formattedRoom: String,
    val emoji: String,
    val startText: String,
    val endText: String,
    val startMs: Long,
    val endMs: Long,
    val isPast: Boolean,
    val isCurrent: Boolean,
    val isNext: Boolean
)

data class SchedulePlan(
    val lessons: List<ResolvedLesson>,
    val targetDayMillis: Long,
    val targetDayOfWeek: Int, // Calendar.SUNDAY=1 .. Calendar.SATURDAY=7, converted to 0..6 (0=Sun..6=Sat)
    val current: ResolvedLesson?,
    val next: ResolvedLesson?,
    val previous: ResolvedLesson?,
    val isSchoolOverToday: Boolean,
    val mode: ScheduleMode
)

data class HeroSummary(
    val chip: String,
    val extra: String?,
    val emoji: String,
    val title: String,
    val subtitle: String,
    val targetTimeMs: Long?,
    val countdownLabel: String?,
    val progress: Float?,
    val activeLesson: ResolvedLesson?,
    val dayDiff: Int,
    val dayName: String,
    val dateLabel: String
)

object ScheduleEngine {

    fun formatRoom(room: String, dict: BellioDict): String {
        val trimmed = room.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed == "спортзал" || trimmed.equals("gym", ignoreCase = true)) return dict.gym
        return dict.roomPrefix + trimmed
    }

    fun calendarToJsDow(cal: Calendar): Int = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0=Sun..6=Sat

    fun parseAt(baseDay: Calendar, hm: String): Long {
        val parts = hm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return (baseDay.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, h.coerceIn(0, 23))
            set(Calendar.MINUTE, m.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun lessonsForDay(
        dayCal: Calendar,
        cfg: BellioConfig,
        dict: BellioDict,
        nowMs: Long
    ): List<ResolvedLesson> {
        val jsDow = calendarToJsDow(dayCal)
        if (jsDow !in 1..5) return emptyList()
        val daySlots = cfg.week.getOrNull(jsDow - 1) ?: return emptyList()

        return daySlots.mapIndexedNotNull { idx, slot ->
            val bell = cfg.bells.getOrNull(idx) ?: return@mapIndexedNotNull null
            if (slot.subject.isBlank()) return@mapIndexedNotNull null
            val emoji = cfg.subjects[slot.subject] ?: "📘"
            val startMs = parseAt(dayCal, bell.start)
            val endMs = parseAt(dayCal, bell.end)
            ResolvedLesson(
                index = idx,
                name = slot.subject,
                room = slot.room,
                formattedRoom = formatRoom(slot.room, dict),
                emoji = emoji,
                startText = bell.start,
                endText = bell.end,
                startMs = startMs,
                endMs = endMs,
                isPast = endMs <= nowMs,
                isCurrent = false,
                isNext = false
            )
        }
    }

    fun planForDayIndex(
        monToFriIndex: Int,
        cfg: BellioConfig,
        dict: BellioDict,
        nowMs: Long = System.currentTimeMillis()
    ): List<ResolvedLesson> {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val currentJsDow = calendarToJsDow(nowCal)
        val targetJsDow = monToFriIndex + 1 // 1..5
        val dayCal = (nowCal.clone() as Calendar).apply {
            val diff = targetJsDow - currentJsDow
            add(Calendar.DAY_OF_YEAR, diff)
        }
        val raw = lessonsForDay(dayCal, cfg, dict, nowMs)
        if (targetJsDow != currentJsDow) {
            return raw.map { it.copy(isPast = false, isCurrent = false, isNext = false) }
        }
        val cur = raw.firstOrNull { nowMs >= it.startMs && nowMs < it.endMs }
        val nxt = raw.firstOrNull { it.startMs > nowMs }
        return raw.map { l ->
            l.copy(
                isCurrent = cur?.index == l.index,
                isNext = (cur == null && nxt?.index == l.index),
                isPast = l.endMs <= nowMs
            )
        }
    }

    fun plan(
        nowMs: Long,
        cfg: BellioConfig,
        dict: BellioDict
    ): SchedulePlan {
        val d = Calendar.getInstance().apply { timeInMillis = nowMs }
        val isSchool = { cal: Calendar -> calendarToJsDow(cal) in 1..5 }

        if (isSchool(d)) {
            val rawLessons = lessonsForDay(d, cfg, dict, nowMs)
            if (rawLessons.isNotEmpty() && nowMs < rawLessons.last().endMs) {
                val cur = rawLessons.firstOrNull { nowMs >= it.startMs && nowMs < it.endMs }
                val nxt = rawLessons.firstOrNull { it.startMs > nowMs }
                val prev = rawLessons.lastOrNull { it.endMs <= nowMs }
                val mode = when {
                    cur != null -> ScheduleMode.LESSON
                    prev != null -> ScheduleMode.BREAK
                    else -> ScheduleMode.BEFORE
                }
                val marked = rawLessons.map { l ->
                    l.copy(
                        isCurrent = cur?.index == l.index,
                        isNext = (mode == ScheduleMode.BREAK && nxt?.index == l.index) ||
                            (mode == ScheduleMode.BEFORE && l.index == rawLessons.first().index)
                    )
                }
                return SchedulePlan(
                    lessons = marked,
                    targetDayMillis = d.timeInMillis,
                    targetDayOfWeek = calendarToJsDow(d),
                    current = marked.firstOrNull { it.isCurrent },
                    next = marked.firstOrNull { it.startMs > nowMs },
                    previous = prev,
                    isSchoolOverToday = false,
                    mode = mode
                )
            }
        }

        val over = isSchool(d)
        var guard = 0
        do {
            d.add(Calendar.DAY_OF_YEAR, 1)
            guard++
        } while ((!isSchool(d) || lessonsForDay(d, cfg, dict, nowMs).isEmpty()) && guard < 14)

        val upcomingLessons = lessonsForDay(d, cfg, dict, nowMs).map {
            it.copy(isPast = false, isCurrent = false, isNext = false)
        }
        return SchedulePlan(
            lessons = upcomingLessons,
            targetDayMillis = d.timeInMillis,
            targetDayOfWeek = calendarToJsDow(d),
            current = null,
            next = null,
            previous = null,
            isSchoolOverToday = over,
            mode = ScheduleMode.OFF
        )
    }

    fun heroData(
        plan: SchedulePlan,
        nowMs: Long,
        themeDoneEmoji: String,
        dict: BellioDict
    ): HeroSummary {
        val targetCal = Calendar.getInstance().apply { timeInMillis = plan.targetDayMillis }
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val day0Target = (targetCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val day0Now = (nowCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dayDiff = ((day0Target - day0Now) / 86_400_000L).toInt()
        val dayName = if (dayDiff == 1) dict.tomorrow else dict.dayNames[plan.targetDayOfWeek]
        val dateLabel = "${targetCal.get(Calendar.DAY_OF_MONTH)} ${dict.monthNames[targetCal.get(Calendar.MONTH)]}"

        val list = plan.lessons
        if (list.isEmpty()) {
            return HeroSummary(
                chip = dict.off,
                extra = null,
                emoji = "😴",
                title = dict.noLessons,
                subtitle = dict.tapToSetup,
                targetTimeMs = null,
                countdownLabel = null,
                progress = null,
                activeLesson = null,
                dayDiff = 1,
                dayName = dayName,
                dateLabel = dateLabel
            )
        }

        if (plan.mode == ScheduleMode.OFF) {
            val first = list.first()
            val whenPrefix = if (dayDiff == 1) dict.tomorrow else dict.dayInNames[plan.targetDayOfWeek]
            return HeroSummary(
                chip = if (plan.isSchoolOverToday) dict.over else dict.off,
                extra = null,
                emoji = if (plan.isSchoolOverToday) themeDoneEmoji else "😴",
                title = "$whenPrefix ${dict.atTime} ${first.startText}",
                subtitle = listOf(first.name, first.formattedRoom).filter { it.isNotBlank() }.joinToString(", "),
                targetTimeMs = null,
                countdownLabel = null,
                progress = null,
                activeLesson = null,
                dayDiff = dayDiff,
                dayName = dayName,
                dateLabel = dateLabel
            )
        }

        val active = when (plan.mode) {
            ScheduleMode.LESSON -> plan.current
            ScheduleMode.BREAK -> plan.next
            ScheduleMode.BEFORE -> list.firstOrNull()
            ScheduleMode.OFF -> null
        } ?: return HeroSummary(
            chip = dict.off,
            extra = null,
            emoji = "😴",
            title = dict.noNextLessons,
            subtitle = "",
            targetTimeMs = null,
            countdownLabel = null,
            progress = null,
            activeLesson = null,
            dayDiff = dayDiff,
            dayName = dayName,
            dateLabel = dateLabel
        )

        return when (plan.mode) {
            ScheduleMode.LESSON -> {
                val span = (active.endMs - active.startMs).coerceAtLeast(1L)
                val p = ((nowMs - active.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                HeroSummary(
                    chip = dict.now,
                    extra = "${active.index + 1} ${dict.lessonWord}",
                    emoji = active.emoji,
                    title = active.name,
                    subtitle = active.formattedRoom,
                    targetTimeMs = active.endMs,
                    countdownLabel = dict.toEnd,
                    progress = p,
                    activeLesson = active,
                    dayDiff = dayDiff,
                    dayName = dayName,
                    dateLabel = dateLabel
                )
            }
            ScheduleMode.BREAK -> {
                val prevEnd = plan.previous?.endMs
                val p = if (prevEnd != null && active.startMs > prevEnd) {
                    ((nowMs - prevEnd).toFloat() / (active.startMs - prevEnd).toFloat()).coerceIn(0f, 1f)
                } else 0f
                HeroSummary(
                    chip = dict.brk,
                    extra = dict.nextLessonWord.replace("{n}", "${active.index + 1}"),
                    emoji = active.emoji,
                    title = active.name,
                    subtitle = active.formattedRoom,
                    targetTimeMs = active.startMs,
                    countdownLabel = dict.toStart,
                    progress = p,
                    activeLesson = active,
                    dayDiff = dayDiff,
                    dayName = dayName,
                    dateLabel = dateLabel
                )
            }
            else -> HeroSummary(
                chip = dict.first,
                extra = null,
                emoji = active.emoji,
                title = active.name,
                subtitle = active.formattedRoom,
                targetTimeMs = active.startMs,
                countdownLabel = dict.toStart,
                progress = 0f,
                activeLesson = active,
                dayDiff = dayDiff,
                dayName = dayName,
                dateLabel = dateLabel
            )
        }
    }

    fun formatCountdownMmSs(targetMs: Long, nowMs: Long): String {
        val diffSec = ((targetMs - nowMs) / 1000L).coerceAtLeast(0L)
        val hours = diffSec / 3600L
        val mins = (diffSec % 3600L) / 60L
        val secs = diffSec % 60L
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format("%02d:%02d", mins, secs)
        }
    }

    fun formatMinutesRemaining(targetMs: Long, nowMs: Long): Int {
        val diff = (targetMs - nowMs).coerceAtLeast(0L)
        return ceil(diff / 60_000.0).toInt().coerceAtLeast(1)
    }
}
