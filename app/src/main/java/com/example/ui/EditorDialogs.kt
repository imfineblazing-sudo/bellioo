package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalBellioPalette

fun showBellioTimePicker(
    context: Context,
    currentHm: String,
    onPicked: (String) -> Unit
) {
    val parts = currentHm.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
    val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    TimePickerDialog(
        context,
        { _, h, m ->
            onPicked(String.format("%02d:%02d", h, m))
        },
        hour,
        minute,
        true
    ).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BellioTimePickerDialog(
    initialTime: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val palette = LocalBellioPalette.current
    val parts = initialTime.split(":")
    val initHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
    val initMin = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val state = rememberTimePickerState(
        initialHour = initHour,
        initialMinute = initMin,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.panel,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = {
            Text(text = initialTime, fontWeight = FontWeight.Bold)
        },
        text = {
            TimePicker(
                state = state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = palette.bg,
                    selectorColor = palette.accent,
                    containerColor = palette.panel,
                    clockDialSelectedContentColor = Color(0xFF0D0C0B),
                    clockDialUnselectedContentColor = Color.White,
                    timeSelectorSelectedContainerColor = palette.accent.copy(alpha = 0.25f),
                    timeSelectorUnselectedContainerColor = palette.bg,
                    timeSelectorSelectedContentColor = palette.accent,
                    timeSelectorUnselectedContentColor = Color.White
                )
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val formatted = String.format("%02d:%02d", state.hour, state.minute)
                onConfirm(formatted)
            }) {
                Text("OK", color = palette.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.muted)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubjectPickerDialog(
    subjects: Map<String, String>,
    currentSubject: String,
    currentRoom: String,
    subjectHint: String,
    roomHint: String,
    onDismiss: () -> Unit,
    onConfirm: (subject: String, emoji: String, room: String) -> Unit
) {
    val palette = LocalBellioPalette.current
    var subjectText by remember { mutableStateOf(currentSubject) }
    var emojiText by remember { mutableStateOf(subjects[currentSubject] ?: "📘") }
    var roomText by remember { mutableStateOf(currentRoom) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.panel,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text(subjectHint, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = emojiText,
                        onValueChange = { emojiText = it.take(8) },
                        singleLine = true,
                        modifier = Modifier.size(width = 64.dp, height = 56.dp)
                    )
                    OutlinedTextField(
                        value = subjectText,
                        onValueChange = {
                            subjectText = it
                            subjects[it]?.let { mapped -> emojiText = mapped }
                        },
                        label = { Text(subjectHint) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = roomText,
                    onValueChange = { roomText = it },
                    label = { Text(roomHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(4.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    subjects.forEach { (name, emoji) ->
                        val selected = subjectText == name
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) palette.accent.copy(alpha = 0.24f) else palette.bg,
                            border = BorderStroke(
                                1.dp,
                                if (selected) palette.accent else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    subjectText = name
                                    emojiText = emoji
                                }
                        ) {
                            Text(
                                text = "$emoji $name",
                                fontSize = 12.sp,
                                color = if (selected) palette.accent else Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(subjectText, emojiText.ifBlank { "📘" }, roomText)
            }) {
                Text("OK", color = palette.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.muted)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmojiPickerDialog(
    title: String,
    currentEmoji: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val palette = LocalBellioPalette.current
    val presets = listOf(
        "🔔", "🚌", "🍽️", "📚", "⚛️", "💻", "🏃", "🧪",
        "🌿", "🎨", "🎵", "⚽", "🇬🇧", "🇫🇷", "📐", "⏰", "🍊", "🌲"
    )
    var custom by remember { mutableStateOf(currentEmoji) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.panel,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it.take(8) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (custom == emoji) palette.accent.copy(alpha = 0.25f)
                                    else palette.bg
                                )
                                .clickable { onSelect(emoji) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelect(custom.ifBlank { "🔔" }) }) {
                Text("OK", color = palette.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.muted)
            }
        }
    )
}
