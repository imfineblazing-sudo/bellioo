package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BellioRepository
import com.example.model.BellPeriod
import com.example.model.BellioConfig
import com.example.model.BellioSettingsDoc
import com.example.model.LessonSlot
import com.example.model.ReminderItem
import com.example.notifications.ReminderScheduler
import com.example.widget.BellioWidgetProvider
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class BellioTab {
    SCHEDULE,
    SETTINGS
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class BellioViewModel(
    private val repository: BellioRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private val _nowMs = MutableStateFlow(System.currentTimeMillis())
    val nowMs: StateFlow<Long> = _nowMs.asStateFlow()

    private val _activeTab = MutableStateFlow(BellioTab.SCHEDULE)
    val activeTab: StateFlow<BellioTab> = _activeTab.asStateFlow()

    private val _draftConfig = MutableStateFlow<BellioConfig?>(null)
    val draftConfig: StateFlow<BellioConfig?> = _draftConfig.asStateFlow()

    private val _hasUnsavedChanges = MutableStateFlow(false)
    val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _saveFeedback = MutableStateFlow<SaveFeedback?>(null)
    val saveFeedback: StateFlow<SaveFeedback?> = _saveFeedback.asStateFlow()

    private val retryTrigger = MutableStateFlow(0)

    private var latestSettingsCreatedAt: Timestamp? = null
    private var latestCloudReminders: List<ReminderItem> = emptyList()
    private var hasSeeded = false

    val configState: StateFlow<UiState<BellioConfig>> = retryTrigger.flatMapLatest {
        combine(
            repository.observeSettings(currentUserId),
            repository.observeReminders(currentUserId)
        ) { settingsDoc: BellioSettingsDoc?, reminders: List<ReminderItem> ->
            if (settingsDoc == null && !hasSeeded) {
                hasSeeded = true
                viewModelScope.launch {
                    repository.seedDefaultsIfMissing(currentUserId)
                }
            }
            latestSettingsCreatedAt = settingsDoc?.createdAt
            latestCloudReminders = reminders

            val domain = repository.toDomainConfig(settingsDoc, reminders)
            repository.updateLocalCache(domain)
            ReminderScheduler.syncReminders(appContext, domain)
            BellioWidgetProvider.updateAll(appContext)

            if (!_hasUnsavedChanges.value || _draftConfig.value == null) {
                _draftConfig.value = domain
            }
            UiState.Success(domain) as UiState<BellioConfig>
        }.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing Bellio config", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load schedule"))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    init {
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                _nowMs.value = System.currentTimeMillis()
            }
        }
    }

    fun selectTab(tab: BellioTab) {
        _activeTab.value = tab
    }

    fun retryLoad() {
        hasSeeded = false
        retryTrigger.value += 1
    }

    fun updateDraft(transform: (BellioConfig) -> BellioConfig) {
        val current = _draftConfig.value ?: (configState.value as? UiState.Success)?.data ?: BellioConfig.DEFAULT
        _draftConfig.value = transform(current)
        _hasUnsavedChanges.value = true
        _saveFeedback.value = null
    }

    fun setTheme(themeId: String) {
        updateDraft { it.copy(theme = themeId) }
    }

    fun setLanguage(langId: String) {
        updateDraft { it.copy(lang = langId) }
    }

    fun updateBell(index: Int, start: String? = null, end: String? = null) {
        updateDraft { cfg ->
            val updated = cfg.bells.toMutableList()
            val cur = updated.getOrNull(index) ?: return@updateDraft cfg
            updated[index] = BellPeriod(
                start = start ?: cur.start,
                end = end ?: cur.end
            )
            cfg.copy(bells = updated)
        }
    }

    fun addBellPeriod() {
        updateDraft { cfg ->
            if (cfg.bells.size >= 15) return@updateDraft cfg
            val lastEnd = cfg.bells.lastOrNull()?.end ?: "14:50"
            val parts = lastEnd.split(":")
            val endHour = (parts.getOrNull(0)?.toIntOrNull() ?: 14)
            val endMin = (parts.getOrNull(1)?.toIntOrNull() ?: 50)
            val startTotal = (endHour * 60 + endMin + 10).coerceAtMost(23 * 60)
            val finishTotal = (startTotal + 45).coerceAtMost(23 * 60 + 55)
            val newStart = String.format("%02d:%02d", startTotal / 60, startTotal % 60)
            val newEnd = String.format("%02d:%02d", finishTotal / 60, finishTotal % 60)
            val newBells = cfg.bells + BellPeriod(newStart, newEnd)
            val newWeek = cfg.week.mapIndexed { dIdx, slots ->
                slots + LessonSlot(dIdx, newBells.lastIndex, "", "")
            }
            cfg.copy(bells = newBells, week = newWeek)
        }
    }

    fun removeBellPeriod(index: Int) {
        updateDraft { cfg ->
            if (cfg.bells.size <= 1) return@updateDraft cfg
            val newBells = cfg.bells.filterIndexed { i, _ -> i != index }
            val newWeek = cfg.week.mapIndexed { dIdx, slots ->
                slots.filterIndexed { i, _ -> i != index }
                    .mapIndexed { newIdx, s -> s.copy(dayIndex = dIdx, periodIndex = newIdx) }
            }
            cfg.copy(bells = newBells, week = newWeek)
        }
    }

    fun updateLesson(dayIndex: Int, periodIndex: Int, subject: String? = null, room: String? = null, emoji: String? = null) {
        updateDraft { cfg ->
            val newWeek = cfg.week.mapIndexed { d, daySlots ->
                if (d != dayIndex) daySlots
                else daySlots.mapIndexed { p, slot ->
                    if (p != periodIndex) slot
                    else slot.copy(
                        subject = subject ?: slot.subject,
                        room = room ?: slot.room
                    )
                }
            }
            val finalSubject = subject ?: cfg.week.getOrNull(dayIndex)?.getOrNull(periodIndex)?.subject.orEmpty()
            val newSubjects = if (!emoji.isNullOrBlank() && finalSubject.isNotBlank()) {
                cfg.subjects + (finalSubject.trim() to emoji)
            } else {
                cfg.subjects
            }
            cfg.copy(week = newWeek, subjects = newSubjects)
        }
    }

    private fun updateRemindersDraft(transform: (BellioConfig) -> BellioConfig) {
        val current = _draftConfig.value ?: (configState.value as? UiState.Success)?.data ?: BellioConfig.DEFAULT
        val updated = transform(current)
        _draftConfig.value = updated
        _hasUnsavedChanges.value = true
        _saveFeedback.value = null
        val normalized = updated.normalized()
        ReminderScheduler.syncReminders(appContext, normalized)
        viewModelScope.launch {
            repository.updateLocalCache(normalized)
        }
    }

    fun addReminder(defaultTitle: String) {
        updateRemindersDraft { cfg ->
            val newRem = ReminderItem(
                id = "rem_${System.currentTimeMillis()}_${(100..999).random()}",
                userId = currentUserId,
                title = defaultTitle,
                emoji = "🔔",
                time = "12:00",
                days = listOf(1L, 2L, 3L, 4L, 5L),
                enabled = true
            )
            cfg.copy(reminders = cfg.reminders + newRem)
        }
    }

    fun updateReminder(reminderId: String, transform: (ReminderItem) -> ReminderItem) {
        updateRemindersDraft { cfg ->
            cfg.copy(reminders = cfg.reminders.map { if (it.id == reminderId) transform(it) else it })
        }
    }

    fun toggleReminderDay(reminderId: String, dow: Int) {
        updateReminder(reminderId) { rem ->
            val target = dow.toLong()
            val updatedDays = if (target in rem.days) {
                rem.days - target
            } else {
                (rem.days + target).sorted()
            }
            rem.copy(days = updatedDays)
        }
    }

    fun deleteReminder(reminderId: String) {
        updateRemindersDraft { cfg ->
            cfg.copy(reminders = cfg.reminders.filterNot { it.id == reminderId })
        }
    }

    fun saveDraft() {
        val draft = _draftConfig.value ?: return
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            _saveFeedback.value = null
            val result = repository.saveFullConfig(
                userId = currentUserId,
                config = draft,
                settingsCreatedAt = latestSettingsCreatedAt,
                previousReminders = latestCloudReminders
            )
            _isSaving.value = false
            if (result.isSuccess) {
                val normalized = draft.normalized()
                _draftConfig.value = normalized
                _hasUnsavedChanges.value = false
                ReminderScheduler.syncReminders(appContext, normalized)
                BellioWidgetProvider.updateAll(appContext)
                _saveFeedback.value = SaveFeedback.Success
            } else {
                _saveFeedback.value = SaveFeedback.Error(
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to save"
                )
            }
        }
    }

    fun clearFeedback() {
        _saveFeedback.value = null
    }

    sealed interface SaveFeedback {
        data object Success : SaveFeedback
        data class Error(val message: String) : SaveFeedback
    }

    private companion object {
        const val TAG = "BellioVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
