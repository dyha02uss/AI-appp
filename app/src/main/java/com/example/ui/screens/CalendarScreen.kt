package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.prefs.AppPreferences
import com.example.data.prefs.CalendarFontSize
import com.example.domain.Formatters
import com.example.domain.ResolvedDay
import com.example.domain.RussianHolidays
import com.example.domain.ScheduleCalculator
import com.example.domain.buildCalendarCellPills
import com.example.ui.components.MonthYearPickerDialog
import com.example.ui.components.OneUiCard
import com.example.ui.theme.ExtraIncomeDark
import com.example.ui.theme.ExtraIncomeLight
import com.example.ui.theme.TodayHighlightDark
import com.example.ui.theme.TodayHighlightLight
import com.example.ui.viewmodel.MainUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields

private const val START_YEAR = 2015
private const val TOTAL_MONTHS = 360 // 2015..2044 (30 years)

private fun YearMonth.toMonthIndex(): Int =
  ((year - START_YEAR) * 12 + (monthValue - 1)).coerceIn(0, TOTAL_MONTHS - 1)

private fun monthIndexToYearMonth(index: Int): YearMonth {
  val clamped = index.coerceIn(0, TOTAL_MONTHS - 1)
  val year = START_YEAR + clamped / 12
  val month = (clamped % 12) + 1
  return YearMonth.of(year, month)
}

