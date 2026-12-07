package com.yearos.android.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.yearos.android.ui.components.MainTab
import com.yearos.android.ui.components.YearOsFeedbackBanner
import com.yearos.android.ui.components.YearOsFloatingNavBar
import com.yearos.android.ui.screens.ComebackModeScreen
import com.yearos.android.ui.screens.DailyPlannerScreen
import com.yearos.android.ui.screens.DeepFocusScreen
import com.yearos.android.ui.screens.FutureSelfScreen
import com.yearos.android.ui.screens.GoalDetailsScreen
import com.yearos.android.ui.screens.GoalsScreen
import com.yearos.android.ui.screens.HabitEditorScreen
import com.yearos.android.ui.screens.HabitTrackerScreen
import com.yearos.android.ui.screens.InsightsScreen
import com.yearos.android.ui.screens.LifeBalanceScreen
import com.yearos.android.ui.screens.NinetyDayResetScreen
import com.yearos.android.ui.screens.NotificationPreferencesScreen
import com.yearos.android.ui.screens.OnboardingScreen
import com.yearos.android.ui.screens.PersonalJournalScreen
import com.yearos.android.ui.screens.PrivacyDataScreen
import com.yearos.android.ui.screens.ProfileSettingsScreen
import com.yearos.android.ui.screens.TaskEditorScreen
import com.yearos.android.ui.screens.TodayDashboardScreen
import com.yearos.android.ui.screens.VisionBoardScreen
import com.yearos.android.ui.screens.YearInPixelsScreen
import com.yearos.android.ui.screens.YearWrappedScreen
import com.yearos.android.ui.theme.LocalReducedMotion
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.ui.viewmodel.YearOsViewModel
import com.yearos.android.worker.YearOsNotificationHelper
import kotlinx.serialization.Serializable

@Serializable object OnboardingRoute
@Serializable object TodayRoute
@Serializable object GoalsRoute
@Serializable object YearRoute
@Serializable object InsightsRoute
@Serializable object YouRoute
@Serializable data class GoalDetailRoute(val goalId: Long)
@Serializable object HabitTrackerRoute
@Serializable data class HabitEditorRoute(val habitId: Long? = null)
@Serializable object DailyPlannerRoute
@Serializable data class TaskEditorRoute(val taskId: Long? = null, val initialDateIso: String? = null)
@Serializable object DeepFocusRoute
@Serializable object JournalRoute
@Serializable object VisionBoardRoute
@Serializable object LifeBalanceRoute
@Serializable object NinetyDayResetRoute
@Serializable object ComebackModeRoute
@Serializable object FutureSelfRoute
@Serializable data class YearWrappedRoute(val year: Int)
@Serializable object NotificationPrefsRoute
@Serializable object PrivacyDataRoute

