package com.example.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.cloud.attemptAutoSignIn
import com.example.data.cloud.signOutWithCleanup
import com.example.data.db.AppDatabase
import com.example.data.prefs.UserPreferencesRepository
import com.example.domain.ScheduleCalculator
import com.example.ui.components.ScreenshotImportDialog
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.DayEditBottomSheet
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.CloudSyncStatus
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.widget.ShiftWidgetProvider
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

enum class AppDestination(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  CALENDAR("calendar", "Календарь", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
  SCHEDULE("schedule", "График", Icons.Filled.EventRepeat, Icons.Outlined.EventRepeat),
  ANALYTICS("analytics", "Доходы", Icons.Filled.BarChart, Icons.Outlined.BarChart),
  SETTINGS("settings", "Настройки", Icons.Filled.Settings, Icons.Outlined.Settings),
}

@Composable
fun SmenyAppRoot(viewModel: MainViewModel) {
  val context = LocalContext.current
  val appContext = context.applicationContext
  val coroutineScope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  LaunchedEffect(Unit) {
    attemptAutoSignIn(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = { currentUser = Firebase.auth.currentUser },
      onUnauthenticated = {},
      scope = coroutineScope,
    )
  }

  val user = currentUser
  if (user != null) {
    val uid = user.uid
    key(uid) {
      val cloudSyncViewModel: CloudSyncViewModel =
        viewModel(
          key = uid,
          factory =
            CloudSyncViewModel.Factory(
              databaseId = appContext.getString(R.string.firestore_database_id),
              db = AppDatabase.getInstance(appContext),
              prefsRepo = UserPreferencesRepository(appContext),
              currentUserId = uid,
              onRemoteDataApplied = { ShiftWidgetProvider.requestUpdate(appContext) },
            ),
        )
      val syncStatus by cloudSyncViewModel.syncStatus.collectAsStateWithLifecycle()

      LaunchedEffect(cloudSyncViewModel) {
        viewModel.mutationEvents.collect { event ->
          cloudSyncViewModel.handleLocalMutation(event)
        }
      }

      SmenyScaffoldContent(
        viewModel = viewModel,
        authUser = user,
        syncStatus = syncStatus,
        onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        onSyncNow = { cloudSyncViewModel.syncNow() },
        onSignOut = {
          signOutWithCleanup(
            credentialManager = credentialManager,
            scope = coroutineScope,
            onBeforeAuthSignOut = { cloudSyncViewModel.stopListenersForSignOut() },
            onSignOutComplete = {
              currentUser = null
              viewModel.showMessage("Вы вышли из аккаунта Google")
            },
          )
        },
      )
    }
  } else {
    SmenyScaffoldContent(
      viewModel = viewModel,
      authUser = null,
      syncStatus = null,
      onAuthSuccess = { currentUser = Firebase.auth.currentUser },
      onSyncNow = {},
      onSignOut = {},
    )
  }
}

@Composable
private fun SmenyScaffoldContent(
  viewModel: MainViewModel,
  authUser: FirebaseUser?,
  syncStatus: CloudSyncStatus?,
  onAuthSuccess: () -> Unit,
  onSyncNow: () -> Unit,
  onSignOut: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val screenshotImportState by viewModel.screenshotImportState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }

  val screenshotPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
      if (uri != null) {
        viewModel.analyzeNalabeScreenshot(
          contentResolver = context.applicationContext.contentResolver,
          uri = uri,
          fallbackYearMonth = uiState.currentMonth.let {
            if (it == java.time.YearMonth.now()) it.minusMonths(1) else it
          },
        )
      }
    }

  val launchScreenshotPicker: () -> Unit = {
    screenshotPickerLauncher.launch(
      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )
  }

  LaunchedEffect(viewModel) {
    viewModel.snackbarEvents.collect { message ->
      snackbarHostState.showSnackbar(message)
    }
  }

  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination

  fun navigateToTab(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useNavigationRail) {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
          ) {
            AppDestination.entries.forEach { dest ->
              val selected =
                currentDestination?.hierarchy?.any { it.route == dest.route } == true
              NavigationBarItem(
                selected = selected,
                onClick = { navigateToTab(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                  )
                },
                label = {
                  Text(
                    text = dest.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                modifier = Modifier.testTag("nav_${dest.route}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier =
          Modifier.fillMaxSize()
            .padding(innerPadding)
            .statusBarsPadding()
      ) {
        if (useNavigationRail) {
          NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
            AppDestination.entries.forEach { dest ->
              val selected =
                currentDestination?.hierarchy?.any { it.route == dest.route } == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateToTab(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                  )
                },
                label = { Text(dest.label) },
                modifier = Modifier.testTag("nav_${dest.route}"),
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = AppDestination.CALENDAR.route,
          modifier = Modifier.weight(1f).fillMaxSize(),
        ) {
          composable(AppDestination.CALENDAR.route) {
            CalendarScreen(
              uiState = uiState,
              onSelectMonth = viewModel::selectMonth,
              onJumpToToday = viewModel::jumpToToday,
              onDayClick = viewModel::openDaySheet,
              onNavigateToSchedule = { navigateToTab(AppDestination.SCHEDULE.route) },
            )
          }
          composable(AppDestination.SCHEDULE.route) {
            ScheduleScreen(
              uiState = uiState,
              onApplyRule = viewModel::applyScheduleRule,
              onDeleteRule = viewModel::deleteScheduleRule,
              onSaveShiftType = viewModel::saveShiftType,
              onDeleteShiftType = viewModel::deleteShiftType,
            )
          }
          composable(AppDestination.ANALYTICS.route) {
            AnalyticsScreen(
              uiState = uiState,
              onSelectYear = viewModel::selectAnalyticsYear,
              onOpenMonthInCalendar = { yearMonth ->
                viewModel.selectMonth(yearMonth)
                navigateToTab(AppDestination.CALENDAR.route)
              },
            )
          }
          composable(AppDestination.SETTINGS.route) {
            SettingsScreen(
              uiState = uiState,
              authUser = authUser,
              syncStatus = syncStatus,
              onAuthSuccess = {
                onAuthSuccess()
                viewModel.showMessage("Аккаунт Google подключён — синхронизация активна")
              },
              onSyncNow = onSyncNow,
              onSignOut = onSignOut,
              onSelectCurrency = viewModel::setCurrency,
              onSelectTheme = viewModel::setThemeMode,
              onSelectIncomeMode = viewModel::setIncomeMode,
              onSelectWidgetAlpha = viewModel::setWidgetBackgroundAlpha,
              onToggleWeekNumbers = viewModel::setShowWeekNumbers,
              onToggleHolidays = viewModel::setShowHolidays,
              onToggleHighlightSaturday = viewModel::setHighlightSaturday,
              onToggleHighlightSunday = viewModel::setHighlightSunday,
              onSelectCalendarFontSize = viewModel::setCalendarFontSize,
              onSelectCellFillPercent = viewModel::setCellFillPercent,
              onSelectCalendarElementCount = viewModel::setCalendarElementCount,
              onExportBackup = viewModel::exportBackupToUri,
              onImportBackup = viewModel::importBackupFromUri,
              onPickSalaryScreenshot = launchScreenshotPicker,
            )
          }
        }
      }
    }
  }

  // Day Edit ModalBottomSheet
  val sheetDate = uiState.selectedDateForSheet
  if (sheetDate != null) {
    val resolvedDay =
      remember(
        sheetDate,
        uiState.scheduleRules,
        uiState.shiftTypesById,
        uiState.entriesByEpochDay,
        uiState.preferences.incomeMode,
      ) {
        ScheduleCalculator.resolveDay(
          targetDate = sheetDate,
          rules = uiState.scheduleRules,
          shiftTypesById = uiState.shiftTypesById,
          entriesByEpochDay = uiState.entriesByEpochDay,
          incomeMode = uiState.preferences.incomeMode,
        )
      }

    DayEditBottomSheet(
      resolvedDay = resolvedDay,
      shiftTypes = uiState.shiftTypes,
      currency = uiState.preferences.currency,
      incomeMode = uiState.preferences.incomeMode,
      showHolidays = uiState.preferences.showHolidays,
      calendarElementCount = uiState.preferences.calendarElementCount,
      onDismiss = viewModel::closeDaySheet,
      onSave = viewModel::saveDayEntry,
      onClearEntry = viewModel::clearDayEntry,
    )
  }

  ScreenshotImportDialog(
    state = screenshotImportState,
    currencySymbol = uiState.preferences.currency.symbol,
    onChangeYearMonth = viewModel::updateScreenshotImportMonth,
    onToggleItem = viewModel::toggleScreenshotImportItem,
    onUpdateAmount = viewModel::updateScreenshotImportAmount,
    onToggleMarkWorkingShift = viewModel::toggleScreenshotMarkWorkingShift,
    onConfirmApply = viewModel::applyScreenshotImport,
    onDismiss = viewModel::dismissScreenshotImport,
  )
}
