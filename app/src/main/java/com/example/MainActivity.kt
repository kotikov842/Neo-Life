package com.example

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.NeoAiRepository
import com.example.auth.signOutUser
import com.example.data.LocalPreferencesStore
import com.example.data.NeoLifeRepository
import com.example.data.StudyMode
import com.example.data.ThemeMode
import com.example.data.UiDensity
import com.example.data.UserProfile
import com.example.firebase.configureAppCheck
import com.example.notifications.NeoNotificationChannels
import com.example.notifications.NeoNotificationScheduler
import com.example.ui.components.NeoBackgroundBox
import com.example.ui.components.NeoBottomNavBar
import com.example.ui.components.NeoBottomTab
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ModelSelectorScreen
import com.example.ui.screens.NeoAiScreen
import com.example.ui.screens.NeoMemoryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProductivityHubScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SchoolScreen
import com.example.ui.theme.NeoLifeTheme
import com.example.viewmodel.DataLoadState
import com.example.viewmodel.NeoLifeViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class NeoOverlayScreen {
    NONE,
    NEO_AI,
    MODEL_SELECTOR,
    NEO_MEMORY
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)
        NeoNotificationChannels.ensureChannels(this)
        configureAdaptiveHighRefreshRate()
        enableEdgeToEdge()

        setContent {
            NeoLifeAppRoot()
        }
    }

    /**
     * Enables Android 15+ Adaptive Refresh Rate (ARR) touch boost while respecting system power
     * savings and thermal throttling (never forces 120 Hz against OS/user settings).
     */
    private fun configureAdaptiveHighRefreshRate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                window.setFrameRateBoostOnTouchEnabled(true)
                window.setFrameRatePowerSavingsBalanced(true)
            }
        }
    }
}

private val BOTTOM_TABS = listOf(
    NeoBottomTab("home", "Главная", Icons.Filled.Home, Icons.Outlined.Home),
    NeoBottomTab("school", "Школа", Icons.Filled.School, Icons.Outlined.School),
    NeoBottomTab("tasks", "Задачи", Icons.Filled.CheckCircle, Icons.Outlined.CheckCircle),
    NeoBottomTab("calendar", "Календарь", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    NeoBottomTab("profile", "Профиль", Icons.Filled.Person, Icons.Outlined.Person)
)

@Composable
private fun NeoLifeAppRoot() {
    val context = LocalContext.current
    val localPrefs = remember(context) { LocalPreferencesStore(context.applicationContext) }
    val cachedTheme by localPrefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = ThemeMode.GRAPHITE.name)
    val cachedDensity by localPrefs.uiDensityFlow.collectAsStateWithLifecycle(initialValue = UiDensity.COMFORTABLE.name)

    var skipAutoSignIn by remember { mutableStateOf(false) }
    var currentUser by remember {
        mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull())
    }
    DisposableEffect(Unit) {
        val authInstance = runCatching { Firebase.auth }.getOrNull()
        if (authInstance == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
                if (auth.currentUser != null) {
                    skipAutoSignIn = false
                }
            }
            authInstance.addAuthStateListener(listener)
            onDispose { authInstance.removeAuthStateListener(listener) }
        }
    }

    if (currentUser == null) {
        NeoLifeTheme(themeModeName = cachedTheme, uiDensityName = cachedDensity) {
            AuthScreen(
                skipAutoSignIn = skipAutoSignIn,
                onAuthSuccess = {
                    skipAutoSignIn = false
                    currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                }
            )
        }
    } else {
        val user = currentUser!!
        val uid = user.uid
        key(uid) {
            val viewModel: NeoLifeViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        NeoLifeViewModel(
                            userId = uid,
                            userEmail = user.email.orEmpty(),
                            initialDisplayName = user.displayName.orEmpty(),
                            initialPhotoUrl = user.photoUrl?.toString().orEmpty(),
                            repository = NeoLifeRepository(context.applicationContext),
                            aiRepository = NeoAiRepository(),
                            localPrefs = localPrefs,
                            notificationScheduler = NeoNotificationScheduler(context.applicationContext)
                        )
                    }
                }
            )
            NeoLifeAuthenticatedShell(
                viewModel = viewModel,
                fallbackTheme = cachedTheme,
                fallbackDensity = cachedDensity,
                onSignedOut = { skipAutoSignIn = true }
            )
        }
    }
}

