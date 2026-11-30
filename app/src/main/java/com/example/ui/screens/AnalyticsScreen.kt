package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.Formatters
import com.example.domain.MonthSummary
import com.example.domain.ScheduleCalculator
import com.example.ui.components.OneUiCard
import com.example.ui.theme.ExtraIncomeDark
import com.example.ui.theme.ExtraIncomeLight
import com.example.ui.viewmodel.MainUiState
import java.time.Month
import java.time.YearMonth

@Composable
fun AnalyticsScreen(
  uiState: MainUiState,
  onSelectYear: (Int) -> Unit,
  onOpenMonthInCalendar: (YearMonth) -> Unit,
  modifier: Modifier = Modifier,
) {
  val year = uiState.selectedAnalyticsYear
  val currencySymbol = uiState.preferences.currency.symbol
  val isDarkBackground = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val extraIncomeColor = if (isDarkBackground) ExtraIncomeDark else ExtraIncomeLight

  val yearSummary =
    remember(
      year,
      uiState.scheduleRules,
      uiState.shiftTypesById,
      uiState.entriesByEpochDay,
      uiState.preferences.incomeMode,
    ) {
      ScheduleCalculator.calculateYearSummary(
        year = year,
        rules = uiState.scheduleRules,
        shiftTypesById = uiState.shiftTypesById,
        entriesByEpochDay = uiState.entriesByEpochDay,
        incomeMode = uiState.preferences.incomeMode,
      )
    }

  var highlightedMonthIndex by remember(year) { mutableIntStateOf(-1) }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.widthIn(max = 640.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Header + Year Selector
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Доходы",
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
        )

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = { if (year > 2015) onSelectYear(year - 1) },
              modifier = Modifier.testTag("analytics_prev_year"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Предыдущий год",
              )
            }
            Text(
              text = year.toString(),
              style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 4.dp),
            )
            IconButton(
              onClick = { if (year < 2045) onSelectYear(year + 1) },
              modifier = Modifier.testTag("analytics_next_year"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Следующий год",
              )
            }
          }
        }
      }

      // Yearly Summary Hero Card
      OneUiCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Доход за $year год",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
            Text(
              text = Formatters.formatMoney(yearSummary.totalIncome, currencySymbol),
              style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )

            if (yearSummary.totalAdditionalIncome > 0.0) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                ) {
                  Text(
                    text = "Основной: ${Formatters.formatMoney(yearSummary.totalMainIncome, currencySymbol)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  )
                }

                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = extraIncomeColor.copy(alpha = 0.16f),
                  border = BorderStroke(1.dp, extraIncomeColor.copy(alpha = 0.45f)),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                  ) {
                    Box(
                      modifier =
                        Modifier.size(7.dp)
                          .clip(CircleShape)
                          .background(extraIncomeColor)
                    )
                    Text(
                      text = "Доп.: +${Formatters.formatMoney(yearSummary.totalAdditionalIncome, currencySymbol)}",
                      style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                      fontWeight = FontWeight.Bold,
                      color = extraIncomeColor,
                    )
                  }
                }
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            YearStatPill(
              label = "Смен",
              value = yearSummary.totalShifts.toString(),
              modifier = Modifier.weight(1f),
            )
            YearStatPill(
              label = "Часов",
              value = Formatters.formatHours(yearSummary.totalHours),
              modifier = Modifier.weight(1f),
            )
            YearStatPill(
              label = "В среднем",
              value = Formatters.formatMoney(yearSummary.averageMonthlyIncome, currencySymbol),
              modifier = Modifier.weight(1.35f),
            )
          }
        }
      }

      // 12-Month Bar Chart Card
      OneUiCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Помесячная динамика",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            val inspected =
              if (highlightedMonthIndex in 0..11) yearSummary.monthlySummaries[highlightedMonthIndex]
              else null
            if (inspected != null) {
              Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                  Text(
                    text =
                      "${Formatters.monthShortName(inspected.yearMonth.month)}: ${
                        Formatters.formatMoney(inspected.totalIncome, currencySymbol)
                      }",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  )
                }
                if (inspected.additionalIncome > 0.0) {
                  Text(
                    text = "в т.ч. доп. +${Formatters.formatMoney(inspected.additionalIncome, currencySymbol)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = extraIncomeColor,
                  )
                }
              }
            }
          }

          YearlyIncomeBarChart(
            months = yearSummary.monthlySummaries,
            highlightedIndex = highlightedMonthIndex,
            extraIncomeColor = extraIncomeColor,
            onSelectBar = { idx ->
              highlightedMonthIndex = if (highlightedMonthIndex == idx) -1 else idx
            },
          )

          if (yearSummary.totalAdditionalIncome > 0.0) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(9.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primary)
                )
                Text(
                  text = "Основной доход",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(9.dp)
                      .clip(CircleShape)
                      .background(extraIncomeColor)
                )
                Text(
                  text = "Доп. доходы",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = extraIncomeColor,
                )
              }
            }
          }
        }
      }

      // Scrollable 12-Month Breakdown List
      Text(
        text = "По месяцам (нажмите для открытия)",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
      )

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        yearSummary.monthlySummaries.forEach { monthSummary ->
          MonthBreakdownCard(
            summary = monthSummary,
            currencySymbol = currencySymbol,
            extraIncomeColor = extraIncomeColor,
            onClick = { onOpenMonthInCalendar(monthSummary.yearMonth) },
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun YearStatPill(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun YearlyIncomeBarChart(
  months: List<MonthSummary>,
  highlightedIndex: Int,
  extraIncomeColor: Color,
  onSelectBar: (Int) -> Unit,
) {
  val maxIncome = remember(months) { (months.maxOfOrNull { it.totalIncome } ?: 0.0).coerceAtLeast(1.0) }
  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.secondary
  val emptyTrackColor = MaterialTheme.colorScheme.surfaceVariant
  val gridColor = MaterialTheme.colorScheme.outlineVariant

  val animatedMainFractions =
    months.mapIndexed { idx, summary ->
      val target = (summary.mainIncome / maxIncome).toFloat().coerceIn(0f, 1f)
      val anim by
        animateFloatAsState(
          targetValue = target,
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
          label = "bar_main_$idx",
        )
      anim
    }
  val animatedExtraFractions =
    months.mapIndexed { idx, summary ->
      val target = (summary.additionalIncome / maxIncome).toFloat().coerceIn(0f, 1f)
      val anim by
        animateFloatAsState(
          targetValue = target,
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
          label = "bar_extra_$idx",
        )
      anim
    }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Canvas(
      modifier =
        Modifier.fillMaxWidth()
          .height(160.dp)
          .pointerInput(months) {
            detectTapGestures { offset ->
              val slotWidth = size.width / 12f
              val idx = (offset.x / slotWidth).toInt().coerceIn(0, 11)
              onSelectBar(idx)
            }
          }
    ) {
      val gridLines = 3
      val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
      for (i in 1..gridLines) {
        val y = size.height * (1f - i / (gridLines + 0.2f))
        drawLine(
          color = gridColor.copy(alpha = 0.6f),
          start = Offset(0f, y),
          end = Offset(size.width, y),
          strokeWidth = 1.dp.toPx(),
          pathEffect = dashEffect,
        )
      }

      val slotWidth = size.width / 12f
      val barWidth = (slotWidth * 0.56f).coerceAtMost(24.dp.toPx())
      val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

      for (idx in months.indices) {
        val mainFrac = animatedMainFractions[idx]
        val extraFrac = animatedExtraFractions[idx]
        val totalFrac = (mainFrac + extraFrac).coerceIn(0f, 1f)

        val left = idx * slotWidth + (slotWidth - barWidth) / 2f
        val trackHeight = size.height
        drawRoundRect(
          color = emptyTrackColor.copy(alpha = 0.45f),
          topLeft = Offset(left, 0f),
          size = Size(barWidth, trackHeight),
          cornerRadius = corner,
        )

        if (totalFrac > 0.005f) {
          val totalBarHeight = (trackHeight * totalFrac).coerceAtLeast(6.dp.toPx())
          val totalTop = trackHeight - totalBarHeight
          val extraRatio = if (totalFrac > 0f) (extraFrac / totalFrac).coerceIn(0f, 1f) else 0f
          val extraHeight = totalBarHeight * extraRatio
          val mainHeight = (totalBarHeight - extraHeight).coerceAtLeast(0f)

          val barClipPath =
            Path().apply {
              addRoundRect(
                RoundRect(
                  left = left,
                  top = totalTop,
                  right = left + barWidth,
                  bottom = trackHeight,
                  cornerRadius = corner,
                )
              )
            }

          clipPath(barClipPath) {
            val isHighlighted = idx == highlightedIndex
            if (mainHeight > 0.5f) {
              val mainTop = trackHeight - mainHeight
              val brush =
                if (isHighlighted) {
                  Brush.verticalGradient(
                    colors = listOf(secondaryColor, secondaryColor.copy(alpha = 0.8f)),
                    startY = mainTop,
                    endY = trackHeight,
                  )
                } else {
                  Brush.verticalGradient(
                    colors = listOf(primaryColor, primaryColor.copy(alpha = 0.72f)),
                    startY = mainTop,
                    endY = trackHeight,
                  )
                }
              drawRect(
                brush = brush,
                topLeft = Offset(left, mainTop),
                size = Size(barWidth, mainHeight),
              )
            }

            if (extraHeight > 0.5f) {
              val extraBrush =
                Brush.verticalGradient(
                  colors =
                    if (isHighlighted) {
                      listOf(extraIncomeColor, extraIncomeColor.copy(alpha = 0.88f))
                    } else {
                      listOf(extraIncomeColor.copy(alpha = 0.96f), extraIncomeColor.copy(alpha = 0.78f))
                    },
                  startY = totalTop,
                  endY = totalTop + extraHeight,
                )
              drawRect(
                brush = extraBrush,
                topLeft = Offset(left, totalTop),
                size = Size(barWidth, extraHeight),
              )
            }
          }
        }
      }
    }

    // X-axis labels (Янв .. Дек)
    Row(modifier = Modifier.fillMaxWidth()) {
      Month.entries.forEachIndexed { idx, month ->
        val isHighlighted = idx == highlightedIndex
        Text(
          text = Formatters.monthShortName(month).take(3),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Normal,
          color =
            if (isHighlighted) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier =
            Modifier.weight(1f)
              .clip(RoundedCornerShape(6.dp))
              .clickable { onSelectBar(idx) },
        )
      }
    }
  }
}

@Composable
private fun MonthBreakdownCard(
  summary: MonthSummary,
  currencySymbol: String,
  extraIncomeColor: Color,
  onClick: () -> Unit,
) {
  OneUiCard(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .clickable(onClick = onClick)
        .testTag("analytics_month_${summary.yearMonth.monthValue}"),
    cornerRadius = 20.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = Formatters.monthName(summary.yearMonth.month),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "${Formatters.formatShiftCount(summary.shiftsWorked)} · ${Formatters.formatHours(summary.totalHours)}",
          style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = Formatters.formatMoney(summary.totalIncome, currencySymbol),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color =
              if (summary.totalIncome > 0.0) MaterialTheme.colorScheme.secondary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (summary.additionalIncome > 0.0) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = extraIncomeColor.copy(alpha = 0.14f),
            ) {
              Text(
                text = "доп. +${Formatters.formatMoney(summary.additionalIncome, currencySymbol)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = extraIncomeColor,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
          }
        }
        Icon(
          imageVector = Icons.Outlined.ChevronRight,
          contentDescription = "Открыть в календаре",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}
