package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

data class BellPeriod(
    val start: String = "08:15",
    val end: String = "09:00"
)

data class LessonSlot(
    val dayIndex: Int = 0,
    val periodIndex: Int = 0,
    val subject: String = "",
    val room: String = ""
)

@Keep
@IgnoreExtraProperties
data class ReminderItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val emoji: String = "🔔",
    val time: String = "08:00",
    val days: List<Long> = listOf(1L, 2L, 3L, 4L, 5L),
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BellioSettingsDoc(
    val userId: String = "",
    val lang: String = "uk",
    val theme: String = "orange",
    val bells: List<Map<String, Any?>> = emptyList(),
    val subjects: Map<String, Any?> = emptyMap(),
    val slots: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class BellioConfig(
    val lang: String = "uk",
    val theme: String = "orange",
    val bells: List<BellPeriod> = defaultBells(),
    val subjects: Map<String, String> = defaultSubjects(),
    val week: List<List<LessonSlot>> = defaultWeek(),
    val reminders: List<ReminderItem> = defaultReminders()
) {
    fun normalized(): BellioConfig {
        val safeLang = if (lang == "en") "en" else "uk"
        val safeTheme = if (theme == "forest") "forest" else "orange"
        val safeBells = bells.ifEmpty { defaultBells() }.take(15).map {
            BellPeriod(
                start = if (TIME_REGEX.matches(it.start)) it.start else "08:00",
                end = if (TIME_REGEX.matches(it.end)) it.end else "08:45"
            )
        }
        val safeWeek = List(5) { dayIdx ->
            val daySlots = week.getOrNull(dayIdx) ?: emptyList()
            List(safeBells.size) { periodIdx ->
                val existing = daySlots.firstOrNull { it.periodIndex == periodIdx }
                    ?: daySlots.getOrNull(periodIdx)
                LessonSlot(
                    dayIndex = dayIdx,
                    periodIndex = periodIdx,
                    subject = existing?.subject?.trim() ?: "",
                    room = existing?.room?.trim() ?: ""
                )
            }
        }
        val safeSubjects = defaultSubjects() + subjects
        val safeReminders = reminders.mapIndexed { index, r ->
            r.copy(
                id = r.id.ifBlank { "rem_${index}_${System.currentTimeMillis()}" },
                title = r.title.ifBlank { if (safeLang == "en") "Reminder" else "Нагадування" }.take(100),
                emoji = r.emoji.ifBlank { "🔔" }.take(16),
                time = if (TIME_REGEX.matches(r.time)) r.time else "08:00",
                days = r.days.distinct().filter { it in 0L..6L }
            )
        }
        return copy(
            lang = safeLang,
            theme = safeTheme,
            bells = safeBells,
            subjects = safeSubjects,
            week = safeWeek,
            reminders = safeReminders
        )
    }

    companion object {
        val TIME_REGEX = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")

        fun defaultBells(): List<BellPeriod> = listOf(
            BellPeriod("08:15", "09:00"),
            BellPeriod("09:10", "09:55"),
            BellPeriod("10:10", "10:55"),
            BellPeriod("11:10", "11:55"),
            BellPeriod("12:10", "12:55"),
            BellPeriod("13:10", "13:55"),
            BellPeriod("14:05", "14:50")
        )

        fun defaultSubjects(): Map<String, String> = linkedMapOf(
            "Укр. літ." to "📖",
            "Укр. мова" to "✏️",
            "Історія України" to "🏰",
            "Всесвітня історія" to "🌍",
            "Фізика" to "⚛️",
            "Зарубіжна літ." to "📚",
            "Англ. мова" to "🇬🇧",
            "Франц. мова" to "🇫🇷",
            "Алгебра" to "➗",
            "Геометрія" to "📐",
            "Географія" to "🧭",
            "ЗБД" to "🛡️",
            "Інформатика" to "💻",
            "Хімія" to "🧪",
            "Біологія" to "🌿",
            "Фізкультура" to "🏃",
            "Технології" to "🛠️",
            "Мистецтво" to "🎵"
        )

        fun defaultWeek(): List<List<LessonSlot>> {
            val raw = listOf(
                listOf(
                    "Укр. літ." to "фізики",
                    "Укр. мова" to "?",
                    "Історія України" to "історії",
                    "Всесвітня історія" to "історії",
                    "Фізика" to "фізики",
                    "Фізика" to "фізики",
                    "Зарубіжна літ." to "заруб."
                ),
                listOf(
                    "Англ. мова" to "технол.",
                    "Англ. мова" to "технол.",
                    "Алгебра" to "матем.",
                    "Географія" to "геогр.",
                    "Географія" to "геогр.",
                    "ЗБД" to "технол.",
                    "Інформатика" to "інформ. 5"
                ),
                listOf(
                    "Укр. літ." to "історії",
                    "Укр. мова" to "історії",
                    "Хімія" to "хімії",
                    "Біологія" to "хімії",
                    "Фізкультура" to "спортзал",
                    "Інформатика" to "інформ. 6",
                    "Технології" to "технол."
                ),
                listOf(
                    "Геометрія" to "фізики",
                    "Геометрія" to "фізики",
                    "Хімія" to "хімії",
                    "Біологія" to "хімії",
                    "Укр. мова" to "хімії",
                    "Мистецтво" to "заруб.",
                    "Англ. мова" to "хімії"
                ),
                listOf(
                    "Франц. мова" to "заруб.",
                    "Франц. мова" to "заруб.",
                    "Алгебра" to "матем.",
                    "Алгебра" to "матем.",
                    "Історія України" to "історії",
                    "Фізкультура" to "спортзал",
                    "Фізкультура" to "спортзал"
                )
            )
            return raw.mapIndexed { dayIdx, lessons ->
                lessons.mapIndexed { periodIdx, (subj, room) ->
                    LessonSlot(dayIdx, periodIdx, subj, room)
                }
            }
        }

        fun defaultReminders(userId: String = ""): List<ReminderItem> = listOf(
            ReminderItem(
                id = "bus-morning",
                userId = userId,
                title = "Приїжджає автобус",
                emoji = "🚌",
                time = "07:45",
                days = listOf(1L, 2L, 3L, 4L, 5L),
                enabled = true
            ),
            ReminderItem(
                id = "cafeteria-open",
                userId = userId,
                title = "Відкрилась шкільна їдальня",
                emoji = "🍽️",
                time = "09:55",
                days = listOf(1L, 2L, 3L, 4L, 5L),
                enabled = true
            )
        )

        val DEFAULT = BellioConfig()
    }
}
