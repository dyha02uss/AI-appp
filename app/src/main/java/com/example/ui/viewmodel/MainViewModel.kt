package com.example.ui.viewmodel

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.NalabeScreenshotAnalyzer
import com.example.data.backup.BackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.DayEntryEntity
import com.example.data.db.ScheduleRuleEntity
import com.example.data.db.ShiftTypeEntity
import com.example.data.prefs.AppPreferences
import com.example.data.prefs.CalendarFontSize
import com.example.data.prefs.CurrencyOption
import com.example.data.prefs.IncomeMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.UserPreferencesRepository
import com.example.data.repository.ShiftRepository
import com.example.domain.AdditionalIncomeCodec
import com.example.domain.AdditionalIncomeItem
import com.example.domain.Formatters
import com.example.domain.ScheduleCalculator
import com.example.widget.ShiftWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

sealed interface LocalMutationEvent {
  data class ShiftTypeSaved(val entity: ShiftTypeEntity) : LocalMutationEvent

  data class ShiftTypeDeleted(val id: Long) : LocalMutationEvent

  data class ScheduleRuleSaved(val entity: ScheduleRuleEntity) : LocalMutationEvent

  data class ScheduleRuleDeleted(val id: Long) : LocalMutationEvent

  data class DayEntrySaved(val entity: DayEntryEntity) : LocalMutationEvent

  data class DayEntryDeleted(val epochDay: Long) : LocalMutationEvent

  data class PreferencesUpdated(val preferences: AppPreferences) : LocalMutationEvent

  data object FullSyncRequested : LocalMutationEvent
}

data class ScreenshotImportItem(
  val dayOfMonth: Int,
  val amountInput: String,
  val hours: Double? = null,
  val shiftLabel: String = "",
  val selected: Boolean = true,
)

sealed interface ScreenshotImportState {
  data object Idle : ScreenshotImportState

  data object Analyzing : ScreenshotImportState

  data class Preview(
    val targetYearMonth: YearMonth,
    val detectedFromScreenshot: Boolean,
    val items: List<ScreenshotImportItem>,
    val markWorkingShiftIfMissing: Boolean = true,
  ) : ScreenshotImportState

  data class Error(val message: String) : ScreenshotImportState
}

data class MainUiState(
  val isLoading: Boolean = true,
  val preferences: AppPreferences = AppPreferences(),
  val shiftTypes: List<ShiftTypeEntity> = emptyList(),
  val shiftTypesById: Map<Long, ShiftTypeEntity> = emptyMap(),
  val scheduleRules: List<ScheduleRuleEntity> = emptyList(),
  val entriesByEpochDay: Map<Long, DayEntryEntity> = emptyMap(),
  val currentMonth: YearMonth = YearMonth.now(),
  val selectedDateForSheet: LocalDate? = null,
  val selectedAnalyticsYear: Int = LocalDate.now().year,
)

