package com.example.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.BellioConfig
import com.example.model.BellioDict
import com.example.model.ReminderItem
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.DangerColor
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBellioPalette

@Composable
fun SettingsScreen(
    config: BellioConfig,
    dict: BellioDict,
    userEmail: String?,
    isSaving: Boolean,
    saveFeedback: BellioViewModel.SaveFeedback?,
    onSetTheme: (String) -> Unit,
    onSetLanguage: (String) -> Unit,
    onUpdateBell: (Int, String?, String?) -> Unit,
    onAddBellPeriod: () -> Unit,
    onRemoveBellPeriod: (Int) -> Unit,
    onUpdateLesson: (Int, Int, String?, String?, String?) -> Unit,
    onAddReminder: (String) -> Unit,
    onUpdateReminder: (String, (ReminderItem) -> ReminderItem) -> Unit,
    onToggleReminderDay: (String, Int) -> Unit,
    onDeleteReminder: (String) -> Unit,
    onSaveAll: () -> Unit,
    onShowMessage: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val palette = LocalBellioPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val u = dict.ui

    var selectedDay by remember { mutableIntStateOf(0) }
    var emojiDialogTarget by remember { mutableStateOf<EmojiTarget?>(null) }
    var timeDialogTarget by remember { mutableStateOf<TimeTarget?>(null) }

    var hasNotifPermission by remember {
        mutableStateOf(ReminderScheduler.hasNotificationPermission(context))
    }
    var hasExactAlarmPermission by remember {
        mutableStateOf(ReminderScheduler.canScheduleExactAlarms(context))
    }
    var sendTestAfterGrant by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) {
            ReminderScheduler.syncReminders(context, config)
            if (sendTestAfterGrant) {
                sendTestAfterGrant = false
                if (ReminderScheduler.postTestNotification(context, config.lang)) {
                    onShowMessage(u.testNotifSent)
                }
            }
        } else {
            sendTestAfterGrant = false
        }
    }

    DisposableEffect(lifecycleOwner, config) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = ReminderScheduler.hasNotificationPermission(context)
                hasExactAlarmPermission = ReminderScheduler.canScheduleExactAlarms(context)
                ReminderScheduler.syncReminders(context, config)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Notification permission banner for Android 13+
            if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent.copy(alpha = 0.14f))
                        .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = palette.accent
                    )
                    Text(
                        text = u.notifPermissionPrompt,
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        modifier = Modifier.testTag("allow_notifications_button")
                    ) {
                        Text(u.notifPermissionBtn, color = palette.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 1. Theme & Language
            SectionTitle(u.secThemeLang)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SelectorButton(
                    label = "🍊 ${u.themeOrangeName}",
                    selected = config.theme == "orange",
                    onClick = { onSetTheme("orange") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("theme_orange_button")
                )
                SelectorButton(
                    label = "🌲 ${u.themeForestName}",
                    selected = config.theme == "forest",
                    onClick = { onSetTheme("forest") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("theme_forest_button")
                )
            }

            Text(
                text = u.langLabel,
                color = palette.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SelectorButton(
                    label = "🇺🇦 Українська",
                    selected = config.lang == "uk",
                    onClick = { onSetLanguage("uk") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lang_uk_button")
                )
                SelectorButton(
                    label = "🇬🇧 English",
                    selected = config.lang == "en",
                    onClick = { onSetLanguage("en") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lang_en_button")
                )
            }

            // 2. Bell Schedule
            SectionTitle(u.secBells)
            config.bells.forEachIndexed { idx, bell ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${idx + 1}",
                        color = palette.accent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        modifier = Modifier.width(24.dp)
                    )
                    TimeChipButton(
                        time = bell.start,
                        onClick = {
                            timeDialogTarget = TimeTarget.BellStart(idx, bell.start)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Text("—", color = palette.muted, fontWeight = FontWeight.Bold)
                    TimeChipButton(
                        time = bell.end,
                        onClick = {
                            timeDialogTarget = TimeTarget.BellEnd(idx, bell.end)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (config.bells.size > 1) {
                        IconButton(
                            onClick = { onRemoveBellPeriod(idx) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = u.deleteLabel,
                                tint = DangerColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            if (config.bells.size < 15) {
                DashedAddButton(
                    label = u.addPeriodBtn,
                    onClick = onAddBellPeriod,
                    modifier = Modifier.testTag("add_bell_period_button")
                )
            }

            // 3. Classes by Day
            SectionTitle(u.secLessons)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                u.weekDaysShort.forEachIndexed { idx, dayLabel ->
                    val active = selectedDay == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) palette.accent else palette.panel)
                            .border(
                                1.dp,
                                if (active) palette.accent else Color.White.copy(alpha = 0.1f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedDay = idx }
                            .testTag("settings_day_pill_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = dayLabel,
                            color = if (active) Color(0xFF0D0C0B) else palette.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val daySlots = config.week.getOrNull(selectedDay) ?: emptyList()
            config.bells.indices.forEach { periodIdx ->
                val slot = daySlots.getOrNull(periodIdx)
                val subjectName = slot?.subject.orEmpty()
                val roomName = slot?.room.orEmpty()
                val currentEmoji = config.subjects[subjectName] ?: "📘"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${periodIdx + 1}",
                        color = palette.accent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        modifier = Modifier.width(20.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.panel)
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                            .clickable {
                                emojiDialogTarget = EmojiTarget.SubjectEmoji(selectedDay, periodIdx, currentEmoji)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = currentEmoji, fontSize = 20.sp)
                    }
                    BellioTextField(
                        value = subjectName,
                        onValueChange = { onUpdateLesson(selectedDay, periodIdx, it, null, null) },
                        placeholder = u.subjPh,
                        modifier = Modifier.weight(1.35f)
                    )
                    BellioTextField(
                        value = roomName,
                        onValueChange = { onUpdateLesson(selectedDay, periodIdx, null, it, null) },
                        placeholder = u.roomPh,
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }

            // 4. Reminders
            SectionTitle(u.secReminders)
            if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent.copy(alpha = 0.14f))
                        .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = palette.accent
                    )
                    Text(
                        text = u.notifPermissionPrompt,
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    ) {
                        Text(u.notifPermissionBtn, color = palette.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (!hasExactAlarmPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.panel)
                        .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = palette.accent
                    )
                    Text(
                        text = u.exactAlarmPrompt,
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier.testTag("allow_exact_alarm_button")
                    ) {
                        Text(u.exactAlarmBtn, color = palette.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (config.reminders.isEmpty()) {
                Text(
                    text = u.noReminders,
                    color = palette.muted,
                    fontSize = 12.sp
                )
            } else {
                config.reminders.forEach { rem ->
                    ReminderEditorCard(
                        reminder = rem,
                        dict = dict,
                        onPickEmoji = {
                            emojiDialogTarget = EmojiTarget.ReminderEmoji(rem.id, rem.emoji)
                        },
                        onTitleChange = { title ->
                            onUpdateReminder(rem.id) { it.copy(title = title) }
                        },
                        onPickTime = {
                            timeDialogTarget = TimeTarget.ReminderTime(rem.id, rem.time)
                        },
                        onToggleDay = { dow -> onToggleReminderDay(rem.id, dow) },
                        onToggleEnabled = {
                            val nextEnabled = !rem.enabled
                            if (nextEnabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            onUpdateReminder(rem.id) { it.copy(enabled = nextEnabled) }
                        },
                        onDelete = { onDeleteReminder(rem.id) }
                    )
                }
            }

            DashedAddButton(
                label = u.addReminder,
                onClick = {
                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    onAddReminder(u.defaultRemTitle)
                },
                modifier = Modifier.testTag("add_reminder_button")
            )

            OutlinedButton(
                onClick = {
                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        sendTestAfterGrant = true
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else if (ReminderScheduler.postTestNotification(context, config.lang)) {
                        onShowMessage(u.testNotifSent)
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("test_notification_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = u.testNotifBtn,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onSaveAll,
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = Color(0xFF0D0C0B)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_settings_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color(0xFF0D0C0B),
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Text(
                        text = u.saveBtn,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            when (saveFeedback) {
                BellioViewModel.SaveFeedback.Success -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, palette.accent, RoundedCornerShape(12.dp))
                            .background(palette.accent.copy(alpha = 0.12f))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "✓ ${u.savedMsg}",
                            color = palette.countdown,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                is BellioViewModel.SaveFeedback.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, DangerColor, RoundedCornerShape(12.dp))
                            .background(DangerColor.copy(alpha = 0.12f))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "${u.errMsg} ${saveFeedback.message}",
                            color = DangerColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                null -> Unit
            }

            // 5. Account & Cloud Sync
            SectionTitle(u.accountSection)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.panel)
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = userEmail ?: u.cloudSyncedBadge,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = u.cloudSyncedBadge,
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(u.signOutBtn, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    val target = emojiDialogTarget
    if (target != null) {
        EmojiPickerDialog(
            title = u.pickEmojiTitle,
            currentEmoji = when (target) {
                is EmojiTarget.SubjectEmoji -> target.current
                is EmojiTarget.ReminderEmoji -> target.current
            },
            onSelect = { emoji: String ->
                when (target) {
                    is EmojiTarget.SubjectEmoji ->
                        onUpdateLesson(target.dayIdx, target.periodIdx, null, null, emoji)
                    is EmojiTarget.ReminderEmoji ->
                        onUpdateReminder(target.reminderId) { it.copy(emoji = emoji) }
                }
                emojiDialogTarget = null
            },
            onDismiss = { emojiDialogTarget = null }
        )
    }

    val activeTimeTarget = timeDialogTarget
    if (activeTimeTarget != null) {
        BellioTimePickerDialog(
            initialTime = activeTimeTarget.currentTime,
            onDismiss = { timeDialogTarget = null },
            onConfirm = { picked ->
                when (activeTimeTarget) {
                    is TimeTarget.BellStart -> onUpdateBell(activeTimeTarget.periodIdx, picked, null)
                    is TimeTarget.BellEnd -> onUpdateBell(activeTimeTarget.periodIdx, null, picked)
                    is TimeTarget.ReminderTime -> onUpdateReminder(activeTimeTarget.reminderId) { it.copy(time = picked) }
                }
                timeDialogTarget = null
            }
        )
    }
}

private sealed interface EmojiTarget {
    data class SubjectEmoji(val dayIdx: Int, val periodIdx: Int, val current: String) : EmojiTarget
    data class ReminderEmoji(val reminderId: String, val current: String) : EmojiTarget
}

private sealed interface TimeTarget {
    val currentTime: String
    data class BellStart(val periodIdx: Int, override val currentTime: String) : TimeTarget
    data class BellEnd(val periodIdx: Int, override val currentTime: String) : TimeTarget
    data class ReminderTime(val reminderId: String, override val currentTime: String) : TimeTarget
}

@Composable
private fun SectionTitle(title: String) {
    val palette = LocalBellioPalette.current
    Text(
        text = title.uppercase(),
        color = palette.accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.1.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun SelectorButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBellioPalette.current
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.panel)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) palette.accent else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) palette.accent else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun TimeChipButton(
    time: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBellioPalette.current
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.panel)
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = time,
            fontFamily = JetBrainsMonoFamily,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun BellioTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalBellioPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        placeholder = {
            Text(text = placeholder, color = palette.muted.copy(alpha = 0.65f), fontSize = 13.sp)
        },
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedContainerColor = palette.panel,
            unfocusedContainerColor = palette.panel,
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
            cursorColor = palette.accent
        ),
        modifier = modifier
    )
}

@Composable
private fun DashedAddButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBellioPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Text(text = label, color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun ReminderEditorCard(
    reminder: ReminderItem,
    dict: BellioDict,
    onPickEmoji: () -> Unit,
    onTitleChange: (String) -> Unit,
    onPickTime: () -> Unit,
    onToggleDay: (Int) -> Unit,
    onToggleEnabled: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalBellioPalette.current
    val u = dict.ui

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.panel)
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bg)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onPickEmoji),
                contentAlignment = Alignment.Center
            ) {
                Text(text = reminder.emoji, fontSize = 20.sp)
            }
            BellioTextField(
                value = reminder.title,
                onValueChange = onTitleChange,
                placeholder = u.remTitlePh,
                modifier = Modifier.weight(1f)
            )
            TimeChipButton(
                time = reminder.time,
                onClick = onPickTime,
                modifier = Modifier.width(86.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            u.dow.forEach { dow ->
                val on = dow.dayOfWeek.toLong() in reminder.days
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (on) palette.accent.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.22f)
                        )
                        .border(
                            1.dp,
                            if (on) palette.accent else Color.White.copy(alpha = 0.09f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onToggleDay(dow.dayOfWeek) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = dow.label,
                        color = if (on) palette.accent else palette.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Box(
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.25f))
                    .border(
                        1.dp,
                        if (reminder.enabled) palette.accent else Color.White.copy(alpha = 0.12f),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(onClick = onToggleEnabled)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (reminder.enabled) u.on else u.off,
                    color = if (reminder.enabled) palette.accent else palette.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.25f))
                    .border(1.dp, DangerColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = u.deleteLabel,
                    tint = DangerColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
