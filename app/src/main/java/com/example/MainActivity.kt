package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.StudyPlanRepository
import com.example.data.StudySubject
import com.example.data.UiState
import com.example.ui.AppDestination
import com.example.ui.BUILT_IN_CALCULUS_SUBJECT
import com.example.ui.StudyPlanViewModel
import com.example.ui.StudyStats
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.components.AddSubjectSheet
import com.example.ui.components.CalculusTopBar
import com.example.ui.components.DeleteSubjectDialog
import com.example.ui.components.ResetProgressDialog
import com.example.ui.components.SubjectSwitcherSheet
import com.example.ui.components.TimerBottomSheet
import com.example.ui.components.TopicNoteBottomSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ErrorLogScreen
import com.example.ui.screens.MindMapScreen
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentRed
import com.example.ui.theme.BgCard
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CalculusPlanTheme
import com.example.ui.theme.TextMain
import com.example.ui.theme.TextMuted
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            CalculusPlanTheme {
                CalculusPlanRoot()
            }
        }
    }
}

@Composable
private fun CalculusPlanRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedStudyApp(
                currentUserId = user.uid,
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun AuthenticatedStudyApp(
    currentUserId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudyPlanViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val db = FirebaseFirestore.getInstance(
                    context.applicationContext.getString(R.string.firestore_database_id)
                )
                StudyPlanViewModel(StudyPlanRepository(db))
            }
        }
    )

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val subjects by viewModel.subjects.collectAsStateWithLifecycle()
    val activeSubjectId by viewModel.activeSubjectId.collectAsStateWithLifecycle()
    val subjectCreationState by viewModel.subjectCreationState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val statusFilter by viewModel.statusFilter.collectAsStateWithLifecycle()
    val tagFilter by viewModel.tagFilter.collectAsStateWithLifecycle()
    val collapsedSections by viewModel.collapsedSections.collectAsStateWithLifecycle()
    val mmCollapsedSections by viewModel.mmCollapsedSections.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val activeNote by viewModel.activeNote.collectAsStateWithLifecycle()

    val activeSubject = remember(subjects, activeSubjectId) {
        subjects.firstOrNull { it.id == activeSubjectId } ?: BUILT_IN_CALCULUS_SUBJECT
    }

    var currentTab by remember { mutableStateOf(AppDestination.DASHBOARD) }
    var showTimerSheet by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showSubjectSwitcher by remember { mutableStateOf(false) }
    var showAddSubject by remember { mutableStateOf(false) }
    var pendingDeleteSubject by remember { mutableStateOf<StudySubject?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission SAF JSON export launcher
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val json = viewModel.buildExportJson()
            if (json != null) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    }
                    viewModel.emitToast("Exported JSON backup")
                } catch (_: Exception) {
                    viewModel.emitToast("Failed to save JSON file")
                }
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BackHandler(enabled = currentTab != AppDestination.DASHBOARD) {
        currentTab = AppDestination.DASHBOARD
    }

    val stats = (dashboardState as? UiState.Success)?.data?.stats ?: StudyStats()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            containerColor = BgPrimary,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { snackData ->
                    Snackbar(
                        snackbarData = snackData,
                        containerColor = BgCard,
                        contentColor = TextMain
                    )
                }
            },
            topBar = {
                CalculusTopBar(
                    activeSubjectName = activeSubject.name,
                    activeSubjectSubtitle = activeSubject.subtitle,
                    activeSubjectAccent = activeSubject.accentColor,
                    stats = stats,
                    timerState = timerState,
                    userEmail = userEmail,
                    onOpenSubjectSwitcher = { showSubjectSwitcher = true },
                    onAddSubject = {
                        viewModel.clearSubjectCreationError()
                        showAddSubject = true
                    },
                    onOpenTimer = { showTimerSheet = true },
                    onExportJson = {
                        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        val slug = activeSubject.name
                            .lowercase(Locale.US)
                            .replace(Regex("[^a-z0-9]+"), "-")
                            .trim('-')
                            .ifBlank { "study" }
                        exportLauncher.launch("$slug-plan-$stamp.json")
                    },
                    onResetProgress = { showResetDialog = true },
                    onSignOut = {
                        signOut(credentialManager = credentialManager, scope = scope)
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = BgSecondary,
                        contentColor = TextMain,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    DestinationIcon(
                                        dest = dest,
                                        selected = selected,
                                        openErrorCount = stats.openErrorCount
                                    )
                                },
                                label = {
                                    Text(
                                        text = destinationLabel(dest),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AccentBlue,
                                    selectedTextColor = AccentBlue,
                                    indicatorColor = AccentBlue.copy(alpha = 0.16f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("tab_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = BgSecondary,
                        contentColor = TextMain,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .background(BorderSlate.copy(alpha = 0.3f))
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        AppDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    DestinationIcon(
                                        dest = dest,
                                        selected = selected,
                                        openErrorCount = stats.openErrorCount
                                    )
                                },
                                label = {
                                    Text(
                                        text = destinationLabel(dest),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AccentBlue,
                                    selectedTextColor = AccentBlue,
                                    indicatorColor = AccentBlue.copy(alpha = 0.16f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (val state = dashboardState) {
                        is UiState.Loading -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(
                                    color = AccentBlue,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Syncing your study plan…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                        }

                        is UiState.Error -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Unable to load study plan",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AccentRed
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        is UiState.Success -> {
                            when (currentTab) {
                                AppDestination.DASHBOARD -> DashboardScreen(
                                    data = state.data,
                                    searchQuery = searchQuery,
                                    statusFilter = statusFilter,
                                    tagFilter = tagFilter,
                                    collapsedSections = collapsedSections,
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onStatusFilterChange = viewModel::updateStatusFilter,
                                    onTagFilterChange = viewModel::updateTagFilter,
                                    onToggleSection = viewModel::toggleSectionCollapsed,
                                    onExpandAll = viewModel::expandAllSections,
                                    onToggleTopic = viewModel::toggleTopicCompleted,
                                    onCycleConfidence = viewModel::cycleTopicConfidence,
                                    onOpenNote = viewModel::openNoteModal,
                                    onAddCustomTopic = viewModel::addCustomTopic,
                                    onDeleteCustomTopic = viewModel::deleteCustomTopic,
                                    onOpenErrorLogTab = { currentTab = AppDestination.ERROR_LOG }
                                )

                                AppDestination.MIND_MAP -> MindMapScreen(
                                    data = state.data,
                                    collapsedBranches = mmCollapsedSections,
                                    onToggleBranch = viewModel::toggleMindMapBranch,
                                    onToggleAllBranches = viewModel::toggleAllMindMapBranches,
                                    onToggleTopic = viewModel::toggleTopicCompleted,
                                    onOpenNote = viewModel::openNoteModal
                                )

                                AppDestination.ERROR_LOG -> ErrorLogScreen(
                                    subjectKey = state.data.subject.id,
                                    chapters = state.data.errorChapters,
                                    errorLogs = state.data.errorLogs,
                                    onAddErrorLog = viewModel::addErrorLog,
                                    onToggleResolved = viewModel::toggleErrorResolved,
                                    onDeleteErrorLog = viewModel::deleteErrorLog
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTimerSheet) {
        TimerBottomSheet(
            timerState = timerState,
            onDismiss = { showTimerSheet = false },
            onToggle = viewModel::toggleTimer,
            onReset = viewModel::resetTimer,
            onSelectPreset = viewModel::selectTimerPreset
        )
    }

    activeNote?.let { target ->
        TopicNoteBottomSheet(
            target = target,
            onDismiss = viewModel::closeNoteModal,
            onSave = viewModel::saveTopicNote
        )
    }

    if (showResetDialog) {
        ResetProgressDialog(
            onDismiss = { showResetDialog = false },
            onConfirm = {
                showResetDialog = false
                viewModel.resetAllProgress()
            }
        )
    }

    if (showSubjectSwitcher) {
        SubjectSwitcherSheet(
            subjects = subjects,
            activeSubjectId = activeSubjectId,
            onSelectSubject = viewModel::selectSubject,
            onAddNewSubject = {
                viewModel.clearSubjectCreationError()
                showAddSubject = true
            },
            onRequestDeleteSubject = { subject ->
                pendingDeleteSubject = subject
            },
            onDismiss = { showSubjectSwitcher = false }
        )
    }

    if (showAddSubject) {
        AddSubjectSheet(
            creationState = subjectCreationState,
            onGenerate = { name, scopeHint, outline, bitmap ->
                viewModel.generateAndSaveSubject(
                    subjectHint = name,
                    subtitleHint = scopeHint,
                    outlineText = outline,
                    imageBitmap = bitmap,
                    onCreated = {
                        showAddSubject = false
                        currentTab = AppDestination.DASHBOARD
                    }
                )
            },
            onClearError = viewModel::clearSubjectCreationError,
            onDismiss = {
                viewModel.clearSubjectCreationError()
                showAddSubject = false
            }
        )
    }

    pendingDeleteSubject?.let { target ->
        DeleteSubjectDialog(
            subject = target,
            onDismiss = { pendingDeleteSubject = null },
            onConfirm = {
                pendingDeleteSubject = null
                viewModel.deleteSubject(target)
            }
        )
    }
}

@Composable
private fun destinationLabel(dest: AppDestination): String = when (dest) {
    AppDestination.DASHBOARD -> stringResource(R.string.nav_dashboard)
    AppDestination.MIND_MAP -> stringResource(R.string.nav_mind_map)
    AppDestination.ERROR_LOG -> stringResource(R.string.nav_error_log)
}

@Composable
private fun DestinationIcon(
    dest: AppDestination,
    selected: Boolean,
    openErrorCount: Int
) {
    when (dest) {
        AppDestination.DASHBOARD -> Icon(
            imageVector = if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard,
            contentDescription = stringResource(R.string.nav_dashboard)
        )
        AppDestination.MIND_MAP -> Icon(
            imageVector = if (selected) Icons.Filled.Hub else Icons.Outlined.Hub,
            contentDescription = stringResource(R.string.nav_mind_map)
        )
        AppDestination.ERROR_LOG -> BadgedBox(
            badge = {
                if (openErrorCount > 0) {
                    Badge(
                        containerColor = AccentRed,
                        contentColor = Color(0xFF1A1B26)
                    ) {
                        Text(text = openErrorCount.toString())
                    }
                }
            }
        ) {
            Icon(
                imageVector = if (selected) Icons.Filled.Warning else Icons.Outlined.WarningAmber,
                contentDescription = stringResource(R.string.nav_error_log)
            )
        }
    }
}
