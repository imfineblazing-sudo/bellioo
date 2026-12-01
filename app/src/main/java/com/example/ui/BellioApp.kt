package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.AuthHelper
import com.example.auth.AuthScreen
import com.example.data.BellioRepository
import com.example.data.LocalConfigCache
import com.example.model.BellioConfig
import com.example.model.BellioI18n
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.BellioTheme
import com.example.ui.theme.LocalBellioPalette
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun BellioApp(auth: FirebaseAuth = Firebase.auth) {
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        BellioTheme(themeId = "orange") {
            AuthScreen(
                onAuthSuccess = { currentUser = auth.currentUser }
            )
        }
    } else {
        key(user.uid) {
            AuthenticatedBellioShell(user = user)
        }
    }
}

@Composable
private fun AuthenticatedBellioShell(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: BellioViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val cache = LocalConfigCache(app.applicationContext)
                BellioViewModel(
                    repository = BellioRepository(db = db, cache = cache),
                    currentUserId = user.uid,
                    appContext = app.applicationContext
                )
            }
        }
    )

    val uiState by vm.configState.collectAsStateWithLifecycle()
    val draftConfig by vm.draftConfig.collectAsStateWithLifecycle()
    val activeTab by vm.activeTab.collectAsStateWithLifecycle()
    val isSaving by vm.isSaving.collectAsStateWithLifecycle()
    val saveFeedback by vm.saveFeedback.collectAsStateWithLifecycle()
    val nowMs by vm.nowMs.collectAsStateWithLifecycle()

    val effectiveConfig = draftConfig
        ?: (uiState as? UiState.Success)?.data
        ?: BellioConfig.DEFAULT

    var showWidgetSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    var askedNotifPermission by remember { mutableStateOf(false) }
    val notifPromptLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ReminderScheduler.syncReminders(context, effectiveConfig)
        }
    }

    LaunchedEffect(uiState) {
        if (uiState is UiState.Success &&
            !askedNotifPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            effectiveConfig.reminders.any { it.enabled } &&
            !ReminderScheduler.hasNotificationPermission(context)
        ) {
            askedNotifPermission = true
            notifPromptLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(saveFeedback) {
        when (val fb = saveFeedback) {
            BellioViewModel.SaveFeedback.Success -> {
                snackbarHostState.showSnackbar(BellioI18n.of(effectiveConfig.lang).ui.savedMsg)
                vm.clearFeedback()
            }
            is BellioViewModel.SaveFeedback.Error -> {
                snackbarHostState.showSnackbar(fb.message)
                vm.clearFeedback()
            }
            null -> Unit
        }
    }

    if (activeTab == BellioTab.SETTINGS) {
        BackHandler {
            vm.selectTab(BellioTab.SCHEDULE)
        }
    }

    BellioTheme(themeId = effectiveConfig.theme) {
        val palette = LocalBellioPalette.current
        val dict = BellioI18n.of(effectiveConfig.lang)

        Scaffold(
            containerColor = palette.bg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                BellioHeader(
                    themeEmoji = palette.emoji,
                    tabScheduleLabel = dict.ui.tabSchedule,
                    tabSettingsLabel = dict.ui.tabSettings,
                    activeTab = activeTab,
                    onSelectTab = vm::selectTab
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.bg)
                    .padding(innerPadding)
            ) {
                when (val state = uiState) {
                    UiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = palette.accent)
                        }
                    }

                    is UiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = state.message,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = vm::retryLoad,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accent,
                                    contentColor = Color(0xFF0D0C0B)
                                )
                            ) {
                                Text("Retry", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    is UiState.Success -> {
                        when (activeTab) {
                            BellioTab.SCHEDULE -> {
                                ScheduleScreen(
                                    config = effectiveConfig,
                                    dict = dict,
                                    nowMs = nowMs,
                                    onOpenSettings = { vm.selectTab(BellioTab.SETTINGS) },
                                    onOpenWidgetPreview = { showWidgetSheet = true }
                                )
                            }
                            BellioTab.SETTINGS -> {
                                SettingsScreen(
                                    config = effectiveConfig,
                                    dict = dict,
                                    userEmail = user.email,
                                    isSaving = isSaving,
                                    saveFeedback = saveFeedback,
                                    onSetTheme = vm::setTheme,
                                    onSetLanguage = vm::setLanguage,
                                    onUpdateBell = vm::updateBell,
                                    onAddBellPeriod = vm::addBellPeriod,
                                    onRemoveBellPeriod = vm::removeBellPeriod,
                                    onUpdateLesson = vm::updateLesson,
                                    onAddReminder = vm::addReminder,
                                    onUpdateReminder = vm::updateReminder,
                                    onToggleReminderDay = vm::toggleReminderDay,
                                    onDeleteReminder = vm::deleteReminder,
                                    onSaveAll = vm::saveDraft,
                                    onShowMessage = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    onSignOut = {
                                        AuthHelper.signOut(
                                            credentialManager = credentialManager,
                                            scope = scope
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showWidgetSheet) {
            WidgetPreviewSheet(
                config = effectiveConfig,
                dict = dict,
                nowMs = nowMs,
                onDismiss = { showWidgetSheet = false },
                onPinResult = { msg ->
                    showWidgetSheet = false
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            )
        }
    }
}

@Composable
private fun BellioHeader(
    themeEmoji: String,
    tabScheduleLabel: String,
    tabSettingsLabel: String,
    activeTab: BellioTab,
    onSelectTab: (BellioTab) -> Unit
) {
    val palette = LocalBellioPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = buildAnnotatedString {
                    append("bellio")
                    withStyle(SpanStyle(color = palette.accent)) {
                        append(".")
                    }
                    append(" $themeEmoji")
                },
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                maxLines = 1
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeaderTabPill(
                    label = tabScheduleLabel,
                    selected = activeTab == BellioTab.SCHEDULE,
                    onClick = { onSelectTab(BellioTab.SCHEDULE) },
                    testTag = "tab_schedule"
                )
                HeaderTabPill(
                    label = tabSettingsLabel,
                    selected = activeTab == BellioTab.SETTINGS,
                    onClick = { onSelectTab(BellioTab.SETTINGS) },
                    testTag = "tab_settings"
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.07f))
        )
    }
}

@Composable
private fun HeaderTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalBellioPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.accent.copy(alpha = 0.22f) else palette.panel,
        border = BorderStroke(
            1.dp,
            if (selected) palette.accent else Color.White.copy(alpha = 0.12f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) palette.accent else palette.muted,
                maxLines = 1
            )
        }
    }
}
