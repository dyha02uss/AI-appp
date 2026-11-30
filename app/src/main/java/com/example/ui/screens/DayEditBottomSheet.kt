package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.ShiftTypeEntity
import com.example.data.prefs.CurrencyOption
import com.example.data.prefs.IncomeMode
import com.example.domain.AdditionalIncomeCodec
import com.example.domain.AdditionalIncomeItem
import com.example.domain.Formatters
import com.example.domain.ResolvedDay
import com.example.domain.RussianHolidays
import com.example.ui.components.ShiftColorDot
import com.example.ui.theme.ExtraIncomeDark
import com.example.ui.theme.ExtraIncomeLight
import java.time.LocalDate

private data class EditableAdditionalIncome(
  val amountText: String = "",
  val label: String = "",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DayEditBottomSheet(
  resolvedDay: ResolvedDay,
  shiftTypes: List<ShiftTypeEntity>,
  currency: CurrencyOption,
  incomeMode: IncomeMode,
  showHolidays: Boolean = true,
  calendarElementCount: Int = 2,
  onDismiss: () -> Unit,
  onSave: (
    date: LocalDate,
    overrideShiftTypeId: Long?,
    isExplicitlyNoShift: Boolean,
    basePay: Double?,
    bonusPay: Double,
    actualHours: Double?,
    note: String,
    additionalIncomes: List<AdditionalIncomeItem>,
  ) -> Unit,
  onClearEntry: (LocalDate) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val entry = resolvedDay.entry
  val isDarkBackground = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val extraIncomeColor = if (isDarkBackground) ExtraIncomeDark else ExtraIncomeLight
  val maxExtraItems = calendarElementCount.coerceIn(
    AdditionalIncomeCodec.MIN_CALENDAR_ELEMENTS,
    AdditionalIncomeCodec.MAX_CALENDAR_ELEMENTS,
  )

  var overrideShiftId by remember(resolvedDay.date) {
    mutableStateOf(entry?.overrideShiftTypeId)
  }
  var isExplicitlyNoShift by remember(resolvedDay.date) {
    mutableStateOf(entry?.isExplicitlyNoShift ?: false)
  }

  val previewShift: ShiftTypeEntity? =
    when {
      isExplicitlyNoShift -> null
      overrideShiftId != null -> shiftTypes.firstOrNull { it.id == overrideShiftId } ?: resolvedDay.scheduledShift
      else -> resolvedDay.scheduledShift
    }

  var basePayText by remember(resolvedDay.date) {
    mutableStateOf(entry?.basePay?.let { Formatters.formatInputNumber(it) } ?: "")
  }
  var bonusPayText by remember(resolvedDay.date) {
    mutableStateOf(
      if ((entry?.bonusPay ?: 0.0) > 0.0) Formatters.formatInputNumber(entry!!.bonusPay) else ""
    )
  }
  val extraIncomeRows = remember(resolvedDay.date) {
    mutableStateListOf<EditableAdditionalIncome>().apply {
      AdditionalIncomeCodec.parse(entry?.additionalIncomesJson).forEach { item ->
        add(
          EditableAdditionalIncome(
            amountText = Formatters.formatInputNumber(item.amount),
            label = item.label,
          )
        )
      }
    }
  }

  val parsedBasePay = basePayText.replace(',', '.').toDoubleOrNull()
  val parsedBonus = bonusPayText.replace(',', '.').toDoubleOrNull() ?: 0.0
  val parsedAdditionalIncomes =
    extraIncomeRows.mapNotNull { row ->
      val amt = row.amountText.replace(',', '.').toDoubleOrNull() ?: return@mapNotNull null
      if (amt <= 0.0) return@mapNotNull null
      AdditionalIncomeItem(amount = amt, label = row.label.trim())
    }
  val extraIncomeTotal = parsedAdditionalIncomes.sumOf { it.amount }

  val effectivePreviewBasePay =
    parsedBasePay
      ?: if (incomeMode == IncomeMode.AUTO_FROM_SHIFT) previewShift?.defaultPayRate ?: 0.0 else 0.0
  val effectivePreviewTotal = (effectivePreviewBasePay + parsedBonus + extraIncomeTotal).coerceAtLeast(0.0)
  val isOverridden = isExplicitlyNoShift || overrideShiftId != null

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp)
          .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Header
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = Formatters.formatFullDateRu(resolvedDay.date),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        val holidayName = if (showHolidays) RussianHolidays.getHolidayName(resolvedDay.date) else null
        if (holidayName != null) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Text(
              text = "Праздник (РФ): $holidayName",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color =
              if (isOverridden) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Text(
              text =
                if (isOverridden) "Изменено вручную"
                else if (resolvedDay.scheduledShift != null) "По графику: ${resolvedDay.scheduledShift.name}"
                else "Смена не назначена",
              style = MaterialTheme.typography.labelMedium,
              color =
                if (isOverridden) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
          if (isOverridden) {
            TextButton(
              onClick = {
                overrideShiftId = null
                isExplicitlyNoShift = false
              },
              modifier = Modifier.testTag("reset_shift_override_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Restore,
                contentDescription = null,
                modifier = Modifier.padding(end = 4.dp),
              )
              Text("Сбросить")
            }
          }
        }
      }

      // Shift Type Override Selector
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Смена на этот день",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          shiftTypes.forEach { shift ->
            val selected = !isExplicitlyNoShift && previewShift?.id == shift.id
            FilterChip(
              selected = selected,
              onClick = {
                isExplicitlyNoShift = false
                overrideShiftId =
                  if (resolvedDay.scheduledShift?.id == shift.id) null else shift.id
              },
              label = { Text(shift.name) },
              leadingIcon = {
                ShiftColorDot(
                  colorHex = shift.colorHex,
                  size = 14.dp,
                )
              },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = Color(shift.colorHex).copy(alpha = 0.18f),
                  selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                ),
              border =
                FilterChipDefaults.filterChipBorder(
                  enabled = true,
                  selected = selected,
                  selectedBorderColor = Color(shift.colorHex),
                  selectedBorderWidth = 1.5.dp,
                ),
            )
          }

          FilterChip(
            selected = isExplicitlyNoShift,
            onClick = {
              isExplicitlyNoShift = true
              overrideShiftId = null
            },
            label = { Text("Без смены") },
          )
        }
      }

      // Live Earnings Summary Pill
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Итого за день",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
              text = Formatters.formatMoney(effectivePreviewTotal, currency.symbol),
              style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
          if (extraIncomeTotal > 0.0) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(8.dp)
                      .clip(CircleShape)
                      .background(extraIncomeColor)
                )
                Text(
                  text = "Доп. доходы (${parsedAdditionalIncomes.size})",
                  style = MaterialTheme.typography.labelMedium,
                  color = extraIncomeColor,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Text(
                text = "+${Formatters.formatMoney(extraIncomeTotal, currency.symbol)}",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = extraIncomeColor,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }

      // Base Pay & Bonus Inputs
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedTextField(
          value = basePayText,
          onValueChange = { input ->
            if (input.isEmpty() || input.matches(Regex("^\\d*[.,]?\\d{0,2}$"))) {
              basePayText = input
            }
          },
          label = { Text("Ставка (${currency.symbol})") },
          placeholder = {
            val autoRate = previewShift?.defaultPayRate ?: 0.0
            Text(
              if (incomeMode == IncomeMode.AUTO_FROM_SHIFT && autoRate > 0.0) {
                "Авто: ${Formatters.formatMoney(autoRate, currency.symbol)}"
              } else {
                "0"
              }
            )
          },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.weight(1f).testTag("day_base_pay_input"),
        )

        OutlinedTextField(
          value = bonusPayText,
          onValueChange = { input ->
            if (input.isEmpty() || input.matches(Regex("^\\d*[.,]?\\d{0,2}$"))) {
              bonusPayText = input
            }
          },
          label = { Text("Бонус (${currency.symbol})") },
          placeholder = { Text("0") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.weight(1f).testTag("day_bonus_pay_input"),
        )
      }

      // Quick bonus chips
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Быстрый бонус:",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        listOf(500, 1000, 2000).forEach { delta ->
          Surface(
            onClick = {
              val next = parsedBonus + delta
              bonusPayText = Formatters.formatInputNumber(next)
            },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Text(
              text = "+${Formatters.formatNumber(delta.toDouble())}",
              style = MaterialTheme.typography.labelMedium,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
        }
      }

      // Additional Incomes Section (up to calendarElementCount items, rendered in distinct ExtraIncome color)
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = extraIncomeColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, extraIncomeColor.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(10.dp)
                    .clip(CircleShape)
                    .background(extraIncomeColor)
              )
              Column {
                Text(
                  text = "Дополнительные доходы",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Отображаются отдельным цветом · до $maxExtraItems",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          extraIncomeRows.forEachIndexed { idx, row ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = row.amountText,
                onValueChange = { input ->
                  if (input.isEmpty() || input.matches(Regex("^\\d*[.,]?\\d{0,2}$"))) {
                    extraIncomeRows[idx] = row.copy(amountText = input)
                  }
                },
                label = { Text("Доп. #${idx + 1} (${currency.symbol})") },
                placeholder = { Text("0") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("extra_income_amount_$idx"),
              )

              OutlinedTextField(
                value = row.label,
                onValueChange = { input ->
                  extraIncomeRows[idx] = row.copy(label = input.take(40))
                },
                label = { Text("Источник") },
                placeholder = { Text("Подработка") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("extra_income_label_$idx"),
              )

              IconButton(
                onClick = { extraIncomeRows.removeAt(idx) },
                modifier = Modifier.size(48.dp).testTag("remove_extra_income_$idx"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Close,
                  contentDescription = "Удалить дополнительный доход",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          if (extraIncomeRows.size < maxExtraItems) {
            OutlinedButton(
              onClick = { extraIncomeRows.add(EditableAdditionalIncome()) },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, extraIncomeColor.copy(alpha = 0.55f)),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_extra_income_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = extraIncomeColor,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Добавить доход (${extraIncomeRows.size}/$maxExtraItems)",
                color = extraIncomeColor,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }

      // Action Buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (entry != null) {
          OutlinedButton(
            onClick = { onClearEntry(resolvedDay.date) },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.height(52.dp).testTag("clear_day_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = "Очистить день",
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Очистить")
          }
        }

        Button(
          onClick = {
            onSave(
              resolvedDay.date,
              overrideShiftId,
              isExplicitlyNoShift,
              parsedBasePay,
              parsedBonus,
              entry?.actualHours,
              entry?.note.orEmpty(),
              parsedAdditionalIncomes,
            )
          },
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.weight(1f).height(52.dp).testTag("save_day_button"),
        ) {
          Text("Сохранить", style = MaterialTheme.typography.titleSmall)
        }
      }
    }
  }
}