class MainViewModel(
  private val appContext: Context,
  private val shiftRepository: ShiftRepository,
  private val preferencesRepository: UserPreferencesRepository,
  private val backupManager: BackupManager = BackupManager(),
  private val nalabeScreenshotAnalyzer: NalabeScreenshotAnalyzer = NalabeScreenshotAnalyzer(),
) : ViewModel() {

  private val currentMonthFlow = MutableStateFlow(YearMonth.now())
  private val selectedDateSheetFlow = MutableStateFlow<LocalDate?>(null)
  private val selectedAnalyticsYearFlow = MutableStateFlow(LocalDate.now().year)
  private val initializedFlow = MutableStateFlow(false)

  private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

  private val _mutationEvents = MutableSharedFlow<LocalMutationEvent>(extraBufferCapacity = 32)
  val mutationEvents: SharedFlow<LocalMutationEvent> = _mutationEvents.asSharedFlow()

  private val _screenshotImportState =
    MutableStateFlow<ScreenshotImportState>(ScreenshotImportState.Idle)
  val screenshotImportState: StateFlow<ScreenshotImportState> = _screenshotImportState
  private var screenshotAnalyzeJob: Job? = null

  init {
    viewModelScope.launch {
      shiftRepository.ensureDefaultShiftTypes()
      initializedFlow.value = true
      ShiftWidgetProvider.requestUpdate(appContext)
    }
  }

  private val navStateFlow =
    combine(currentMonthFlow, selectedDateSheetFlow, selectedAnalyticsYearFlow, initializedFlow) {
      month,
      sheetDate,
      analyticsYear,
      initialized ->
      NavUiState(month, sheetDate, analyticsYear, initialized)
    }

  val uiState: StateFlow<MainUiState> =
    combine(
        preferencesRepository.preferencesFlow,
        shiftRepository.shiftTypes,
        shiftRepository.scheduleRules,
        shiftRepository.dayEntries,
        navStateFlow,
      ) { prefs, shiftTypes, rules, entries, nav ->
        MainUiState(
          isLoading = !nav.initialized,
          preferences = prefs,
          shiftTypes = shiftTypes,
          shiftTypesById = shiftTypes.associateBy { it.id },
          scheduleRules = rules,
          entriesByEpochDay = entries.associateBy { it.epochDay },
          currentMonth = nav.currentMonth,
          selectedDateForSheet = nav.selectedDateForSheet,
          selectedAnalyticsYear = nav.selectedAnalyticsYear,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(),
      )

  fun showMessage(message: String) {
    _snackbarEvents.tryEmit(message)
  }

  fun selectMonth(yearMonth: YearMonth) {
    currentMonthFlow.value = yearMonth
  }

  fun jumpToToday() {
    currentMonthFlow.value = YearMonth.now()
  }

  fun openDaySheet(date: LocalDate) {
    selectedDateSheetFlow.value = date
  }

  fun closeDaySheet() {
    selectedDateSheetFlow.value = null
  }

  fun saveDayEntry(
    date: LocalDate,
    overrideShiftTypeId: Long?,
    isExplicitlyNoShift: Boolean,
    basePay: Double?,
    bonusPay: Double,
    actualHours: Double?,
    note: String,
    additionalIncomes: List<AdditionalIncomeItem> = emptyList(),
  ) {
    viewModelScope.launch {
      val saved =
        shiftRepository.upsertDayEntry(
          DayEntryEntity(
            epochDay = date.toEpochDay(),
            overrideShiftTypeId = overrideShiftTypeId,
            isExplicitlyNoShift = isExplicitlyNoShift,
            basePay = basePay,
            bonusPay = bonusPay,
            actualHours = actualHours,
            note = note.trim(),
            additionalIncomesJson = AdditionalIncomeCodec.encode(additionalIncomes),
          )
        )
      if (saved != null) {
        _mutationEvents.tryEmit(LocalMutationEvent.DayEntrySaved(saved))
      } else {
        _mutationEvents.tryEmit(LocalMutationEvent.DayEntryDeleted(date.toEpochDay()))
      }
      selectedDateSheetFlow.value = null
      ShiftWidgetProvider.requestUpdate(appContext)
      _snackbarEvents.tryEmit("День сохранён")
    }
  }

  fun clearDayEntry(date: LocalDate) {
    viewModelScope.launch {
      shiftRepository.deleteDayEntry(date.toEpochDay())
      _mutationEvents.tryEmit(LocalMutationEvent.DayEntryDeleted(date.toEpochDay()))
      selectedDateSheetFlow.value = null
      ShiftWidgetProvider.requestUpdate(appContext)
      _snackbarEvents.tryEmit("Запись за день очищена")
    }
  }

  fun saveShiftType(shiftType: ShiftTypeEntity) {
    viewModelScope.launch {
      val saved = shiftRepository.saveShiftType(shiftType)
      _mutationEvents.tryEmit(LocalMutationEvent.ShiftTypeSaved(saved))
      ShiftWidgetProvider.requestUpdate(appContext)
      _snackbarEvents.tryEmit("Тип смены «${saved.name}» сохранён")
    }
  }

  fun deleteShiftType(id: Long) {
    viewModelScope.launch {
      shiftRepository.deleteShiftType(id)
      _mutationEvents.tryEmit(LocalMutationEvent.ShiftTypeDeleted(id))
      ShiftWidgetProvider.requestUpdate(appContext)
      _snackbarEvents.tryEmit("Тип смены удалён")
    }
  }

  fun applyScheduleRule(name: String, startDate: LocalDate, patternIds: List<Long>) {
    if (patternIds.isEmpty()) return
    viewModelScope.launch {
      val cleanName = name.trim().ifEmpty { "График (${patternIds.size} дн.)" }
      val saved =
        shiftRepository.addScheduleRule(
          ScheduleRuleEntity(
            name = cleanName,
            startDateEpochDay = startDate.toEpochDay(),
            patternShiftTypeIdsCsv = patternIds.joinToString(","),
          )
        )
      _mutationEvents.tryEmit(LocalMutationEvent.ScheduleRuleSaved(saved))
      ShiftWidgetProvider.requestUpdate(appContext)
      _snackbarEvents.tryEmit("График применён с ${Formatters.formatShortDate(startDate)}")
    }
  }

  fun deleteScheduleRule(id: Long) {
    viewModelScope.launch {
      shiftRepository.deleteScheduleRule(id)
      _mutationEvents.tryEmit(LocalMutationEvent.ScheduleRuleDeleted(id))
      ShiftWidgetProvider.requestUpdate(appContext)
      _snackbarEvents.tryEmit("Правило графика удалено")
    }
  }

  fun selectAnalyticsYear(year: Int) {
    selectedAnalyticsYearFlow.value = year
  }

  fun setCurrency(currency: CurrencyOption) {
    viewModelScope.launch {
      preferencesRepository.setCurrency(currency)
      val updated = preferencesRepository.preferencesFlow.first()
      _mutationEvents.tryEmit(LocalMutationEvent.PreferencesUpdated(updated))
      ShiftWidgetProvider.requestUpdate(appContext)
    }
  }

  fun setThemeMode(themeMode: ThemeMode) {
    viewModelScope.launch {
      preferencesRepository.setThemeMode(themeMode)
      val updated = preferencesRepository.preferencesFlow.first()
      _mutationEvents.tryEmit(LocalMutationEvent.PreferencesUpdated(updated))
    }
  }

  fun setIncomeMode(incomeMode: IncomeMode) {
    viewModelScope.launch {
      preferencesRepository.setIncomeMode(incomeMode)
      val updated = preferencesRepository.preferencesFlow.first()
      _mutationEvents.tryEmit(LocalMutationEvent.PreferencesUpdated(updated))
      ShiftWidgetProvider.requestUpdate(appContext)
    }
  }

  fun setWidgetBackgroundAlpha(alphaPercent: Int) {
    viewModelScope.launch {
      preferencesRepository.setWidgetBackgroundAlpha(alphaPercent)
      ShiftWidgetProvider.requestUpdate(appContext)
    }
  }

  fun setShowWeekNumbers(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setShowWeekNumbers(enabled) }
  }

  fun setShowHolidays(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setShowHolidays(enabled)
      ShiftWidgetProvider.requestUpdate(appContext)
    }
  }

  fun setHighlightSaturday(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setHighlightSaturday(enabled)
      ShiftWidgetProvider.requestUpdate(appContext)
    }
  }

  fun setHighlightSunday(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setHighlightSunday(enabled)
      ShiftWidgetProvider.requestUpdate(appContext)
    }
  }

  fun setCalendarFontSize(fontSize: CalendarFontSize) {
    viewModelScope.launch {
      preferencesRepository.setCalendarFontSize(fontSize)
      ShiftWidgetProvider.requestUpdate(appContext)
    }
  }

  fun setCellFillPercent(percent: Int) {
    viewModelScope.launch { preferencesRepository.setCellFillPercent(percent) }
  }

  fun setCalendarElementCount(count: Int) {
    viewModelScope.launch {
      preferencesRepository.setCalendarElementCount(count.coerceIn(2, 5))
      ShiftWidgetProvider.requestUpdate(appContext)
    }
  }

  fun exportBackupToUri(contentResolver: ContentResolver, uri: Uri) {
    viewModelScope.launch {
      try {
        val json =
          withContext(Dispatchers.IO) {
            val prefs = preferencesRepository.preferencesFlow.first()
            val (types, rules, entries) = shiftRepository.snapshotForBackup()
            backupManager.serialize(prefs, types, rules, entries)
          }
        withContext(Dispatchers.IO) {
          contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(json.toByteArray(Charsets.UTF_8))
          } ?: error("Не удалось открыть файл для записи")
        }
        _snackbarEvents.tryEmit("Резервная копия успешно экспортирована")
      } catch (e: Exception) {
        _snackbarEvents.tryEmit("Ошибка экспорта: ${e.localizedMessage ?: "неизвестно"}")
      }
    }
  }

  fun importBackupFromUri(contentResolver: ContentResolver, uri: Uri) {
    viewModelScope.launch {
      try {
        val parsed =
          withContext(Dispatchers.IO) {
            val json =
              contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
              } ?: error("Не удалось прочитать файл")
            backupManager.deserialize(json)
          }
        shiftRepository.restoreFromBackup(parsed)
        preferencesRepository.applyPreferences(parsed.preferences)
        _mutationEvents.tryEmit(LocalMutationEvent.FullSyncRequested)
        ShiftWidgetProvider.requestUpdate(appContext)
        _snackbarEvents.tryEmit(
          "Восстановлено: ${parsed.shiftTypes.size} типов смен, ${parsed.dayEntries.size} записей"
        )
      } catch (e: Exception) {
        _snackbarEvents.tryEmit("Ошибка импорта: ${e.localizedMessage ?: "неверный формат JSON"}")
      }
    }
  }

  fun analyzeNalabeScreenshot(
    contentResolver: ContentResolver,
    uri: Uri,
    fallbackYearMonth: YearMonth = YearMonth.now().minusMonths(1),
  ) {
    screenshotAnalyzeJob?.cancel()
    _screenshotImportState.value = ScreenshotImportState.Analyzing
    screenshotAnalyzeJob =
      viewModelScope.launch {
        try {
          val parsed =
            nalabeScreenshotAnalyzer.analyzeScreenshot(
              contentResolver = contentResolver,
              imageUri = uri,
              fallbackYearMonth = fallbackYearMonth,
            )
          val items =
            parsed.days.map { day ->
              val formattedAmount =
                if (day.amount % 1.0 == 0.0) day.amount.toLong().toString()
                else String.format(java.util.Locale.US, "%.2f", day.amount)
              ScreenshotImportItem(
                dayOfMonth = day.dayOfMonth,
                amountInput = formattedAmount,
                hours = day.hours,
                shiftLabel = day.shiftLabel,
                selected = true,
              )
            }
          _screenshotImportState.value =
            ScreenshotImportState.Preview(
              targetYearMonth = parsed.targetYearMonth,
              detectedFromScreenshot = parsed.detectedFromScreenshot,
              items = items,
              markWorkingShiftIfMissing = true,
            )
        } catch (ce: CancellationException) {
          throw ce
        } catch (e: Exception) {
          _screenshotImportState.value =
            ScreenshotImportState.Error(
              e.localizedMessage ?: "Не удалось распознать скриншот"
            )
        }
      }
  }

  fun updateScreenshotImportMonth(yearMonth: YearMonth) {
    val current = _screenshotImportState.value as? ScreenshotImportState.Preview ?: return
    _screenshotImportState.value = current.copy(targetYearMonth = yearMonth)
  }

  fun toggleScreenshotImportItem(dayOfMonth: Int) {
    val current = _screenshotImportState.value as? ScreenshotImportState.Preview ?: return
    _screenshotImportState.value =
      current.copy(
        items =
          current.items.map { item ->
            if (item.dayOfMonth == dayOfMonth) item.copy(selected = !item.selected) else item
          }
      )
  }

  fun updateScreenshotImportAmount(dayOfMonth: Int, newInput: String) {
    val current = _screenshotImportState.value as? ScreenshotImportState.Preview ?: return
    val sanitized = newInput.filter { it.isDigit() || it == '.' || it == ',' }
    _screenshotImportState.value =
      current.copy(
        items =
          current.items.map { item ->
            if (item.dayOfMonth == dayOfMonth) item.copy(amountInput = sanitized) else item
          }
      )
  }

  fun toggleScreenshotMarkWorkingShift(enabled: Boolean) {
    val current = _screenshotImportState.value as? ScreenshotImportState.Preview ?: return
    _screenshotImportState.value = current.copy(markWorkingShiftIfMissing = enabled)
  }

  fun dismissScreenshotImport() {
    screenshotAnalyzeJob?.cancel()
    screenshotAnalyzeJob = null
    _screenshotImportState.value = ScreenshotImportState.Idle
  }

  fun applyScreenshotImport() {
    val preview = _screenshotImportState.value as? ScreenshotImportState.Preview ?: return
    viewModelScope.launch {
      val shiftTypes = shiftRepository.getShiftTypesOnce()
      val shiftTypesById = shiftTypes.associateBy { it.id }
      val rules = shiftRepository.getScheduleRulesOnce()
      val existingEntries = shiftRepository.getAllDayEntriesOnce().associateBy { it.epochDay }
      val defaultWorkingShift =
        shiftTypes.firstOrNull { it.shortCode == "Д" && it.isWorkingShift }
          ?: shiftTypes.firstOrNull { it.isWorkingShift }

      val maxDay = preview.targetYearMonth.lengthOfMonth()
      var appliedCount = 0
      var totalSum = 0.0

      preview.items.forEach { item ->
        if (!item.selected || item.dayOfMonth !in 1..maxDay) return@forEach
        val amount = item.amountInput.replace(',', '.').toDoubleOrNull() ?: return@forEach
        if (amount <= 0.0) return@forEach

        val date = preview.targetYearMonth.atDay(item.dayOfMonth)
        val existing = existingEntries[date.toEpochDay()]
        val scheduled = ScheduleCalculator.resolveScheduledShift(date, rules, shiftTypesById)

        val matchedShiftFromLabel =
          item.shiftLabel.trim().takeIf { it.isNotEmpty() }?.let { label ->
            shiftTypes.firstOrNull {
              it.name.equals(label, ignoreCase = true) ||
                it.shortCode.equals(label, ignoreCase = true)
            }
          }

        val resolvedOverrideShiftId =
          when {
            existing?.overrideShiftTypeId != null -> existing.overrideShiftTypeId
            matchedShiftFromLabel != null &&
              matchedShiftFromLabel.id != scheduled?.id -> matchedShiftFromLabel.id
            preview.markWorkingShiftIfMissing &&
              (scheduled == null || !scheduled.isWorkingShift) -> defaultWorkingShift?.id
            else -> null
          }

        val saved =
          shiftRepository.upsertDayEntry(
            DayEntryEntity(
              epochDay = date.toEpochDay(),
              overrideShiftTypeId = resolvedOverrideShiftId,
              isExplicitlyNoShift = false,
              basePay = amount,
              bonusPay = 0.0,
              actualHours = item.hours?.takeIf { it > 0.0 } ?: existing?.actualHours,
              note = existing?.note.orEmpty(),
              additionalIncomesJson = existing?.additionalIncomesJson.orEmpty(),
            )
          )
        if (saved != null) {
          _mutationEvents.tryEmit(LocalMutationEvent.DayEntrySaved(saved))
          appliedCount++
          totalSum += amount
        }
      }

      _screenshotImportState.value = ScreenshotImportState.Idle
      if (appliedCount > 0) {
        currentMonthFlow.value = preview.targetYearMonth
        selectedAnalyticsYearFlow.value = preview.targetYearMonth.year
        ShiftWidgetProvider.requestUpdate(appContext)
        val currencySymbol = preferencesRepository.preferencesFlow.first().currency.symbol
        _snackbarEvents.tryEmit(
          "Внесено $appliedCount дн. (${Formatters.formatMonthYear(preview.targetYearMonth)}): ${Formatters.formatMoney(totalSum, currencySymbol)}"
        )
      }
    }
  }

  private data class NavUiState(
    val currentMonth: YearMonth,
    val selectedDateForSheet: LocalDate?,
    val selectedAnalyticsYear: Int,
    val initialized: Boolean,
  )

  class Factory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      val appContext = context.applicationContext
      val db = AppDatabase.getInstance(appContext)
      val shiftRepo = ShiftRepository(db)
      val prefsRepo = UserPreferencesRepository(appContext)
      return MainViewModel(appContext, shiftRepo, prefsRepo) as T
    }
  }
}
