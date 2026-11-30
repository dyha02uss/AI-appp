package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.Formatters
import com.example.ui.viewmodel.ScreenshotImportItem
import com.example.ui.viewmodel.ScreenshotImportState
import java.time.YearMonth

@Composable
fun ScreenshotImportDialog(
  state: ScreenshotImportState,
  currencySymbol: String,
  onChangeYearMonth: (YearMonth) -> Unit,
  onToggleItem: (Int) -> Unit,
  onUpdateAmount: (Int, String) -> Unit,
  onToggleMarkWorkingShift: (Boolean) -> Unit,
  onConfirmApply: () -> Unit,
  onDismiss: () -> Unit,
) {
  when (state) {
    ScreenshotImportState.Idle -> Unit
    ScreenshotImportState.Analyzing -> {
      AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
          Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
        },
        title = {
          Text(
            text = "Распознаём скриншот",
            fontWeight = FontWeight.Bold,
          )
        },
        text = {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(40.dp))
            Text(
              text = "Считываем числа и суммы зарплаты по дням со скриншота…",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        confirmButton = {},
        dismissButton = {
          TextButton(onClick = onDismiss) {
            Text("Отмена")
          }
        },
      )
    }
    is ScreenshotImportState.Error -> {
      AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
          Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
          )
        },
        title = {
          Text(
            text = "Не удалось распознать",
            fontWeight = FontWeight.Bold,
          )
        },
        text = {
          Text(
            text = state.message,
            style = MaterialTheme.typography.bodyMedium,
          )
        },
        confirmButton = {
          Button(onClick = onDismiss) {
            Text("Понятно")
          }
        },
      )
    }
    is ScreenshotImportState.Preview -> {
      val validSelected =
        state.items.filter {
          it.selected &&
            it.dayOfMonth <= state.targetYearMonth.lengthOfMonth() &&
            (it.amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0.0
        }
      val totalSum =
        validSelected.sumOf { it.amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0 }

      AlertDialog(
        onDismissRequest = onDismiss,
        title = {
          Text(
            text = "Проверка данных со скриншота",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
        },
        text = {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            // Month & Year switcher
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                IconButton(
                  onClick = { onChangeYearMonth(state.targetYearMonth.minusMonths(1)) },
                  modifier = Modifier.testTag("screenshot_prev_month"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Предыдущий месяц",
                  )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Text(
                    text = Formatters.formatMonthYear(state.targetYearMonth),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text =
                      if (state.detectedFromScreenshot) "Месяц распознан со скриншота"
                      else "Уточните месяц и год при необходимости",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(
                  onClick = { onChangeYearMonth(state.targetYearMonth.plusMonths(1)) },
                  modifier = Modifier.testTag("screenshot_next_month"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Следующий месяц",
                  )
                }
              }
            }

            // Summary strip
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Выбрано дней: ${validSelected.size}",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                  text = Formatters.formatMoney(totalSum, currencySymbol),
                  style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
            }

            // List of recognized days
            LazyColumn(
              modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              items(
                items = state.items,
                key = { it.dayOfMonth },
              ) { item ->
                val isDateValid = item.dayOfMonth <= state.targetYearMonth.lengthOfMonth()
                ScreenshotDayRow(
                  item = item,
                  targetYearMonth = state.targetYearMonth,
                  isDateValid = isDateValid,
                  currencySymbol = currencySymbol,
                  onToggle = { onToggleItem(item.dayOfMonth) },
                  onAmountChange = { onUpdateAmount(item.dayOfMonth, it) },
                )
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Отмечать смену «День», если в дне нет смены",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
              )
              Switch(
                checked = state.markWorkingShiftIfMissing,
                onCheckedChange = onToggleMarkWorkingShift,
              )
            }
          }
        },
        confirmButton = {
          Button(
            onClick = onConfirmApply,
            enabled = validSelected.isNotEmpty(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier.testTag("confirm_screenshot_import_button"),
          ) {
            Text(
              text = "Внести (${validSelected.size})",
              maxLines = 1,
              softWrap = false,
            )
          }
        },
        dismissButton = {
          TextButton(onClick = onDismiss) {
            Text("Отмена", maxLines = 1, softWrap = false)
          }
        },
      )
    }
  }
}

@Composable
private fun ScreenshotDayRow(
  item: ScreenshotImportItem,
  targetYearMonth: YearMonth,
  isDateValid: Boolean,
  currencySymbol: String,
  onToggle: () -> Unit,
  onAmountChange: (String) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color =
      if (item.selected && isDateValid) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Checkbox(
        checked = item.selected && isDateValid,
        enabled = isDateValid,
        onCheckedChange = { onToggle() },
      )
      Column(
        modifier = Modifier.weight(1f).padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        val dateText =
          if (isDateValid) {
            Formatters.formatShortDate(targetYearMonth.atDay(item.dayOfMonth))
          } else {
            "${item.dayOfMonth} (нет в месяце)"
          }
        Text(
          text = dateText,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val details =
          buildList {
            if (item.shiftLabel.isNotBlank()) add(item.shiftLabel)
            if (item.hours != null && item.hours > 0.0) add(Formatters.formatHours(item.hours))
          }.joinToString(" · ")
        if (details.isNotEmpty()) {
          Text(
            text = details,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      OutlinedTextField(
        value = item.amountInput,
        onValueChange = onAmountChange,
        enabled = item.selected && isDateValid,
        singleLine = true,
        suffix = { Text(currencySymbol, style = MaterialTheme.typography.labelSmall) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.width(120.dp),
      )
    }
  }
}