@Composable
fun CalendarScreen(
  uiState: MainUiState,
  onSelectMonth: (YearMonth) -> Unit,
  onJumpToToday: () -> Unit,
  onDayClick: (LocalDate) -> Unit,
  onNavigateToSchedule: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState =
    rememberLazyListState(initialFirstVisibleItemIndex = uiState.currentMonth.toMonthIndex())
  val coroutineScope = rememberCoroutineScope()

  var showMonthYearPicker by remember { mutableStateOf(false) }
  var isSummaryExpanded by rememberSaveable { mutableStateOf(false) }
  var lastProgrammaticTarget by remember { mutableStateOf<YearMonth?>(null) }

  // Determine currently focused month from scroll position
  val visibleMonth by remember {
    derivedStateOf {
      val layoutInfo = listState.layoutInfo
      val firstVisible = layoutInfo.visibleItemsInfo.firstOrNull()
      if (firstVisible != null && firstVisible.offset < -firstVisible.size / 2) {
        val nextIdx = (firstVisible.index + 1).coerceAtMost(TOTAL_MONTHS - 1)
        monthIndexToYearMonth(nextIdx)
      } else {
        monthIndexToYearMonth(listState.firstVisibleItemIndex)
      }
    }
  }

  // Sync scroll -> ViewModel
  LaunchedEffect(listState) {
    snapshotFlow { visibleMonth }
      .distinctUntilChanged()
      .collect { scrolledMonth ->
        if (lastProgrammaticTarget != null && lastProgrammaticTarget == scrolledMonth) {
          lastProgrammaticTarget = null
        } else if (lastProgrammaticTarget == null && scrolledMonth != uiState.currentMonth) {
          onSelectMonth(scrolledMonth)
        }
      }
  }

  // Sync ViewModel -> scroll (from "Сегодня", MonthPicker, arrows, or Analytics tap)
  LaunchedEffect(uiState.currentMonth) {
    val targetIndex = uiState.currentMonth.toMonthIndex()
    if (visibleMonth != uiState.currentMonth) {
      lastProgrammaticTarget = uiState.currentMonth
      val distance = kotlin.math.abs(listState.firstVisibleItemIndex - targetIndex)
      if (distance <= 6) {
        listState.animateScrollToItem(targetIndex)
      } else {
        listState.scrollToItem(targetIndex)
      }
      lastProgrammaticTarget = null
    }
  }

  val today = remember { LocalDate.now() }
  val viewedMonth = visibleMonth
  val monthSummary =
    remember(
      viewedMonth,
      uiState.scheduleRules,
      uiState.shiftTypesById,
      uiState.entriesByEpochDay,
      uiState.preferences.incomeMode,
    ) {
      ScheduleCalculator.calculateMonthSummary(
        yearMonth = viewedMonth,
        rules = uiState.scheduleRules,
        shiftTypesById = uiState.shiftTypesById,
        entriesByEpochDay = uiState.entriesByEpochDay,
        incomeMode = uiState.preferences.incomeMode,
      )
    }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
    ) {
      // Sticky Top Month Header
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          IconButton(
            onClick = {
              val prevMonth = viewedMonth.minusMonths(1)
              onSelectMonth(prevMonth)
              coroutineScope.launch { listState.animateScrollToItem(prevMonth.toMonthIndex()) }
            },
            modifier = Modifier.testTag("prev_month_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
              contentDescription = "Предыдущий месяц",
            )
          }

          Surface(
            onClick = { showMonthYearPicker = true },
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            modifier = Modifier.testTag("month_year_selector"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            ) {
              Text(
                text = Formatters.formatMonthYear(viewedMonth),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
              )
              Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = "Выбрать месяц и год",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp).size(20.dp),
              )
            }
          }

          IconButton(
            onClick = {
              val nextMonth = viewedMonth.plusMonths(1)
              onSelectMonth(nextMonth)
              coroutineScope.launch { listState.animateScrollToItem(nextMonth.toMonthIndex()) }
            },
            modifier = Modifier.testTag("next_month_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = "Следующий месяц",
            )
          }
        }

        val isCurrentMonth = viewedMonth == YearMonth.from(today)
        FilledTonalButton(
          onClick = {
            onJumpToToday()
            coroutineScope.launch {
              listState.animateScrollToItem(YearMonth.from(today).toMonthIndex())
            }
          },
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor =
                if (!isCurrentMonth) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
              contentColor =
                if (!isCurrentMonth) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
          modifier = Modifier.height(40.dp).testTag("today_button"),
        ) {
          Text(
            text = "Сегодня",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      val prefs = uiState.preferences
      val isDarkBackground = MaterialTheme.colorScheme.background.luminance() < 0.5f
      val weekendRed = if (isDarkBackground) Color(0xFFF87171) else Color(0xFFDC2626)
      val weekdayFontSp =
        when (prefs.calendarFontSize) {
          CalendarFontSize.SMALL -> 11.sp
          CalendarFontSize.MEDIUM -> 12.sp
          CalendarFontSize.LARGE -> 13.sp
        }

      // Sticky Weekday Header (Mon - Sun)
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (prefs.showWeekNumbers) {
          Text(
            text = "№",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = (weekdayFontSp.value - 1f).sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(22.dp),
          )
        }
        Formatters.weekDaysShort.forEachIndexed { index, label ->
          val isHighlightedWeekend =
            (index == 5 && prefs.highlightSaturday) ||
              (index == 6 && prefs.highlightSunday)
          Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = weekdayFontSp),
            fontWeight = FontWeight.SemiBold,
            color =
              if (isHighlightedWeekend) weekendRed
              else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
          )
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

      // Continuous Vertical Scrolling Months
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("continuous_calendar_list"),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        items(
          count = TOTAL_MONTHS,
          key = { index -> index },
        ) { index ->
          val sectionMonth = monthIndexToYearMonth(index)
          ContinuousMonthSection(
            yearMonth = sectionMonth,
            today = today,
            uiState = uiState,
            onDayClick = onDayClick,
          )
        }
      }
    }

    // Floating Collapsible «Итоги» Overlay
    Box(
      modifier =
        Modifier.widthIn(max = 640.dp)
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 14.dp),
      contentAlignment = Alignment.BottomEnd,
    ) {
      AnimatedContent(
        targetState = isSummaryExpanded,
        transitionSpec = {
          (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
            scaleIn(initialScale = 0.92f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)))
            .togetherWith(
              fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                scaleOut(targetScale = 0.92f, animationSpec = spring(stiffness = Spring.StiffnessMedium))
            )
            .using(SizeTransform(clip = false))
        },
        label = "floating_summary_transition",
      ) { expanded ->
        if (!expanded) {
          // Collapsed Floating Pill
          Surface(
            onClick = { isSummaryExpanded = true },
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.testTag("summary_toggle_pill"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Analytics,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = "Итоги",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "·",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text =
                  Formatters.formatMoney(
                    monthSummary.totalIncome,
                    uiState.preferences.currency.symbol,
                  ),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
              )
              Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = "Развернуть итоги",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        } else {
          // Expanded Floating Summary Card
          Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("floating_summary_card"),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { isSummaryExpanded = false },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Analytics,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Text(
                    text = "Итоги · ${Formatters.formatMonthYear(viewedMonth)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                  )
                }
                Surface(
                  onClick = { isSummaryExpanded = false },
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  modifier = Modifier.testTag("summary_collapse_button"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = "Свернуть",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                      imageVector = Icons.Filled.KeyboardArrowDown,
                      contentDescription = "Свернуть итоги",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                SummaryMetricTile(
                  icon = Icons.Outlined.WorkOutline,
                  label = "Смен",
                  value = monthSummary.shiftsWorked.toString(),
                  accentColor = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.weight(1f),
                )
                SummaryMetricTile(
                  icon = Icons.Outlined.AccessTime,
                  label = "Часы",
                  value = Formatters.formatHours(monthSummary.totalHours),
                  accentColor = MaterialTheme.colorScheme.tertiary,
                  modifier = Modifier.weight(1f),
                )
                SummaryMetricTile(
                  icon = Icons.Outlined.AccountBalanceWallet,
                  label = "Доход",
                  value =
                    Formatters.formatMoney(
                      monthSummary.totalIncome,
                      uiState.preferences.currency.symbol,
                    ),
                  accentColor = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.weight(1.35f),
                )
              }

              if (uiState.scheduleRules.isEmpty()) {
                Button(
                  onClick = {
                    isSummaryExpanded = false
                    onNavigateToSchedule()
                  },
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.fillMaxWidth().testTag("empty_setup_schedule_button"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.EventRepeat,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp).size(18.dp),
                  )
                  Text("Настроить график смен")
                }
              }
            }
          }
        }
      }
    }
  }

  if (showMonthYearPicker) {
    MonthYearPickerDialog(
      initialYearMonth = viewedMonth,
      onDismiss = { showMonthYearPicker = false },
      onConfirm = { picked ->
        showMonthYearPicker = false
        onSelectMonth(picked)
        coroutineScope.launch { listState.scrollToItem(picked.toMonthIndex()) }
      },
    )
  }
}

