package com.example.ui.theme

import androidx.compose.ui.graphics.Color

data class BellioPalette(
    val id: String,
    val emoji: String,
    val accent: Color,
    val amber: Color,
    val peach: Color,
    val bg: Color,
    val panel: Color,
    val muted: Color,
    val widgetBgTop: Color,
    val widgetBgMid: Color,
    val widgetBgBottom: Color,
    val cardStart: Color,
    val cardMid: Color,
    val cardEnd: Color,
    val currentCardStart: Color,
    val currentCardMid: Color,
    val barStart: Color,
    val barEnd: Color,
    val countdown: Color,
    val signature: Color,
    val doneEmoji: String
)

val OrangePalette = BellioPalette(
    id = "orange",
    emoji = "🍊",
    accent = Color(0xFFFF9F43),
    amber = Color(0xFFFFC078),
    peach = Color(0xFFFFD0A0),
    bg = Color(0xFF0D0C0B),
    panel = Color(0xFF1B1713),
    muted = Color(0xFFA69A8D),
    widgetBgTop = Color(0xFF302014),
    widgetBgMid = Color(0xFF17110D),
    widgetBgBottom = Color(0xFF0B0B0D),
    cardStart = Color(0xFF292019),
    cardMid = Color(0xFF17120F),
    cardEnd = Color(0xFF100E0C),
    currentCardStart = Color(0xFF382519),
    currentCardMid = Color(0xFF1C1510),
    barStart = Color(0xFFFF922B),
    barEnd = Color(0xFFFFD0A0),
    countdown = Color(0xFFFFB66D),
    signature = Color(0xFFBBA18A),
    doneEmoji = "🍊"
)

val ForestPalette = BellioPalette(
    id = "forest",
    emoji = "🌲",
    accent = Color(0xFF6F9B7A),
    amber = Color(0xFFDCE5DE),
    peach = Color(0xFFAABBB1),
    bg = Color(0xFF0B1511),
    panel = Color(0xFF14231B),
    muted = Color(0xFFAABBB1),
    widgetBgTop = Color(0xFF1A3325),
    widgetBgMid = Color(0xFF102018),
    widgetBgBottom = Color(0xFF080F0C),
    cardStart = Color(0xFF1B3025),
    cardMid = Color(0xFF122219),
    cardEnd = Color(0xFF0B1511),
    currentCardStart = Color(0xFF254332),
    currentCardMid = Color(0xFF14271C),
    barStart = Color(0xFF6F9B7A),
    barEnd = Color(0xFFDCE5DE),
    countdown = Color(0xFFDCE5DE),
    signature = Color(0xFFDCE5DE),
    doneEmoji = "🌲"
)

val DangerColor = Color(0xFFFF7675)