@Composable
fun YearOsAppShell(
    state: YearOsMainState,
    viewModel: YearOsViewModel,
    notificationDestination: String? = null,
    onConsumeNotificationDestination: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val ext = LocalYearOsColors.current
    val reducedMotion = LocalReducedMotion.current
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.syncRemindersNow()
            viewModel.showBanner("Notifications & reminders enabled")
        }
    }

    val requestNotificationPermissionIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val onToggleTheme = { viewModel.toggleThemeQuickly(ext.isDark) }

    LaunchedEffect(state.preferences.notificationPromptShown) {
        if (!state.preferences.notificationPromptShown) {
            viewModel.markNotificationPromptShown()
            requestNotificationPermissionIfNeeded()
        }
    }

    LaunchedEffect(notificationDestination) {
        val dest = notificationDestination ?: return@LaunchedEffect
        when (dest) {
            YearOsNotificationHelper.DEST_HABITS -> navController.navigate(HabitTrackerRoute) {
                launchSingleTop = true
            }
            YearOsNotificationHelper.DEST_JOURNAL -> navController.navigate(JournalRoute) {
                launchSingleTop = true
            }
            YearOsNotificationHelper.DEST_FOCUS -> navController.navigate(DeepFocusRoute) {
                launchSingleTop = true
            }
            YearOsNotificationHelper.DEST_TODAY -> navController.navigate(TodayRoute) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
        onConsumeNotificationDestination()
    }

    LaunchedEffect(currentDest) {
        if (currentDest != null && !currentDest.hasRoute<JournalRoute>()) {
            viewModel.setJournalUnlocked(false)
        }
    }

    val startDest: Any = if (state.preferences.onboardingCompleted) TodayRoute else OnboardingRoute

    val currentMainTab: MainTab? = when {
        currentDest?.hasRoute<TodayRoute>() == true -> MainTab.TODAY
        currentDest?.hasRoute<GoalsRoute>() == true -> MainTab.GOALS
        currentDest?.hasRoute<YearRoute>() == true -> MainTab.YEAR
        currentDest?.hasRoute<InsightsRoute>() == true -> MainTab.INSIGHTS
        currentDest?.hasRoute<YouRoute>() == true -> MainTab.YOU
        else -> null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val isTopLevelRoute: (NavBackStackEntry) -> Boolean = { entry ->
            val dest = entry.destination
            dest.hasRoute<TodayRoute>() ||
                dest.hasRoute<GoalsRoute>() ||
                dest.hasRoute<YearRoute>() ||
                dest.hasRoute<InsightsRoute>() ||
                dest.hasRoute<YouRoute>() ||
                dest.hasRoute<OnboardingRoute>()
        }

        NavHost(
            navController = navController,
            startDestination = startDest,
            enterTransition = {
                when {
                    reducedMotion -> EnterTransition.None
                    isTopLevelRoute(initialState) && isTopLevelRoute(targetState) -> fadeIn(tween(160))
                    else -> slideInHorizontally(
                        initialOffsetX = { fullWidth -> fullWidth / 6 },
                        animationSpec = tween(220),
                    ) + fadeIn(tween(180))
                }
            },
            exitTransition = {
                when {
                    reducedMotion -> ExitTransition.None
                    else -> fadeOut(tween(150))
                }
            },
            popEnterTransition = {
                when {
                    reducedMotion -> EnterTransition.None
                    else -> fadeIn(tween(180))
                }
            },
            popExitTransition = {
                when {
                    reducedMotion -> ExitTransition.None
                    isTopLevelRoute(initialState) && isTopLevelRoute(targetState) -> fadeOut(tween(140))
                    else -> slideOutHorizontally(
                        targetOffsetX = { fullWidth -> fullWidth / 5 },
                        animationSpec = tween(200),
                    ) + fadeOut(tween(150))
                }
            },
        ) {
            composable<OnboardingRoute> {
                OnboardingScreen(
                    onToggleTheme = onToggleTheme,
                    onComplete = { name, priorities, goal, habit ->
                        viewModel.completeOnboarding(name, priorities, goal, habit)
                        navController.navigate(TodayRoute) {
                            popUpTo<OnboardingRoute> { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onSkip = {
                        viewModel.completeOnboarding("", emptyList(), "", "")
                        navController.navigate(TodayRoute) {
                            popUpTo<OnboardingRoute> { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable<TodayRoute> {
                TodayDashboardScreen(
                    state = state,
                    onToggleTheme = onToggleTheme,
                    onOpenYear = {
                        navController.navigate(YearRoute) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenDeepFocus = { navController.navigate(DeepFocusRoute) },
                    onOpenDailyPlanner = { navController.navigate(DailyPlannerRoute) },
                    onOpenTaskEditor = { taskId ->
                        navController.navigate(TaskEditorRoute(taskId, if (taskId == null) state.todayIso else null))
                    },
                    onOpenHabits = { navController.navigate(HabitTrackerRoute) },
                    onOpenHabitEditor = { habitId -> navController.navigate(HabitEditorRoute(habitId)) },
                    onOpenGoalDetail = { goalId -> navController.navigate(GoalDetailRoute(goalId)) },
                    onOpenComebackMode = { navController.navigate(ComebackModeRoute) },
                    onToggleTask = { task -> viewModel.toggleTask(task, state.todayIso) },
                    onToggleHabit = { habitId -> viewModel.toggleHabitForDate(habitId, state.todayIso) },
                    onSaveReflection = { line -> viewModel.saveDailyReflection(state.todayIso, line) },
                    onOpenGoals = {
                        navController.navigate(GoalsRoute) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenJournal = { navController.navigate(JournalRoute) },
                )
            }

            composable<GoalsRoute> {
                GoalsScreen(
                    state = state,
                    onToggleTheme = onToggleTheme,
                    onOpenGoalDetails = { goalId -> navController.navigate(GoalDetailRoute(goalId)) },
                    onCreateGoal = { title, category, dueIso, why ->
                        viewModel.saveGoal(
                            title = title,
                            category = category,
                            dueDateIso = dueIso,
                            whyNote = why,
                        )
                    },
                )
            }

            composable<YearRoute> {
                YearInPixelsScreen(
                    state = state,
                    onToggleTheme = onToggleTheme,
                    onToggleRestDay = { dateIso -> viewModel.toggleRestDay(dateIso) },
                    onOpenYearWrapped = { year -> navController.navigate(YearWrappedRoute(year)) },
                )
            }

            composable<InsightsRoute> {
                InsightsScreen(
                    state = state,
                    onToggleTheme = onToggleTheme,
                    onOpenLifeBalance = { navController.navigate(LifeBalanceRoute) },
                    onOpenYearWrapped = { year -> navController.navigate(YearWrappedRoute(year)) },
                )
            }

            composable<YouRoute> {
                ProfileSettingsScreen(
                    state = state,
                    onToggleTheme = onToggleTheme,
                    onSelectThemeMode = { mode -> viewModel.setThemeMode(mode) },
                    onUpdateProfile = { name, priorities -> viewModel.updateProfile(name, priorities) },
                    onOpenJournal = { navController.navigate(JournalRoute) },
                    onOpenVisionBoard = { navController.navigate(VisionBoardRoute) },
                    onOpenFutureSelf = { navController.navigate(FutureSelfRoute) },
                    onOpenNinetyDayReset = { navController.navigate(NinetyDayResetRoute) },
                    onOpenComebackMode = { navController.navigate(ComebackModeRoute) },
                    onOpenYearWrapped = { year -> navController.navigate(YearWrappedRoute(year)) },
                    onOpenNotifications = { navController.navigate(NotificationPrefsRoute) },
                    onOpenPrivacyData = { navController.navigate(PrivacyDataRoute) },
                )
            }

            composable<GoalDetailRoute> { entry ->
                val route = entry.toRoute<GoalDetailRoute>()
                GoalDetailsScreen(
                    goalId = route.goalId,
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onSaveGoal = { id, title, cat, dueIso, why ->
                        viewModel.saveGoal(id, title, cat, dueIso, why)
                    },
                    onToggleGoalComplete = { goal -> viewModel.toggleGoalComplete(goal) },
                    onArchiveGoal = { goal ->
                        viewModel.archiveGoal(goal) { navController.safePopBackStack(entry) }
                    },
                    onUnarchiveGoal = { goal ->
                        viewModel.unarchiveGoal(goal)
                    },
                    onDeleteGoal = { goal ->
                        viewModel.deleteGoal(goal) { navController.safePopBackStack(entry) }
                    },
                    onAddMilestone = { goalId, title, dueIso ->
                        viewModel.addMilestone(goalId, title, dueIso)
                    },
                    onToggleMilestone = { m -> viewModel.toggleMilestone(m) },
                    onDeleteMilestone = { m -> viewModel.deleteMilestone(m) },
                    onOpenHabitEditor = { habitId -> navController.navigate(HabitEditorRoute(habitId)) },
                )
            }

            composable<HabitTrackerRoute> { entry ->
                HabitTrackerScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onToggleHabitForDate = { id, date -> viewModel.toggleHabitForDate(id, date) },
                    onOpenHabitEditor = { id -> navController.navigate(HabitEditorRoute(id)) },
                )
            }

            composable<HabitEditorRoute> { entry ->
                val route = entry.toRoute<HabitEditorRoute>()
                HabitEditorScreen(
                    habitId = route.habitId,
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onSaveHabit = { habit ->
                        viewModel.saveHabit(habit) { navController.safePopBackStack(entry) }
                    },
                    onDeleteHabit = { habitId ->
                        viewModel.deleteHabit(habitId) { navController.safePopBackStack(entry) }
                    },
                )
            }

            composable<DailyPlannerRoute> { entry ->
                DailyPlannerScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onOpenTaskEditor = { taskId, initialDateIso ->
                        navController.navigate(TaskEditorRoute(taskId, initialDateIso))
                    },
                    onToggleTask = { task, dateIso -> viewModel.toggleTask(task, dateIso) },
                    onSaveQuickNote = { dateIso, note -> viewModel.saveQuickNote(dateIso, note) },
                    onToggleRestDay = { dateIso -> viewModel.toggleRestDay(dateIso) },
                )
            }

            composable<TaskEditorRoute> { entry ->
                val route = entry.toRoute<TaskEditorRoute>()
                TaskEditorScreen(
                    taskId = route.taskId,
                    initialDateIso = route.initialDateIso,
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onSaveTask = { task ->
                        viewModel.saveTask(task) { navController.safePopBackStack(entry) }
                    },
                    onDeleteTask = { taskId ->
                        viewModel.deleteTask(taskId) { navController.safePopBackStack(entry) }
                    },
                )
            }

            composable<DeepFocusRoute> { entry ->
                DeepFocusScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onSelectPreset = { label, mins -> viewModel.selectFocusPreset(label, mins) },
                    onUpdateTaskTitle = { title -> viewModel.updateFocusTaskTitle(title) },
                    onToggleStartPause = { viewModel.toggleFocusStartPause() },
                    onResetTimer = { viewModel.resetFocusTimer() },
                )
            }

            composable<JournalRoute> { entry ->
                PersonalJournalScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onUnlockJournal = { viewModel.setJournalUnlocked(true) },
                    onSaveEntry = { mood, prompt, content, gratitude ->
                        viewModel.saveJournalEntry(mood, prompt, content, gratitude)
                    },
                    onDeleteEntry = { id -> viewModel.deleteJournalEntry(id) },
                )
            }

            composable<VisionBoardRoute> { entry ->
                VisionBoardScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onSaveVisionItem = { title, sub, quote, img, date, goalId, yr ->
                        viewModel.saveVisionItem(title, sub, quote, img, date, goalId, yr)
                    },
                    onUpdateVisionImage = { item, newUri ->
                        viewModel.updateVisionItemImage(item, newUri)
                    },
                    onDeleteVisionItem = { id -> viewModel.deleteVisionItem(id) },
                )
            }

            composable<LifeBalanceRoute> { entry ->
                LifeBalanceScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onSaveCheckIn = { h, c, f, r, pg, mw, rec ->
                        viewModel.saveLifeBalance(h, c, f, r, pg, mw, rec)
                    },
                )
            }

            composable<NinetyDayResetRoute> { entry ->
                NinetyDayResetScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onSaveReset = { qKey, wins, letGo, pillars ->
                        viewModel.saveQuarterlyReset(qKey, wins, letGo, pillars)
                    },
                )
            }

            composable<ComebackModeRoute> { entry ->
                ComebackModeScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onStartGentleRestart = { steps, softRamp ->
                        viewModel.activateComebackRestart(steps, softRamp)
                    },
                )
            }

            composable<FutureSelfRoute> { entry ->
                FutureSelfScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onSealCapsule = { title, body, promise, unlockIso ->
                        viewModel.saveCapsule(title, body, promise, unlockIso)
                    },
                    onOpenCapsule = { capsule -> viewModel.openCapsule(capsule) },
                    onDeleteCapsule = { capsuleId -> viewModel.deleteCapsule(capsuleId) },
                )
            }

            composable<YearWrappedRoute> { entry ->
                val route = entry.toRoute<YearWrappedRoute>()
                YearWrappedScreen(
                    initialYear = route.year,
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                )
            }

            composable<NotificationPrefsRoute> { entry ->
                NotificationPreferencesScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onSaveNotificationPrefs = { mEn, mTime, hEn, eEn, eTime, silence ->
                        viewModel.updateNotificationPrefs(mEn, mTime, hEn, eEn, eTime, silence)
                    },
                    onSendTestNotification = {
                        if (YearOsNotificationHelper.sendTestNotification(context)) {
                            viewModel.showBanner("Test notification sent")
                        } else {
                            requestNotificationPermissionIfNeeded()
                        }
                    },
                )
            }

            composable<PrivacyDataRoute> { entry ->
                PrivacyDataScreen(
                    state = state,
                    onBack = { navController.safePopBackStack(entry) },
                    onToggleTheme = onToggleTheme,
                    onToggleBiometricLock = { enabled -> viewModel.setBiometricLock(enabled) },
                    onExportJson = { uri -> viewModel.exportJsonToUri(uri) },
                    onExportMarkdown = { uri -> viewModel.exportMarkdownToUri(uri) },
                    onRestoreBackup = { uri -> viewModel.restoreBackupFromUri(uri) },
                    onDeleteAllData = {
                        viewModel.deleteAllLocalData {
                            navController.navigate(OnboardingRoute) {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                )
            }
        }

        // Floating Liquid Glass Bottom Nav (only on top-level tabs)
        if (currentMainTab != null) {
            YearOsFloatingNavBar(
                currentTab = currentMainTab,
                onSelectTab = { tab ->
                    val target: Any = when (tab) {
                        MainTab.TODAY -> TodayRoute
                        MainTab.GOALS -> GoalsRoute
                        MainTab.YEAR -> YearRoute
                        MainTab.INSIGHTS -> InsightsRoute
                        MainTab.YOU -> YouRoute
                    }
                    navController.navigate(target) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Feedback Banner Overlay
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = YearOsSpacing.PageMargin, vertical = YearOsSpacing.Sm),
            contentAlignment = Alignment.TopCenter,
        ) {
            YearOsFeedbackBanner(
                visible = state.statusBannerMessage != null,
                message = state.statusBannerMessage.orEmpty(),
                isError = state.statusBannerIsError,
                modifier = Modifier.widthIn(max = 560.dp),
            )
        }
    }
}

private fun NavHostController.safePopBackStack(entry: NavBackStackEntry) {
    if (currentBackStackEntry?.id == entry.id) {
        popBackStack()
    }
}
