package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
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
import com.example.ui.screens.NeoAiScreen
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)
        NeoNotificationChannels.ensureChannels(this)
        enableEdgeToEdge()

        setContent {
            NeoLifeAppRoot()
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

@Composable
private fun NeoLifeAuthenticatedShell(
    viewModel: NeoLifeViewModel,
    fallbackTheme: String,
    fallbackDensity: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val lessonsState by viewModel.lessonsState.collectAsStateWithLifecycle()
    val homeworkState by viewModel.homeworkState.collectAsStateWithLifecycle()
    val gradesState by viewModel.gradesState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val habitsState by viewModel.habitsState.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val eventsState by viewModel.eventsState.collectAsStateWithLifecycle()

    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val aiChatState by viewModel.aiChatState.collectAsStateWithLifecycle()
    val dailyAiRec by viewModel.dailyRecommendation.collectAsStateWithLifecycle()
    val dailyRecLoading by viewModel.dailyRecLoading.collectAsStateWithLifecycle()
    val dailyRecError by viewModel.dailyRecError.collectAsStateWithLifecycle()

    val loadedProfile = (profileState as? DataLoadState.Success)?.data
    val activeProfile = loadedProfile ?: UserProfile(
        userId = viewModel.userId,
        displayName = viewModel.initialDisplayName,
        avatarUri = viewModel.initialPhotoUrl,
        themeMode = fallbackTheme,
        uiDensity = fallbackDensity
    )

    val lessons = (lessonsState as? DataLoadState.Success)?.data.orEmpty()
    val homework = (homeworkState as? DataLoadState.Success)?.data.orEmpty()
    val grades = (gradesState as? DataLoadState.Success)?.data.orEmpty()
    val tasks = (tasksState as? DataLoadState.Success)?.data.orEmpty()
    val habits = (habitsState as? DataLoadState.Success)?.data.orEmpty()
    val notes = (notesState as? DataLoadState.Success)?.data.orEmpty()
    val goals = (goalsState as? DataLoadState.Success)?.data.orEmpty()
    val events = (eventsState as? DataLoadState.Success)?.data.orEmpty()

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
    var openAiOverlay by remember { mutableStateOf(false) }

    var tasksCreateSignal by remember { mutableIntStateOf(0) }
    var schoolAddHwSignal by remember { mutableIntStateOf(0) }
    var calendarAddEventSignal by remember { mutableIntStateOf(0) }

    BackHandler(enabled = !openAiOverlay && selectedNavTab != "home") {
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
                } else if (openAiOverlay) {
                    NeoAiScreen(
                        messages = chatMessages,
                        chatState = aiChatState,
                        aiDataConsent = activeProfile.aiDataConsent,
                        onToggleDataConsent = { consent ->
                            viewModel.saveProfile(
                                activeProfile.copy(aiDataConsent = consent),
                                feedback = if (consent) "Доступ NEO AI к данным включён" else "Доступ NEO AI к данным отключён"
                            )
                        },
                        onSendMessage = viewModel::sendAiMessage,
                        onClearChat = viewModel::clearAiChat,
                        onClose = { openAiOverlay = false }
                    )
                } else {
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
                                    label = "mainTabTransition"
                                ) { tab ->
                                    when (tab) {
                                        "home" -> HomeScreen(
                                            profile = activeProfile,
                                            lessons = lessons,
                                            homework = homework,
                                            tasks = tasks,
                                            habits = habits,
                                            goals = goals,
                                            events = events,
                                            dailyAiRec = dailyAiRec,
                                            dailyRecLoading = dailyRecLoading,
                                            dailyRecError = dailyRecError,
                                            onRefreshAiRec = viewModel::refreshDailyAiRecommendation,
                                            onOpenAi = { openAiOverlay = true },
                                            onNavigateSchool = {
                                                schoolSubTab = 0
                                                selectedNavTab = "school"
                                            },
                                            onNavigateTasksHub = { subIdx ->
                                                tasksHubTab = subIdx
                                                selectedNavTab = "tasks"
                                            },
                                            onNavigateCalendar = { selectedNavTab = "calendar" },
                                            onToggleHomework = viewModel::toggleHomework,
                                            onToggleTask = viewModel::cycleTaskStatus,
                                            onToggleHabitToday = { viewModel.toggleHabitForDate(it) },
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

                                        "school" -> SchoolScreen(
                                            lessons = lessons,
                                            homework = homework,
                                            grades = grades,
                                            portalConnector = viewModel.schoolPortalConnector,
                                            initialSubTab = schoolSubTab,
                                            openAddHomeworkSignal = schoolAddHwSignal,
                                            onOpenAi = { openAiOverlay = true },
                                            onSaveLesson = viewModel::saveLesson,
                                            onDeleteLesson = viewModel::deleteLesson,
                                            onSaveHomework = viewModel::saveHomework,
                                            onToggleHomework = viewModel::toggleHomework,
                                            onDeleteHomework = viewModel::deleteHomework,
                                            onSaveGrade = viewModel::saveGrade,
                                            onDeleteGrade = viewModel::deleteGrade
                                        )

                                        "tasks" -> ProductivityHubScreen(
                                            selectedTab = tasksHubTab,
                                            onSelectTab = { tasksHubTab = it },
                                            openCreateSignal = tasksCreateSignal,
                                            tasks = tasks,
                                            habits = habits,
                                            notes = notes,
                                            goals = goals,
                                            onOpenAi = { openAiOverlay = true },
                                            onSaveTask = viewModel::saveTask,
                                            onCycleTaskStatus = viewModel::cycleTaskStatus,
                                            onDeleteTask = viewModel::deleteTask,
                                            onSaveHabit = viewModel::saveHabit,
                                            onToggleHabitDate = viewModel::toggleHabitForDate,
                                            onDeleteHabit = viewModel::deleteHabit,
                                            onSaveNote = viewModel::saveNote,
                                            onToggleNotePin = viewModel::toggleNotePin,
                                            onToggleNoteCheck = viewModel::toggleNoteChecklistLine,
                                            onDeleteNote = viewModel::deleteNote,
                                            onSaveGoal = viewModel::saveGoal,
                                            onToggleGoalMilestone = viewModel::toggleGoalMilestone,
                                            onDeleteGoal = viewModel::deleteGoal
                                        )

                                        "calendar" -> CalendarScreen(
                                            lessons = lessons,
                                            homework = homework,
                                            tasks = tasks,
                                            goals = goals,
                                            events = events,
                                            openAddEventSignal = calendarAddEventSignal,
                                            onOpenAi = { openAiOverlay = true },
                                            onSaveEvent = viewModel::saveEvent,
                                            onDeleteEvent = viewModel::deleteEvent
                                        )

                                        else -> ProfileScreen(
                                            profile = activeProfile,
                                            userEmail = viewModel.userEmail,
                                            onOpenAi = { openAiOverlay = true },
                                            onUpdateProfile = { updated, msg -> viewModel.saveProfile(updated, msg) },
                                            onExportJson = viewModel::buildBackupJson,
                                            onImportJson = viewModel::importBackupJson,
                                            onClearAiChat = viewModel::clearAiChat,
                                            onReopenOnboarding = viewModel::reopenOnboarding,
                                            onSignOut = {
                                                onSignedOut()
                                                signOutUser(credentialManager, scope)
                                            }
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