/**
 * Scoped shell for 120 Hz performance:
 * Only profileState and snackbarMessage are collected here. All feature collections and AI streams
 * are collected inside their respective leaf route composables so streaming or task edits never
 * recompose the root Scaffold or bottom bar!
 */
@Composable
private fun NeoLifeAuthenticatedShell(
    viewModel: NeoLifeViewModel,
    fallbackTheme: String,
    fallbackDensity: String,
    onSignedOut: () -> Unit
) {
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val loadedProfile = (profileState as? DataLoadState.Success)?.data
    val activeProfile = remember(loadedProfile, fallbackTheme, fallbackDensity) {
        loadedProfile ?: UserProfile(
            userId = viewModel.userId,
            displayName = viewModel.initialDisplayName,
            avatarUri = viewModel.initialPhotoUrl,
            themeMode = fallbackTheme,
            uiDensity = fallbackDensity
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    var selectedNavTab by remember { mutableStateOf("home") }
    var tasksHubTab by remember { mutableIntStateOf(0) }
    var schoolSubTab by remember { mutableIntStateOf(0) }
    var overlayScreen by remember { mutableStateOf(NeoOverlayScreen.NONE) }
    var overlayReturnTarget by remember { mutableStateOf(NeoOverlayScreen.NONE) }

    var tasksCreateSignal by remember { mutableIntStateOf(0) }
    var schoolAddHwSignal by remember { mutableIntStateOf(0) }
    var calendarAddEventSignal by remember { mutableIntStateOf(0) }

    BackHandler(enabled = overlayScreen == NeoOverlayScreen.NONE && selectedNavTab != "home") {
        selectedNavTab = "home"
    }

    NeoLifeTheme(
        themeModeName = activeProfile.themeMode,
        uiDensityName = activeProfile.uiDensity
    ) {
        when (profileState) {
            is DataLoadState.Loading -> {
                NeoBackgroundBox(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            is DataLoadState.Success, is DataLoadState.Error -> {
                if (loadedProfile == null || !loadedProfile.onboardingCompleted) {
                    OnboardingScreen(
                        initialProfile = activeProfile,
                        onFinish = { finalProfile, initLessons, initHabits ->
                            viewModel.completeOnboarding(finalProfile, initLessons, initHabits)
                        }
                    )
                } else {
                    when (overlayScreen) {
                        NeoOverlayScreen.NEO_AI -> {
                            NeoAiOverlayRoute(
                                viewModel = viewModel,
                                profile = activeProfile,
                                onOpenModelSelector = {
                                    overlayReturnTarget = NeoOverlayScreen.NEO_AI
                                    overlayScreen = NeoOverlayScreen.MODEL_SELECTOR
                                },
                                onOpenMemoryScreen = {
                                    overlayReturnTarget = NeoOverlayScreen.NEO_AI
                                    overlayScreen = NeoOverlayScreen.NEO_MEMORY
                                },
                                onClose = { overlayScreen = NeoOverlayScreen.NONE }
                            )
                        }

                        NeoOverlayScreen.MODEL_SELECTOR -> {
                            ModelSelectorScreen(
                                profile = activeProfile,
                                onSaveSettings = viewModel::updateAiModelSettings,
                                onClose = { overlayScreen = overlayReturnTarget }
                            )
                        }

                        NeoOverlayScreen.NEO_MEMORY -> {
                            NeoMemoryOverlayRoute(
                                viewModel = viewModel,
                                profile = activeProfile,
                                onClose = { overlayScreen = overlayReturnTarget }
                            )
                        }

                        NeoOverlayScreen.NONE -> {
                            NeoBackgroundBox(modifier = Modifier.fillMaxSize()) {
                                Scaffold(
                                    containerColor = Color.Transparent,
                                    snackbarHost = { SnackbarHost(snackbarHostState) },
                                    bottomBar = {
                                        NeoBottomNavBar(
                                            tabs = BOTTOM_TABS,
                                            selectedId = selectedNavTab,
                                            onSelect = { selectedNavTab = it }
                                        )
                                    }
                                ) { innerPadding ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .statusBarsPadding()
                                            .padding(bottom = innerPadding.calculateBottomPadding() * 0f)
                                    ) {
                                        AnimatedContent(
                                            targetState = selectedNavTab,
                                            transitionSpec = {
                                                fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                                            },
                                            label = "mainTabTransition"
                                        ) { tab ->
                                            when (tab) {
                                                "home" -> HomeTabRoute(
                                                    viewModel = viewModel,
                                                    profile = activeProfile,
                                                    onOpenAi = { overlayScreen = NeoOverlayScreen.NEO_AI },
                                                    onNavigateSchool = {
                                                        schoolSubTab = 0
                                                        selectedNavTab = "school"
                                                    },
                                                    onNavigateTasksHub = { subIdx ->
                                                        tasksHubTab = subIdx
                                                        selectedNavTab = "tasks"
                                                    },
                                                    onNavigateCalendar = { selectedNavTab = "calendar" },
                                                    onQuickAddTask = {
                                                        tasksHubTab = 0
                                                        tasksCreateSignal += 1
                                                        selectedNavTab = "tasks"
                                                    },
                                                    onQuickAddHomework = {
                                                        schoolSubTab = 1
                                                        schoolAddHwSignal += 1
                                                        selectedNavTab = "school"
                                                    },
                                                    onQuickAddNote = {
                                                        tasksHubTab = 2
                                                        tasksCreateSignal += 1
                                                        selectedNavTab = "tasks"
                                                    },
                                                    onQuickAddEvent = {
                                                        calendarAddEventSignal += 1
                                                        selectedNavTab = "calendar"
                                                    }
                                                )

                                                "school" -> SchoolTabRoute(
                                                    viewModel = viewModel,
                                                    initialSubTab = schoolSubTab,
                                                    openAddHomeworkSignal = schoolAddHwSignal,
                                                    onOpenAi = { overlayScreen = NeoOverlayScreen.NEO_AI },
                                                    onOpenHomeworkAgent = { hw ->
                                                        viewModel.openHomeworkAgent(hw)
                                                        overlayScreen = NeoOverlayScreen.NEO_AI
                                                    },
                                                    onOpenExamPrepAi = { exam ->
                                                        viewModel.startNewAiConversation(StudyMode.EXAM_PREP)
                                                        overlayScreen = NeoOverlayScreen.NEO_AI
                                                        viewModel.sendAiMessage(
                                                            "Помоги подготовиться к ${exam.subject}: «${exam.title}» (${exam.notes.ifBlank { "основные темы и формулы" }}). Составь план повторения и 5 тренировочных вопросов."
                                                        )
                                                    }
                                                )

                                                "tasks" -> TasksTabRoute(
                                                    viewModel = viewModel,
                                                    selectedTab = tasksHubTab,
                                                    onSelectTab = { tasksHubTab = it },
                                                    openCreateSignal = tasksCreateSignal,
                                                    onOpenAi = { overlayScreen = NeoOverlayScreen.NEO_AI }
                                                )

                                                "calendar" -> CalendarTabRoute(
                                                    viewModel = viewModel,
                                                    openAddEventSignal = calendarAddEventSignal,
                                                    onOpenAi = { overlayScreen = NeoOverlayScreen.NEO_AI }
                                                )

                                                else -> ProfileTabRoute(
                                                    viewModel = viewModel,
                                                    profile = activeProfile,
                                                    onOpenAi = { overlayScreen = NeoOverlayScreen.NEO_AI },
                                                    onOpenModelSelector = {
                                                        overlayReturnTarget = NeoOverlayScreen.NONE
                                                        overlayScreen = NeoOverlayScreen.MODEL_SELECTOR
                                                    },
                                                    onOpenMemoryScreen = {
                                                        overlayReturnTarget = NeoOverlayScreen.NONE
                                                        overlayScreen = NeoOverlayScreen.NEO_MEMORY
                                                    },
                                                    onSignedOut = onSignedOut
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTabRoute(
    viewModel: NeoLifeViewModel,
    profile: UserProfile,
    onOpenAi: () -> Unit,
    onNavigateSchool: () -> Unit,
    onNavigateTasksHub: (Int) -> Unit,
    onNavigateCalendar: () -> Unit,
    onQuickAddTask: () -> Unit,
    onQuickAddHomework: () -> Unit,
    onQuickAddNote: () -> Unit,
    onQuickAddEvent: () -> Unit
) {
    val lessonsState by viewModel.lessonsState.collectAsStateWithLifecycle()
    val homeworkState by viewModel.homeworkState.collectAsStateWithLifecycle()
    val examsState by viewModel.examsState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val habitsState by viewModel.habitsState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val eventsState by viewModel.eventsState.collectAsStateWithLifecycle()
    val dailyAiRec by viewModel.dailyRecommendation.collectAsStateWithLifecycle()
    val dailyRecLoading by viewModel.dailyRecLoading.collectAsStateWithLifecycle()
    val dailyRecError by viewModel.dailyRecError.collectAsStateWithLifecycle()

    HomeScreen(
        profile = profile,
        lessons = (lessonsState as? DataLoadState.Success)?.data.orEmpty(),
        homework = (homeworkState as? DataLoadState.Success)?.data.orEmpty(),
        exams = (examsState as? DataLoadState.Success)?.data.orEmpty(),
        tasks = (tasksState as? DataLoadState.Success)?.data.orEmpty(),
        habits = (habitsState as? DataLoadState.Success)?.data.orEmpty(),
        goals = (goalsState as? DataLoadState.Success)?.data.orEmpty(),
        events = (eventsState as? DataLoadState.Success)?.data.orEmpty(),
        dailyAiRec = dailyAiRec,
        dailyRecLoading = dailyRecLoading,
        dailyRecError = dailyRecError,
        onRefreshAiRec = viewModel::refreshDailyAiRecommendation,
        onOpenAi = onOpenAi,
        onNavigateSchool = onNavigateSchool,
        onNavigateTasksHub = onNavigateTasksHub,
        onNavigateCalendar = onNavigateCalendar,
        onToggleHomework = viewModel::toggleHomework,
        onToggleTask = viewModel::cycleTaskStatus,
        onToggleHabitToday = { viewModel.toggleHabitForDate(it) },
        onQuickAddTask = onQuickAddTask,
        onQuickAddHomework = onQuickAddHomework,
        onQuickAddNote = onQuickAddNote,
        onQuickAddEvent = onQuickAddEvent
    )
}

@Composable
private fun SchoolTabRoute(
    viewModel: NeoLifeViewModel,
    initialSubTab: Int,
    openAddHomeworkSignal: Int,
    onOpenAi: () -> Unit,
    onOpenHomeworkAgent: (com.example.data.HomeworkItem) -> Unit,
    onOpenExamPrepAi: (com.example.data.ExamItem) -> Unit
) {
    val context = LocalContext.current
    val lessonsState by viewModel.lessonsState.collectAsStateWithLifecycle()
    val homeworkState by viewModel.homeworkState.collectAsStateWithLifecycle()
    val examsState by viewModel.examsState.collectAsStateWithLifecycle()
    val gradesState by viewModel.gradesState.collectAsStateWithLifecycle()
    val diaryImportState by viewModel.diaryImportState.collectAsStateWithLifecycle()

    SchoolScreen(
        lessons = (lessonsState as? DataLoadState.Success)?.data.orEmpty(),
        homework = (homeworkState as? DataLoadState.Success)?.data.orEmpty(),
        exams = (examsState as? DataLoadState.Success)?.data.orEmpty(),
        grades = (gradesState as? DataLoadState.Success)?.data.orEmpty(),
        portalConnector = viewModel.schoolPortalConnector,
        diaryImportState = diaryImportState,
        initialSubTab = initialSubTab,
        openAddHomeworkSignal = openAddHomeworkSignal,
        onOpenAi = onOpenAi,
        onOpenHomeworkAgent = onOpenHomeworkAgent,
        onOpenExamPrepAi = onOpenExamPrepAi,
        onParseDiaryScreenshots = { uris -> viewModel.parseDiaryScreenshots(context, uris) },
        onParseDiaryFile = viewModel::parseDiaryFile,
        onCommitDiaryImport = viewModel::commitDiaryImport,
        onDismissDiaryImport = viewModel::dismissDiaryImport,
        onSaveLesson = viewModel::saveLesson,
        onDeleteLesson = viewModel::deleteLesson,
        onSaveHomework = viewModel::saveHomework,
        onToggleHomework = viewModel::toggleHomework,
        onDeleteHomework = viewModel::deleteHomework,
        onSaveExam = viewModel::saveExam,
        onToggleExamPrep = viewModel::toggleExamPrep,
        onDeleteExam = viewModel::deleteExam,
        onSaveGrade = viewModel::saveGrade,
        onDeleteGrade = viewModel::deleteGrade
    )
}

@Composable
private fun TasksTabRoute(
    viewModel: NeoLifeViewModel,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    openCreateSignal: Int,
    onOpenAi: () -> Unit
) {
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val habitsState by viewModel.habitsState.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()

    ProductivityHubScreen(
        selectedTab = selectedTab,
        onSelectTab = onSelectTab,
        openCreateSignal = openCreateSignal,
        tasks = (tasksState as? DataLoadState.Success)?.data.orEmpty(),
        habits = (habitsState as? DataLoadState.Success)?.data.orEmpty(),
        notes = (notesState as? DataLoadState.Success)?.data.orEmpty(),
        goals = (goalsState as? DataLoadState.Success)?.data.orEmpty(),
        onOpenAi = onOpenAi,
        onSaveTask = viewModel::saveTask,
        onCycleTaskStatus = viewModel::cycleTaskStatus,
        onDeleteTask = viewModel::deleteTask,
        onSaveHabit = viewModel::saveHabit,
        onToggleHabitDate = viewModel::toggleHabitForDate,
        onDeleteHabit = viewModel::deleteHabit,
        onSaveNote = { viewModel.saveNote(it) },
        onToggleNotePin = viewModel::toggleNotePin,
        onToggleNoteCheck = viewModel::toggleNoteChecklistLine,
        onDeleteNote = viewModel::deleteNote,
        onSaveGoal = viewModel::saveGoal,
        onToggleGoalMilestone = viewModel::toggleGoalMilestone,
        onDeleteGoal = viewModel::deleteGoal
    )
}

@Composable
private fun CalendarTabRoute(
    viewModel: NeoLifeViewModel,
    openAddEventSignal: Int,
    onOpenAi: () -> Unit
) {
    val lessonsState by viewModel.lessonsState.collectAsStateWithLifecycle()
    val homeworkState by viewModel.homeworkState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val eventsState by viewModel.eventsState.collectAsStateWithLifecycle()

    CalendarScreen(
        lessons = (lessonsState as? DataLoadState.Success)?.data.orEmpty(),
        homework = (homeworkState as? DataLoadState.Success)?.data.orEmpty(),
        tasks = (tasksState as? DataLoadState.Success)?.data.orEmpty(),
        goals = (goalsState as? DataLoadState.Success)?.data.orEmpty(),
        events = (eventsState as? DataLoadState.Success)?.data.orEmpty(),
        openAddEventSignal = openAddEventSignal,
        onOpenAi = onOpenAi,
        onSaveEvent = viewModel::saveEvent,
        onDeleteEvent = viewModel::deleteEvent
    )
}

@Composable
private fun ProfileTabRoute(
    viewModel: NeoLifeViewModel,
    profile: UserProfile,
    onOpenAi: () -> Unit,
    onOpenModelSelector: () -> Unit,
    onOpenMemoryScreen: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val memoryFactsState by viewModel.memoryFactsState.collectAsStateWithLifecycle()
    val memoryCount = (memoryFactsState as? DataLoadState.Success)?.data?.size ?: 0

    ProfileScreen(
        profile = profile,
        userEmail = viewModel.userEmail,
        memoryFactsCount = memoryCount,
        onOpenAi = onOpenAi,
        onOpenModelSelector = onOpenModelSelector,
        onOpenMemoryScreen = onOpenMemoryScreen,
        onUpdateProfile = { updated, msg -> viewModel.saveProfile(updated, msg) },
        onExportJson = viewModel::buildBackupJson,
        onImportJson = viewModel::importBackupJson,
        onClearAiChat = viewModel::clearActiveAiChat,
        onReopenOnboarding = viewModel::reopenOnboarding,
        onSignOut = {
            onSignedOut()
            signOutUser(credentialManager, scope)
        }
    )
}

@Composable
private fun NeoAiOverlayRoute(
    viewModel: NeoLifeViewModel,
    profile: UserProfile,
    onOpenModelSelector: () -> Unit,
    onOpenMemoryScreen: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val conversations by viewModel.sortedConversations.collectAsStateWithLifecycle()
    val activeConvId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val messages by viewModel.activeConversationMessages.collectAsStateWithLifecycle()
    val chatState by viewModel.aiChatState.collectAsStateWithLifecycle()
    val studyMode by viewModel.activeStudyMode.collectAsStateWithLifecycle()
    val linkedHw by viewModel.activeHomeworkForAgent.collectAsStateWithLifecycle()
    val hwMode by viewModel.activeHomeworkAgentMode.collectAsStateWithLifecycle()
    val attachedImages by viewModel.attachedImages.collectAsStateWithLifecycle()
    val attachedDocs by viewModel.attachedDocuments.collectAsStateWithLifecycle()
    val pendingProposals by viewModel.pendingMemoryProposals.collectAsStateWithLifecycle()
    val pendingForget by viewModel.pendingForgetIntent.collectAsStateWithLifecycle()

    NeoAiScreen(
        profile = profile,
        conversations = conversations,
        activeConversationId = activeConvId,
        messages = messages,
        chatState = chatState,
        studyMode = studyMode,
        linkedHomework = linkedHw,
        homeworkMode = hwMode,
        attachedImages = attachedImages,
        attachedDocuments = attachedDocs,
        pendingMemoryProposals = pendingProposals,
        pendingForgetIntent = pendingForget,
        onSelectStudyMode = viewModel::selectStudyMode,
        onSelectHomeworkMode = viewModel::setHomeworkAgentMode,
        onMarkHomeworkDone = viewModel::markHomeworkCompleted,
        onToggleDataConsent = { consent ->
            viewModel.saveProfile(
                profile.copy(aiDataConsent = consent),
                feedback = if (consent) "Доступ NEO AI к данным включён" else "Доступ NEO AI к данным отключён"
            )
        },
        onAttachImages = { uris -> viewModel.attachImages(context, uris) },
        onAttachDocument = { uri -> viewModel.attachDocument(context, uri) },
        onRemoveImage = viewModel::removeImageAttachment,
        onRemoveDocument = viewModel::removeDocumentAttachment,
        onSendMessage = { viewModel.sendAiMessage(it) },
        onStopGeneration = viewModel::stopAiGeneration,
        onRegenerateLast = viewModel::regenerateLastResponse,
        onSwitchFallbackModel = viewModel::switchToAvailableFallbackModel,
        onSaveAnswerToNotes = { title, content -> viewModel.saveAiAnswerToNotes(title, content, linkedHw) },
        onSelectConversation = viewModel::selectAiConversation,
        onNewConversation = { viewModel.startNewAiConversation() },
        onDeleteConversation = viewModel::deleteAiConversation,
        onApproveMemoryProposal = viewModel::approveMemoryProposal,
        onDismissMemoryProposal = viewModel::dismissMemoryProposal,
        onConfirmForgetMemories = viewModel::confirmForgetMemories,
        onDismissForgetIntent = viewModel::dismissForgetIntent,
        onOpenModelSelector = onOpenModelSelector,
        onOpenMemoryScreen = onOpenMemoryScreen,
        onShowToast = viewModel::showMessage,
        onClose = onClose
    )
}

@Composable
private fun NeoMemoryOverlayRoute(
    viewModel: NeoLifeViewModel,
    profile: UserProfile,
    onClose: () -> Unit
) {
    val factsState by viewModel.memoryFactsState.collectAsStateWithLifecycle()
    val logsState by viewModel.memoryLogsState.collectAsStateWithLifecycle()
    val pendingProposals by viewModel.pendingMemoryProposals.collectAsStateWithLifecycle()

    NeoMemoryScreen(
        memoryEnabled = profile.memoryEnabled,
        facts = (factsState as? DataLoadState.Success)?.data.orEmpty(),
        logs = (logsState as? DataLoadState.Success)?.data.orEmpty(),
        pendingProposals = pendingProposals,
        onToggleEnabled = { enabled ->
            viewModel.saveProfile(
                profile.copy(memoryEnabled = enabled),
                feedback = if (enabled) "NEO Memory включена" else "NEO Memory отключена"
            )
        },
        onApproveProposal = viewModel::approveMemoryProposal,
        onDismissProposal = viewModel::dismissMemoryProposal,
        onSaveFact = viewModel::saveMemoryFact,
        onDeleteFact = viewModel::deleteMemoryFact,
        onClearAll = viewModel::clearAllMemoryFacts,
        onClose = onClose
    )
}