@Composable
private fun ContinuousMonthSection(
  yearMonth: YearMonth,
  today: LocalDate,
  uiState: MainUiState,
  onDayClick: (LocalDate) -> Unit,
) {
  val isCurrentMonth = yearMonth == YearMonth.from(today)

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Month Section Header
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = Formatters.formatMonthYear(yearMonth),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color =
          if (isCurrentMonth) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onBackground,
      )
      if (isCurrentMonth) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
        ) {
          Text(
            text = "Текущий",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }
    }

    OneUiCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
      Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
        MonthGrid(
          yearMonth = yearMonth,
          today = today,
          uiState = uiState,
          onDayClick = onDayClick,
        )
      }
    }
  }
}

@Composable
private fun MonthGrid(
  yearMonth: YearMonth,
  today: LocalDate,
  uiState: MainUiState,
  onDayClick: (LocalDate) -> Unit,
) {
  val prefs = uiState.preferences
  val firstDayOfMonth = yearMonth.atDay(1)
  val leadingEmptyDays = (firstDayOfMonth.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
  val daysInMonth = yearMonth.lengthOfMonth()
  val totalCells = leadingEmptyDays + daysInMonth
  val rowCount = (totalCells + 6) / 7

  val baseCellHeight =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> 64.dp
      CalendarFontSize.MEDIUM -> 72.dp
      CalendarFontSize.LARGE -> 80.dp
    }
  val weekNumSizeSp =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> 9.5.sp
      CalendarFontSize.MEDIUM -> 10.5.sp
      CalendarFontSize.LARGE -> 11.5.sp
    }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    for (row in 0 until rowCount) {
      val rowMondayDate = firstDayOfMonth.plusDays((row * 7 - leadingEmptyDays).toLong())
      val isoWeekNumber = rowMondayDate.get(WeekFields.ISO.weekOfWeekBasedYear())

      val rowResolvedDays =
        (0 until 7).map { col ->
          val cellIndex = row * 7 + col
          val dayNumber = cellIndex - leadingEmptyDays + 1
          if (dayNumber in 1..daysInMonth) {
            val date = yearMonth.atDay(dayNumber)
            ScheduleCalculator.resolveDay(
              targetDate = date,
              rules = uiState.scheduleRules,
              shiftTypesById = uiState.shiftTypesById,
              entriesByEpochDay = uiState.entriesByEpochDay,
              incomeMode = prefs.incomeMode,
            )
          } else {
            null
          }
        }
      val maxPillsInRow =
        rowResolvedDays.maxOfOrNull { resolved ->
          if (resolved == null) 0
          else {
            buildCalendarCellPills(
              mainEarnings = resolved.mainEarnings,
              additionalIncomes = resolved.additionalIncomes,
              maxElements = prefs.calendarElementCount,
            ).size
          }
        } ?: 0
      val rowHeight = baseCellHeight + ((maxPillsInRow - 1).coerceAtLeast(0) * 16).dp

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (prefs.showWeekNumbers) {
          Box(
            modifier = Modifier.width(22.dp).height(rowHeight),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = isoWeekNumber.toString(),
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = weekNumSizeSp,
                fontFeatureSettings = "tnum",
              ),
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
              textAlign = TextAlign.Center,
            )
          }
        }
        for (col in 0 until 7) {
          val resolved = rowResolvedDays[col]
          if (resolved != null) {
            DayCell(
              resolved = resolved,
              isToday = resolved.date == today,
              prefs = prefs,
              cellHeight = rowHeight,
              onClick = { onDayClick(resolved.date) },
              modifier = Modifier.weight(1f),
            )
          } else {
            Spacer(modifier = Modifier.weight(1f).height(rowHeight))
          }
        }
      }
    }
  }
}

