package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.ScheduleRuleEntity
import com.example.data.db.ShiftTypeEntity
import com.example.domain.Formatters
import com.example.ui.components.OneUiCard
import com.example.ui.components.ShiftColorDot
import com.example.ui.components.ShiftNamePill
import com.example.ui.viewmodel.MainUiState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
  uiState: MainUiState,
  onApplyRule: (name: String, startDate: LocalDate, patternIds: List<Long>) -> Unit,
  onDeleteRule: (Long) -> Unit,
  onSaveShiftType: (ShiftTypeEntity) -> Unit,
  onDeleteShiftType: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val patternIds = remember { mutableStateListOf<Long>() }
  var startDate by remember { mutableStateOf(LocalDate.now()) }
  var ruleName by remember { mutableStateOf("") }
  var showStartDatePicker by remember { mutableStateOf(false) }

  var editingShiftType by remember { mutableStateOf<ShiftTypeEntity?>(null) }
  var showCreateShiftDialog by remember { mutableStateOf(false) }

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
      // Screen Header
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "График смен",
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Соберите повторяющийся цикл — календарь заполнится автоматически на годы вперёд",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      // 1. Cycle Builder Card
      OneUiCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Конструктор цикла",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
            ) {
              Text(
                text = "Цикл: ${patternIds.size} дн.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }

          // Quick Presets
          val dayShift =
            uiState.shiftTypes.firstOrNull { it.shortCode == "Д" }
              ?: uiState.shiftTypes.firstOrNull { it.isWorkingShift }
              ?: uiState.shiftTypes.firstOrNull()
          val offShift =
            uiState.shiftTypes.firstOrNull { it.shortCode == "В" }
              ?: uiState.shiftTypes.firstOrNull { !it.isWorkingShift }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (dayShift != null && offShift != null) {
              PresetChip(label = "2/1") {
                patternIds.clear()
                patternIds.addAll(listOf(dayShift.id, dayShift.id, offShift.id))
                if (ruleName.isBlank()) ruleName = "Сменный 2/1"
              }
              PresetChip(label = "2/2") {
                patternIds.clear()
                patternIds.addAll(listOf(dayShift.id, dayShift.id, offShift.id, offShift.id))
                if (ruleName.isBlank()) ruleName = "Сменный 2/2"
              }
              PresetChip(label = "3/3") {
                patternIds.clear()
                patternIds.addAll(
                  listOf(dayShift.id, dayShift.id, dayShift.id, offShift.id, offShift.id, offShift.id)
                )
                if (ruleName.isBlank()) ruleName = "Сменный 3/3"
              }
              PresetChip(label = "4/2") {
                patternIds.clear()
                patternIds.addAll(
                  listOf(
                    dayShift.id,
                    dayShift.id,
                    dayShift.id,
                    dayShift.id,
                    offShift.id,
                    offShift.id,
                  )
                )
                if (ruleName.isBlank()) ruleName = "Сменный 4/2"
              }
              PresetChip(label = "5/2") {
                patternIds.clear()
                patternIds.addAll(
                  listOf(
                    dayShift.id,
                    dayShift.id,
                    dayShift.id,
                    dayShift.id,
                    dayShift.id,
                    offShift.id,
                    offShift.id,
                  )
                )
                if (ruleName.isBlank()) ruleName = "Пятидневка 5/2"
              }
            }
          }

          // Assembled Pattern Sequence
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            if (patternIds.isEmpty()) {
              Text(
                text = "Нажимайте на типы смен ниже, чтобы добавить дни в цикл…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
              )
            } else {
              FlowRow(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                patternIds.forEachIndexed { idx, shiftId ->
                  val shift = uiState.shiftTypesById[shiftId]
                  if (shift != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Surface(
                        onClick = { patternIds.removeAt(idx) },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(shift.colorHex).copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color(shift.colorHex).copy(alpha = 0.55f)),
                      ) {
                        Row(
                          modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                          ShiftNamePill(
                            name = shift.name,
                            colorHex = shift.colorHex,
                          )
                          Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Убрать шаг ${idx + 1}",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                      }
                      if (idx < patternIds.lastIndex) {
                        Icon(
                          imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                          contentDescription = null,
                          modifier = Modifier.padding(start = 4.dp).size(14.dp),
                          tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          // Tap-to-Add Shift Type Palette
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Добавить шаг в цикл",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (patternIds.isNotEmpty()) {
                TextButton(
                  onClick = { patternIds.clear() },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                  Text("Очистить")
                }
              }
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              uiState.shiftTypes.forEach { shift ->
                Surface(
                  onClick = { patternIds.add(shift.id) },
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                  border = BorderStroke(1.dp, Color(shift.colorHex).copy(alpha = 0.45f)),
                  modifier = Modifier.testTag("add_pattern_shift_${shift.shortCode}"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    ShiftColorDot(
                      colorHex = shift.colorHex,
                      size = 14.dp,
                    )
                    Text(
                      text = shift.name,
                      style = MaterialTheme.typography.labelLarge,
                    )
                  }
                }
              }
            }
          }

          // Start Date & Rule Name
          Surface(
            onClick = { showStartDatePicker = true },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("schedule_start_date_button"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.CalendarToday,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Дата начала цикла",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = Formatters.formatFullDateRu(startDate),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Text(
                text = "Изменить",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
              )
            }
          }

          OutlinedTextField(
            value = ruleName,
            onValueChange = { ruleName = it },
            label = { Text("Название графика (необязательно)") },
            placeholder = { Text("Например: Сменный 2/2 с декабря") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
          )

          Button(
            onClick = {
              onApplyRule(ruleName, startDate, patternIds.toList())
              ruleName = ""
            },
            enabled = patternIds.isNotEmpty(),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("apply_schedule_button"),
          ) {
            Text("Применить график", style = MaterialTheme.typography.titleSmall)
          }
        }
      }

      // 2. Active Schedule Rules Card
      if (uiState.scheduleRules.isNotEmpty()) {
        OneUiCard(modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "История и активные правила",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Новые правила действуют с выбранной даты и сохраняют прошлую историю смен без перезаписи.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            uiState.scheduleRules.forEachIndexed { index, rule ->
              if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
              }
              ScheduleRuleRow(
                rule = rule,
                shiftTypesById = uiState.shiftTypesById,
                onDelete = { onDeleteRule(rule.id) },
              )
            }
          }
        }
      }

      // 3. Customizable Shift Types Card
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
              text = "Типы смен",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            OutlinedButton(
              onClick = { showCreateShiftDialog = true },
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.testTag("add_shift_type_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("Добавить")
            }
          }

          uiState.shiftTypes.forEachIndexed { index, shift ->
            if (index > 0) {
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
            ShiftTypeRow(
              shift = shift,
              currencySymbol = uiState.preferences.currency.symbol,
              onClick = { editingShiftType = shift },
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }

  if (showStartDatePicker) {
    val initialMillis = startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
      onDismissRequest = { showStartDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            datePickerState.selectedDateMillis?.let { millis ->
              startDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
            }
            showStartDatePicker = false
          }
        ) {
          Text("Выбрать")
        }
      },
      dismissButton = {
        TextButton(onClick = { showStartDatePicker = false }) { Text("Отмена") }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  if (showCreateShiftDialog) {
    ShiftTypeEditorDialog(
      initial = null,
      currency = uiState.preferences.currency,
      canDelete = false,
      onDismiss = { showCreateShiftDialog = false },
      onSave = {
        onSaveShiftType(it)
        showCreateShiftDialog = false
      },
      onDelete = {},
    )
  }

  editingShiftType?.let { target ->
    ShiftTypeEditorDialog(
      initial = target,
      currency = uiState.preferences.currency,
      canDelete = uiState.shiftTypes.size > 1,
      onDismiss = { editingShiftType = null },
      onSave = {
        onSaveShiftType(it)
        editingShiftType = null
      },
      onDelete = { id ->
        onDeleteShiftType(id)
        editingShiftType = null
      },
    )
  }
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSecondaryContainer,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleRuleRow(
  rule: ScheduleRuleEntity,
  shiftTypesById: Map<Long, ShiftTypeEntity>,
  onDelete: () -> Unit,
) {
  val ruleStart = remember(rule.startDateEpochDay) { LocalDate.ofEpochDay(rule.startDateEpochDay) }
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = rule.name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
          Text(
            text = "с ${Formatters.formatShortDate(ruleStart)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
          )
        }
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        rule.patternIds().forEach { id ->
          val shift = shiftTypesById[id]
          if (shift != null) {
            ShiftNamePill(name = shift.name, colorHex = shift.colorHex)
          }
        }
      }
    }
    IconButton(onClick = onDelete) {
      Icon(
        imageVector = Icons.Outlined.DeleteOutline,
        contentDescription = "Удалить правило",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ShiftTypeRow(
  shift: ShiftTypeEntity,
  currencySymbol: String,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.weight(1f),
    ) {
      ShiftColorDot(
        colorHex = shift.colorHex,
        size = 22.dp,
      )
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = shift.name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        val details = buildList {
          if (shift.durationHours > 0.0) {
            add(
              "${Formatters.formatTimeMinutes(shift.startTimeMinutes)}–${Formatters.formatTimeMinutes(shift.endTimeMinutes)}"
            )
            add(Formatters.formatHours(shift.durationHours))
          } else {
            add("Нерабочий день")
          }
          if (shift.defaultPayRate > 0.0) {
            add(Formatters.formatMoney(shift.defaultPayRate, currencySymbol))
          }
        }.joinToString(" · ")
        Text(
          text = details,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Icon(
      imageVector = Icons.Outlined.Edit,
      contentDescription = "Редактировать ${shift.name}",
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(20.dp),
    )
  }
}
