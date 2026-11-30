package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.domain.Formatters
import com.example.ui.theme.ShiftColorPalette

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ShiftTypeEditorDialog(
  initial: ShiftTypeEntity?,
  currency: CurrencyOption,
  canDelete: Boolean,
  onDismiss: () -> Unit,
  onSave: (ShiftTypeEntity) -> Unit,
  onDelete: (Long) -> Unit,
) {
  var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
  var colorHex by remember(initial) {
    mutableLongStateOf(initial?.colorHex ?: ShiftColorPalette.first())
  }
  var startMinutes by remember(initial) { mutableIntStateOf(initial?.startTimeMinutes ?: 8 * 60) }
  var endMinutes by remember(initial) { mutableIntStateOf(initial?.endTimeMinutes ?: 20 * 60) }
  var durationText by remember(initial) {
    mutableStateOf(
      initial?.let { Formatters.formatInputNumber(it.durationHours) } ?: "11.5"
    )
  }
  var rateText by remember(initial) {
    mutableStateOf(
      if ((initial?.defaultPayRate ?: 0.0) > 0.0) {
        Formatters.formatInputNumber(initial!!.defaultPayRate)
      } else ""
    )
  }
  var isWorkingShift by remember(initial) { mutableStateOf(initial?.isWorkingShift ?: true) }

  var pickingStartTime by remember { mutableStateOf(false) }
  var pickingEndTime by remember { mutableStateOf(false) }

  val isValid = name.trim().isNotEmpty()

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (initial == null) "Новый тип смены" else "Редактировать смену",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        if (initial != null && canDelete) {
          IconButton(
            onClick = { onDelete(initial.id) },
            modifier = Modifier.testTag("delete_shift_type_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = "Удалить тип смены",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { if (it.length <= 24) name = it },
          label = { Text("Название") },
          placeholder = { Text("День") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("shift_type_name_input"),
        )

        // Color Picker
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Цвет метки",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            ShiftColorPalette.forEach { hex ->
              val selected = hex == colorHex
              val color = Color(hex)
              Box(
                modifier =
                  Modifier.size(34.dp)
                    .clip(CircleShape)
                    .background(color)
                    .then(
                      if (selected) {
                        Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                      } else Modifier
                    )
                    .clickable { colorHex = hex },
                contentAlignment = Alignment.Center,
              ) {
                if (selected) {
                  Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Выбрано",
                    tint = if (color.luminance() > 0.55f) Color.Black else Color.White,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }

        // Start & End Times
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            onClick = { pickingStartTime = true },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(
                text = "Начало",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = Formatters.formatTimeMinutes(startMinutes),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          Surface(
            onClick = { pickingEndTime = true },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(
                text = "Конец",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = Formatters.formatTimeMinutes(endMinutes),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        // Duration & Default Rate
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = durationText,
            onValueChange = { input ->
              if (input.isEmpty() || input.matches(Regex("^\\d*[.,]?\\d{0,2}$"))) {
                durationText = input
              }
            },
            label = { Text("Часов") },
            placeholder = { Text("11.5") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = rateText,
            onValueChange = { input ->
              if (input.isEmpty() || input.matches(Regex("^\\d*[.,]?\\d{0,2}$"))) {
                rateText = input
              }
            },
            label = { Text("Ставка (${currency.symbol})") },
            placeholder = { Text("0") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1.3f),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Рабочая смена",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
            )
            Text(
              text = "Учитывать в подсчёте смен за месяц",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Switch(
            checked = isWorkingShift,
            onCheckedChange = { isWorkingShift = it },
          )
        }
      }
    },
    confirmButton = {
      Button(
        enabled = isValid,
        onClick = {
          val duration = durationText.replace(',', '.').toDoubleOrNull() ?: 0.0
          val rate = rateText.replace(',', '.').toDoubleOrNull() ?: 0.0
          val cleanName = name.trim()
          val derivedCode = cleanName.filter { it.isLetterOrDigit() }.take(2).uppercase().ifEmpty { "С" }
          onSave(
            ShiftTypeEntity(
              id = initial?.id ?: 0L,
              name = cleanName,
              shortCode = derivedCode,
              colorHex = colorHex,
              startTimeMinutes = startMinutes,
              endTimeMinutes = endMinutes,
              durationHours = duration.coerceAtLeast(0.0),
              defaultPayRate = rate.coerceAtLeast(0.0),
              isWorkingShift = isWorkingShift,
              sortOrder = initial?.sortOrder ?: 0,
            )
          )
        },
        modifier = Modifier.testTag("save_shift_type_button"),
      ) {
        Text("Сохранить")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Отмена") }
    },
  )

  if (pickingStartTime) {
    val state =
      rememberTimePickerState(
        initialHour = startMinutes / 60,
        initialMinute = startMinutes % 60,
        is24Hour = true,
      )
    AlertDialog(
      onDismissRequest = { pickingStartTime = false },
      title = { Text("Время начала смены") },
      text = { TimePicker(state = state) },
      confirmButton = {
        TextButton(
          onClick = {
            startMinutes = state.hour * 60 + state.minute
            pickingStartTime = false
          }
        ) {
          Text("Готово")
        }
      },
      dismissButton = {
        TextButton(onClick = { pickingStartTime = false }) { Text("Отмена") }
      },
    )
  }

  if (pickingEndTime) {
    val state =
      rememberTimePickerState(
        initialHour = endMinutes / 60,
        initialMinute = endMinutes % 60,
        is24Hour = true,
      )
    AlertDialog(
      onDismissRequest = { pickingEndTime = false },
      title = { Text("Время окончания смены") },
      text = { TimePicker(state = state) },
      confirmButton = {
        TextButton(
          onClick = {
            endMinutes = state.hour * 60 + state.minute
            pickingEndTime = false
          }
        ) {
          Text("Готово")
        }
      },
      dismissButton = {
        TextButton(onClick = { pickingEndTime = false }) { Text("Отмена") }
      },
    )
  }
}