@Composable
private fun DayCell(
  resolved: ResolvedDay,
  isToday: Boolean,
  prefs: AppPreferences,
  cellHeight: androidx.compose.ui.unit.Dp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shift = resolved.effectiveShift
  val fillAlpha = (prefs.cellFillPercent.coerceIn(0, 100) / 100f)
  val isDarkBackground = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val weekendRed = if (isDarkBackground) Color(0xFFF87171) else Color(0xFFDC2626)
  val extraIncomeColor = if (isDarkBackground) ExtraIncomeDark else ExtraIncomeLight

  val isRedWeekend =
    (resolved.date.dayOfWeek == DayOfWeek.SATURDAY && prefs.highlightSaturday) ||
      (resolved.date.dayOfWeek == DayOfWeek.SUNDAY && prefs.highlightSunday)
  val isHoliday = prefs.showHolidays && RussianHolidays.isHoliday(resolved.date)

  val dayNumSizeSp =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> 12.sp
      CalendarFontSize.MEDIUM -> 14.sp
      CalendarFontSize.LARGE -> 16.5.sp
    }

  val todayColor = if (isDarkBackground) TodayHighlightDark else TodayHighlightLight

  val baseBgColor =
    when {
      shift != null && fillAlpha > 0f -> Color(shift.colorHex).copy(alpha = fillAlpha)
      shift != null -> Color.Transparent
      else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
    }
  val bgColor =
    if (isToday) {
      todayColor.copy(alpha = if (shift != null && fillAlpha > 0f) 0.20f else 0.18f)
        .compositeOver(baseBgColor)
    } else {
      baseBgColor
    }
  val borderStroke =
    when {
      isToday -> BorderStroke(2.dp, todayColor)
      shift != null && fillAlpha == 0f -> BorderStroke(1.5.dp, Color(shift.colorHex))
      shift != null && resolved.isManualOverride -> BorderStroke(1.5.dp, Color(shift.colorHex))
      shift != null -> BorderStroke(1.dp, Color(shift.colorHex).copy(alpha = 0.45f))
      else -> null
    }

  val solidShiftTextContrast =
    if (shift != null && prefs.cellFillPercent >= 100) {
      if (Color(shift.colorHex).luminance() > 0.58f) Color(0xFF0F172A) else Color.White
    } else {
      null
    }

  val dayNumberColor =
    when {
      isToday -> Color.White
      solidShiftTextContrast != null -> {
        if ((isHoliday || isRedWeekend) && Color(shift!!.colorHex).luminance() > 0.65f) {
          Color(0xFFDC2626)
        } else {
          solidShiftTextContrast
        }
      }
      isHoliday || isRedWeekend -> weekendRed
      else -> MaterialTheme.colorScheme.onSurface
    }

  Column(
    modifier =
      modifier
        .height(cellHeight)
        .clip(RoundedCornerShape(13.dp))
        .background(bgColor)
        .then(if (borderStroke != null) Modifier.border(borderStroke, RoundedCornerShape(13.dp)) else Modifier)
        .clickable(onClick = onClick)
        .padding(start = 3.dp, end = 3.dp, top = 4.dp, bottom = 10.dp)
        .testTag("day_cell_${resolved.date}"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    // Top row: Day number + Holiday/Note dots
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 3.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          if (isToday) {
            Modifier
              .defaultMinSize(minWidth = 21.dp, minHeight = 18.dp)
              .clip(CircleShape)
              .background(todayColor)
              .padding(horizontal = 4.dp, vertical = 0.5.dp)
          } else {
            Modifier
          },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = resolved.date.dayOfMonth.toString(),
          style = MaterialTheme.typography.titleSmall.copy(
            fontSize = dayNumSizeSp,
            fontFeatureSettings = "tnum",
          ),
          fontWeight = if (isToday || isHoliday) FontWeight.ExtraBold else FontWeight.Bold,
          color = dayNumberColor,
        )
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (isHoliday) {
          Box(
            modifier =
              Modifier.size(6.dp)
                .clip(CircleShape)
                .background(
                  if (solidShiftTextContrast != null && Color(shift!!.colorHex).luminance() <= 0.65f) {
                    Color(0xFFFCA5A5)
                  } else {
                    weekendRed
                  }
                )
          )
        }
        if (resolved.hasNote) {
          Box(
            modifier =
              Modifier.size(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.tertiary)
          )
        }
      }
    }

    // Stacked earnings pills: main shift pay + additional incomes (highlighted in distinct violet)
    val cellPills =
      remember(resolved.mainEarnings, resolved.additionalIncomes, prefs.calendarElementCount) {
        buildCalendarCellPills(
          mainEarnings = resolved.mainEarnings,
          additionalIncomes = resolved.additionalIncomes,
          maxElements = prefs.calendarElementCount,
        )
      }

    if (cellPills.isNotEmpty()) {
      val sizeOffset =
        when (prefs.calendarFontSize) {
          CalendarFontSize.SMALL -> -1f
          CalendarFontSize.MEDIUM -> 0f
          CalendarFontSize.LARGE -> 1f
        }
      val multiCountPenalty = if (cellPills.size >= 3) -0.5f else 0f

      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 1.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        cellPills.forEach { pill ->
          val fullText = Formatters.formatFullCellMoney(pill.amount, prefs.currency.symbol)
          val baseSize =
            when {
              fullText.length >= 10 -> 7f
              fullText.length >= 8 -> 7.5f
              fullText.length >= 7 -> 8.5f
              else -> 9.5f
            }
          val fontSizeSp = (baseSize + sizeOffset + multiCountPenalty).coerceAtLeast(6.0f).sp
          val pillBgColor =
            when {
              pill.isExtra -> extraIncomeColor
              shift != null -> {
                val lift = if (prefs.cellFillPercent >= 100) 0.42f else 0.24f
                lerp(Color(shift.colorHex), Color.White, lift).copy(alpha = 0.92f)
              }
              else -> MaterialTheme.colorScheme.primary
            }
          val pillTextColor =
            when {
              pill.isExtra -> Color.White
              shift != null -> if (pillBgColor.luminance() > 0.58f) Color(0xFF0F172A) else Color.White
              else -> MaterialTheme.colorScheme.onPrimary
            }

          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(pillBgColor)
                .padding(horizontal = 2.dp, vertical = 1.5.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = fullText,
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = fontSizeSp,
                lineHeight = (fontSizeSp.value + 1.5f).sp,
                letterSpacing = (-0.3).sp,
                fontFeatureSettings = "tnum",
              ),
              fontWeight = FontWeight.Bold,
              color = pillTextColor,
              textAlign = TextAlign.Center,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }
    } else {
      Spacer(modifier = Modifier.height(15.dp))
    }
  }
}

@Composable
private fun SummaryMetricTile(
  icon: ImageVector,
  label: String,
  value: String,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
