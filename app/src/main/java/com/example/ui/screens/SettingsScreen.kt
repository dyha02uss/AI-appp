package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.data.cloud.onGoogleSignInClicked
import com.example.data.prefs.AppPreferences
import com.example.data.prefs.CalendarFontSize
import com.example.data.prefs.CurrencyOption
import com.example.data.prefs.IncomeMode
import com.example.data.prefs.ThemeMode
import com.example.domain.AdditionalIncomeItem
import com.example.domain.Formatters
import com.example.domain.RussianHolidays
import com.example.domain.buildCalendarCellPills
import com.example.ui.components.OneUiCard
import com.example.ui.theme.ExtraIncomeDark
import com.example.ui.theme.ExtraIncomeLight
import com.example.ui.theme.TodayHighlightDark
import com.example.ui.theme.TodayHighlightLight
import com.example.ui.viewmodel.CloudSyncStatus
import com.example.ui.viewmodel.MainUiState
import com.example.widget.ShiftWidgetProvider
import com.google.firebase.auth.FirebaseUser
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale

private enum class SettingsTab(val title: String) {
  GENERAL("Общие"),
  CALENDAR("Календарь"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  uiState: MainUiState,
  authUser: FirebaseUser?,
  syncStatus: CloudSyncStatus?,
  onAuthSuccess: () -> Unit,
  onSyncNow: () -> Unit,
  onSignOut: () -> Unit,
  onSelectCurrency: (CurrencyOption) -> Unit,
  onSelectTheme: (ThemeMode) -> Unit,
  onSelectIncomeMode: (IncomeMode) -> Unit,
  onSelectWidgetAlpha: (Int) -> Unit,
  onToggleWeekNumbers: (Boolean) -> Unit,
  onToggleHolidays: (Boolean) -> Unit,
  onToggleHighlightSaturday: (Boolean) -> Unit,
  onToggleHighlightSunday: (Boolean) -> Unit,
  onSelectCalendarFontSize: (CalendarFontSize) -> Unit,
  onSelectCellFillPercent: (Int) -> Unit,
  onSelectCalendarElementCount: (Int) -> Unit,
  onExportBackup: (android.content.ContentResolver, android.net.Uri) -> Unit,
  onImportBackup: (android.content.ContentResolver, android.net.Uri) -> Unit,
  onPickSalaryScreenshot: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var isAuthLoading by remember { mutableStateOf(false) }
  var authError by remember { mutableStateOf<String?>(null) }
  var activeTab by rememberSaveable { mutableStateOf(SettingsTab.GENERAL) }

  val exportLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
      if (uri != null) {
        onExportBackup(context.contentResolver, uri)
      }
    }

  val importLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
      if (uri != null) {
        onImportBackup(context.contentResolver, uri)
      }
    }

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
      Text(
        text = "Настройки",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
      )

      // Sub-tabs: Общие | Календарь
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          SettingsTab.entries.forEach { tab ->
            val selected = tab == activeTab
            Surface(
              onClick = { activeTab = tab },
              shape = RoundedCornerShape(12.dp),
              color =
                if (selected) MaterialTheme.colorScheme.primary
                else Color.Transparent,
              modifier =
                Modifier.weight(1f)
                  .height(42.dp)
                  .testTag("settings_tab_${tab.name.lowercase()}"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = tab.title,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color =
                    if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      if (activeTab == SettingsTab.CALENDAR) {
        CalendarSettingsTabContent(
          prefs = uiState.preferences,
          onToggleWeekNumbers = onToggleWeekNumbers,
          onToggleHolidays = onToggleHolidays,
          onToggleHighlightSaturday = onToggleHighlightSaturday,
          onToggleHighlightSunday = onToggleHighlightSunday,
          onSelectCalendarFontSize = onSelectCalendarFontSize,
          onSelectCellFillPercent = onSelectCellFillPercent,
          onSelectCalendarElementCount = onSelectCalendarElementCount,
        )
        Spacer(modifier = Modifier.height(12.dp))
        return@Column
      }

      // 1. Google Cloud Sync Card
      OneUiCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector =
                when {
                  authUser == null -> Icons.Outlined.CloudOff
                  syncStatus is CloudSyncStatus.Error -> Icons.Outlined.ErrorOutline
                  syncStatus is CloudSyncStatus.Syncing -> Icons.Outlined.CloudSync
                  else -> Icons.Outlined.CloudDone
                },
              contentDescription = null,
              tint =
                when {
                  authUser == null -> MaterialTheme.colorScheme.secondary
                  syncStatus is CloudSyncStatus.Error -> MaterialTheme.colorScheme.error
                  else -> MaterialTheme.colorScheme.primary
                },
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Автосинхронизация через Google",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text =
                  if (authUser == null) {
                    "Привяжите почту Google, чтобы смены, доходы и заметки автоматически сохранялись в облаке"
                  } else {
                    when (syncStatus) {
                      is CloudSyncStatus.Syncing -> "Синхронизация данных..."
                      is CloudSyncStatus.Synced -> {
                        val timeText =
                          SimpleDateFormat("HH:mm", Locale.getDefault())
                            .format(Date(syncStatus.syncedAtMillis))
                        "Автоматически синхронизировано в $timeText"
                      }
                      is CloudSyncStatus.Error -> "Ошибка: ${syncStatus.message}"
                      null -> "Облако подключено"
                    }
                  },
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (syncStatus is CloudSyncStatus.Error) MaterialTheme.colorScheme.error
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          if (authUser == null) {
            if (authError != null) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = authError!!,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.padding(12.dp),
                )
              }
            }

            Button(
              onClick = {
                authError = null
                isAuthLoading = true
                onGoogleSignInClicked(
                  context = context,
                  credentialManager = credentialManager,
                  onAuthSuccess = {
                    isAuthLoading = false
                    onAuthSuccess()
                  },
                  onAuthError = { msg ->
                    isAuthLoading = false
                    authError = msg
                  },
                  scope = scope,
                  onAuthCancelled = { isAuthLoading = false },
                )
              },
              enabled = !isAuthLoading,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("google_sign_in_button"),
            ) {
              if (isAuthLoading) {
                CircularProgressIndicator(
                  modifier = Modifier.size(20.dp),
                  color = MaterialTheme.colorScheme.onPrimary,
                  strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Подключение...")
              } else {
                Icon(
                  imageVector = Icons.Outlined.AccountCircle,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Войти через Google")
              }
            }
          } else {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.AccountCircle,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = authUser.displayName?.takeIf { it.isNotBlank() } ?: "Аккаунт Google",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = authUser.email ?: authUser.uid,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = onSyncNow,
                enabled = syncStatus !is CloudSyncStatus.Syncing,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("sync_now_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Sync,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                  text = "Синхронизировать",
                  style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    letterSpacing = (-0.2).sp,
                  ),
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.height(48.dp).testTag("google_sign_out_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.Logout,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                  text = "Выйти",
                  style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                  maxLines = 1,
                  softWrap = false,
                )
              }
            }
          }
        }
      }

      // 2. Currency Card
      OneUiCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Payments,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(
                text = "Валюта",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = uiState.preferences.currency.titleRu,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            val currency = CurrencyOption.RUB
            Surface(
              onClick = { onSelectCurrency(currency) },
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
              border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
              modifier = Modifier.testTag("currency_${currency.code}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = currency.symbol,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                  text = currency.titleRu,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
            }
          }
        }
      }

      // 3. Theme Card
      OneUiCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(bottom = 4.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.DarkMode,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Тема оформления",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }

          ThemeMode.entries.forEachIndexed { idx, mode ->
            if (idx > 0) {
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onSelectTheme(mode) }
                  .padding(vertical = 8.dp)
                  .testTag("theme_${mode.key}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = mode == uiState.preferences.themeMode,
                onClick = { onSelectTheme(mode) },
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                  text = mode.titleRu,
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.Medium,
                )
                Text(
                  text = mode.subtitleRu,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      // 4. Income Calculation Mode Card
      OneUiCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "Режим расчёта дохода",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 4.dp),
          )

          IncomeMode.entries.forEachIndexed { idx, mode ->
            if (idx > 0) {
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onSelectIncomeMode(mode) }
                  .padding(vertical = 8.dp)
                  .testTag("income_mode_${mode.key}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = mode == uiState.preferences.incomeMode,
                onClick = { onSelectIncomeMode(mode) },
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                  text = mode.titleRu,
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.Medium,
                )
                Text(
                  text = mode.subtitleRu,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      // 5. Backup & Restore Card
      OneUiCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Backup,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(
                text = "Резервное копирование",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Экспорт и импорт всех смен, графиков и доходов в JSON",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = {
                val fileName = "smeny_backup_${LocalDate.now()}.json"
                exportLauncher.launch(fileName)
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("export_json_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.FileUpload,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Экспорт")
            }

            OutlinedButton(
              onClick = {
                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("import_json_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.FileDownload,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Импорт")
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.AddPhotoAlternate,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Внести доход со скриншота",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Выберите скриншот календаря — год, месяц, числа и суммы за день перенесутся в календарь",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          OutlinedButton(
            onClick = onPickSalaryScreenshot,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("import_salary_screenshot_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.AddPhotoAlternate,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Выбрать скриншот",
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }

      // 6. Home Screen Widget Card
      OneUiCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Widgets,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(
                text = "Виджет рабочего графика",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Показывает график от 2 до 4 недель с доходом за каждый день. Размер можно менять на рабочем столе.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

          var sliderTransparency by
            remember(uiState.preferences.widgetBackgroundAlpha) {
              mutableFloatStateOf((100 - uiState.preferences.widgetBackgroundAlpha).toFloat())
            }
          val transparencyPct = sliderTransparency.toInt().coerceIn(0, 100)

          WidgetTransparencyPreview(
            transparencyPct = transparencyPct,
            prefs = uiState.preferences,
          )

          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Прозрачность фона виджета",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
              ) {
                Text(
                  text = "$transparencyPct%",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }

            Slider(
              value = sliderTransparency,
              onValueChange = { sliderTransparency = it },
              onValueChangeFinished = {
                val newAlpha = (100 - sliderTransparency.toInt()).coerceIn(0, 100)
                onSelectWidgetAlpha(newAlpha)
              },
              valueRange = 0f..100f,
              modifier = Modifier.fillMaxWidth().testTag("widget_opacity_slider"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "0% — плотный",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "100% — прозрачный",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          OutlinedButton(
            onClick = {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = AppWidgetManager.getInstance(context)
                val provider = ComponentName(context, ShiftWidgetProvider::class.java)
                if (manager.isRequestPinAppWidgetSupported) {
                  manager.requestPinAppWidget(provider, null, null)
                } else {
                  Toast.makeText(
                    context,
                    "Добавьте виджет «Смены» через меню виджетов на рабочем столе",
                    Toast.LENGTH_LONG,
                  ).show()
                }
              } else {
                Toast.makeText(
                  context,
                  "Добавьте виджет «Смены» через меню виджетов на рабочем столе",
                  Toast.LENGTH_LONG,
                ).show()
              }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pin_widget_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Widgets,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Добавить виджет на экран")
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun WidgetTransparencyPreview(
  transparencyPct: Int,
  prefs: AppPreferences,
) {
  val bgAlpha = ((100 - transparencyPct).coerceIn(0, 100) / 100f)
  val emptyCellAlpha = (bgAlpha * 0.55f).coerceIn(48f / 255f, 190f / 255f)
  val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

  val widgetBgColor = if (isDarkTheme) Color(0xFF121212) else Color(0xFFF8FAFD)
  val widgetBorderColor = if (isDarkTheme) Color(0xFF27272E) else Color(0xFFE2E8F0)
  val widgetPrimaryText = if (isDarkTheme) Color(0xFFF8FAFC) else Color(0xFF0F172A)
  val widgetSecondaryText = if (isDarkTheme) Color(0xFF9CA3AF) else Color(0xFF5A6578)
  val widgetAccent = if (isDarkTheme) Color(0xFF60A5FA) else Color(0xFF2563EB)
  val widgetWeekendRed = if (isDarkTheme) Color(0xFFF87171) else Color(0xFFDC2626)
  val emptyBadgeColor = if (isDarkTheme) Color(0xFF27272E) else Color(0xFFE2E8F0)

  val titleFontSp =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> 11.5.sp
      CalendarFontSize.MEDIUM -> 13.sp
      CalendarFontSize.LARGE -> 14.5.sp
    }
  val dowFontSp =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> 9.sp
      CalendarFontSize.MEDIUM -> 10.sp
      CalendarFontSize.LARGE -> 11.sp
    }
  val dayNumFontSp =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> 9.5.sp
      CalendarFontSize.MEDIUM -> 10.5.sp
      CalendarFontSize.LARGE -> 12.sp
    }
  val payFontOffset =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> -0.8f
      CalendarFontSize.MEDIUM -> 0f
      CalendarFontSize.LARGE -> 1.0f
    }

  val today = remember { LocalDate.now() }
  val mondayOfCurrentWeek = remember(today) {
    today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
  }
  val monthTitle = remember(today) { Formatters.formatMonthYear(YearMonth.from(today)) }

  val workShiftColor = Color(0xFF10B981)
  val vacationColor = Color(0xFFF59E0B)
  val extraIncomeColor = if (isDarkTheme) ExtraIncomeDark else ExtraIncomeLight
  val sampleExtras = remember {
    listOf(
      AdditionalIncomeItem(1500.0),
      AdditionalIncomeItem(800.0),
      AdditionalIncomeItem(2200.0),
      AdditionalIncomeItem(600.0),
    )
  }
  val widgetRowHeight = (42 + ((prefs.calendarElementCount - 1).coerceAtLeast(0) * 11)).dp

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = "Предпросмотр виджета",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontWeight = FontWeight.Medium,
    )

    // Colorful wallpaper backdrop so transparency changes are immediately clear
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(20.dp))
          .background(
            Brush.linearGradient(
              colors = listOf(Color(0xFF1D4ED8), Color(0xFF7C3AED), Color(0xFF0D9488))
            )
          )
          .padding(12.dp)
          .testTag("widget_transparency_preview"),
    ) {
      // Soft decorative wallpaper circles behind the widget
      Box(
        modifier =
          Modifier.size(84.dp)
            .align(Alignment.TopStart)
            .offset(x = (-14).dp, y = (-16).dp)
            .clip(CircleShape)
            .background(Color(0xFF38BDF8).copy(alpha = 0.45f))
      )
      Box(
        modifier =
          Modifier.size(96.dp)
            .align(Alignment.BottomEnd)
            .offset(x = 18.dp, y = 20.dp)
            .clip(CircleShape)
            .background(Color(0xFFF472B6).copy(alpha = 0.40f))
      )

      // Simulated Widget Card
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(widgetBgColor.copy(alpha = bgAlpha))
            .border(1.dp, widgetBorderColor.copy(alpha = bgAlpha.coerceAtLeast(0.25f)), RoundedCornerShape(18.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        // Centered Month Header + Refresh Icon
        Box(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = monthTitle,
            color = widgetPrimaryText,
            fontSize = titleFontSp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
          )
          Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = null,
            tint = widgetSecondaryText,
            modifier = Modifier.size(16.dp).align(Alignment.CenterEnd),
          )
        }

        // Weekday labels
        Row(modifier = Modifier.fillMaxWidth()) {
          Formatters.weekDaysShort.forEachIndexed { idx, label ->
            val isRedDow =
              (idx == 5 && prefs.highlightSaturday) ||
                (idx == 6 && prefs.highlightSunday)
            Text(
              text = label,
              fontSize = dowFontSp,
              fontWeight = FontWeight.Bold,
              color = if (isRedDow) widgetWeekendRed else widgetSecondaryText,
              textAlign = TextAlign.Center,
              modifier = Modifier.weight(1f),
            )
          }
        }

        // 2 preview weeks matching the widget layout
        for (weekIndex in 0 until 2) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            for (dayInWeek in 0 until 7) {
              val offset = weekIndex * 7 + dayInWeek
              val cellDate = mondayOfCurrentWeek.plusDays(offset.toLong())
              val isToday = cellDate == today
              val isRedWeekend =
                (cellDate.dayOfWeek == DayOfWeek.SATURDAY && prefs.highlightSaturday) ||
                  (cellDate.dayOfWeek == DayOfWeek.SUNDAY && prefs.highlightSunday)
              val isHoliday = prefs.showHolidays && RussianHolidays.isHoliday(cellDate)
              val cycleIdx = offset % 4
              val shiftColor: Color? =
                when {
                  offset == 12 -> vacationColor
                  cycleIdx == 0 || cycleIdx == 1 -> workShiftColor
                  else -> null
                }
              val samplePay: Double =
                when {
                  offset == 12 -> 2500.0
                  cycleIdx == 0 -> 4500.0
                  cycleIdx == 1 -> 10000.0
                  else -> 0.0
                }
              val cellPills =
                when (offset) {
                  1 -> buildCalendarCellPills(samplePay, sampleExtras, prefs.calendarElementCount)
                  0 -> buildCalendarCellPills(samplePay, listOf(AdditionalIncomeItem(1200.0)), prefs.calendarElementCount)
                  else -> buildCalendarCellPills(samplePay, emptyList(), prefs.calendarElementCount)
                }

              val todayColor = if (isDarkTheme) TodayHighlightDark else TodayHighlightLight
              val baseCellBg =
                if (shiftColor != null) {
                  shiftColor.copy(alpha = 95f / 255f)
                } else {
                  emptyBadgeColor.copy(alpha = emptyCellAlpha)
                }
              val cellBg =
                if (isToday) {
                  todayColor.copy(alpha = if (isDarkTheme) 0.23f else 0.20f).compositeOver(baseCellBg)
                } else {
                  baseCellBg
                }

              Column(
                modifier =
                  Modifier.weight(1f)
                    .height(widgetRowHeight)
                    .clip(RoundedCornerShape(8.dp))
                    .background(cellBg)
                    .then(
                      if (isToday) {
                        Modifier.border(2.dp, todayColor, RoundedCornerShape(8.dp))
                      } else {
                        Modifier
                      }
                    )
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
              ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                  Box(
                    modifier =
                      Modifier.align(Alignment.TopCenter)
                        .then(
                          if (isToday) {
                            Modifier
                              .defaultMinSize(minWidth = 18.dp, minHeight = 15.dp)
                              .clip(CircleShape)
                              .background(todayColor)
                              .padding(horizontal = 4.dp, vertical = 0.5.dp)
                          } else {
                            Modifier
                          }
                        ),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = cellDate.dayOfMonth.toString(),
                      fontSize = dayNumFontSp,
                      fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Bold,
                      color =
                        when {
                          isToday -> Color.White
                          isHoliday || isRedWeekend -> widgetWeekendRed
                          else -> widgetPrimaryText
                        },
                    )
                  }

                  if (isHoliday) {
                    Box(
                      modifier =
                        Modifier.align(Alignment.TopEnd)
                          .padding(top = 2.dp, end = 1.dp)
                          .size(4.dp)
                          .clip(CircleShape)
                          .background(widgetWeekendRed)
                    )
                  }
                }

                if (cellPills.isNotEmpty()) {
                  val countPenalty = if (cellPills.size >= 3) -0.8f else 0f
                  Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(1.5.dp),
                  ) {
                    cellPills.forEach { pill ->
                      val payText = Formatters.formatFullCellMoney(pill.amount, prefs.currency.symbol)
                      val basePaySp = if (payText.length >= 8) 6.5f else 7.5f
                      val payFontSp = (basePaySp + payFontOffset + countPenalty).coerceAtLeast(5.5f).sp
                      val pillColor =
                        if (pill.isExtra) extraIncomeColor
                        else lerp(shiftColor ?: widgetAccent, Color.White, 0.24f).copy(alpha = 0.95f)
                      val pillTextColor =
                        if (pill.isExtra) Color.White
                        else if (pillColor.luminance() > 0.58f) Color(0xFF0F172A) else Color.White
                      Box(
                        modifier =
                          Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(pillColor)
                            .padding(horizontal = 1.dp, vertical = 0.8.dp),
                        contentAlignment = Alignment.Center,
                      ) {
                        Text(
                          text = payText,
                          fontSize = payFontSp,
                          lineHeight = (payFontSp.value + 1f).sp,
                          fontWeight = FontWeight.Bold,
                          color = pillTextColor,
                          maxLines = 1,
                          softWrap = false,
                          textAlign = TextAlign.Center,
                        )
                      }
                    }
                  }
                } else {
                  Spacer(modifier = Modifier.height(6.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CalendarSettingsTabContent(
  prefs: AppPreferences,
  onToggleWeekNumbers: (Boolean) -> Unit,
  onToggleHolidays: (Boolean) -> Unit,
  onToggleHighlightSaturday: (Boolean) -> Unit,
  onToggleHighlightSunday: (Boolean) -> Unit,
  onSelectCalendarFontSize: (CalendarFontSize) -> Unit,
  onSelectCellFillPercent: (Int) -> Unit,
  onSelectCalendarElementCount: (Int) -> Unit,
) {
  // 1. Live Preview Card
  OneUiCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column {
        Text(
          text = "Предпросмотр календаря",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Так календарь будет выглядеть после применения настроек",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      CalendarSettingsPreview(prefs = prefs)
    }
  }

  // 2. Display Toggles Card
  OneUiCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CalendarToggleRow(
        title = "Отображать номера недель",
        subtitle = "Номера в стандарте ISO 8601",
        checked = prefs.showWeekNumbers,
        onCheckedChange = onToggleWeekNumbers,
        testTag = "setting_week_numbers",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

      CalendarToggleRow(
        title = "Показывать праздники",
        subtitle = "Праздники: Россия",
        checked = prefs.showHolidays,
        onCheckedChange = onToggleHolidays,
        testTag = "setting_holidays",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

      CalendarToggleRow(
        title = "Суббота выходной",
        subtitle = "Подсвечивать красным",
        checked = prefs.highlightSaturday,
        onCheckedChange = onToggleHighlightSaturday,
        testTag = "setting_saturday_weekend",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

      CalendarToggleRow(
        title = "Воскресенье выходной",
        subtitle = "Подсвечивать красным",
        checked = prefs.highlightSunday,
        onCheckedChange = onToggleHighlightSunday,
        testTag = "setting_sunday_weekend",
      )
    }
  }

  // 3. Font Size & Cell Fill Card
  OneUiCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Размер шрифта",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CalendarFontSize.entries.forEach { sizeOption ->
            val selected = prefs.calendarFontSize == sizeOption
            Surface(
              onClick = { onSelectCalendarFontSize(sizeOption) },
              shape = RoundedCornerShape(14.dp),
              color =
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              border =
                if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier =
                Modifier.weight(1f)
                  .height(46.dp)
                  .testTag("setting_font_${sizeOption.key}"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = sizeOption.titleRu,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color =
                    if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Заливка ячейки",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(0, 25, 50, 100).forEach { fillPct ->
            val selected = prefs.cellFillPercent == fillPct
            Surface(
              onClick = { onSelectCellFillPercent(fillPct) },
              shape = RoundedCornerShape(14.dp),
              color =
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              border =
                if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier =
                Modifier.weight(1f)
                  .height(46.dp)
                  .testTag("setting_fill_$fillPct"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = "$fillPct%",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color =
                    if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "Количество элементов",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Количество сумм в ячейке для внесения дополнительных доходов (от 2 до 5)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          (2..5).forEach { count ->
            val selected = prefs.calendarElementCount == count
            Surface(
              onClick = { onSelectCalendarElementCount(count) },
              shape = RoundedCornerShape(14.dp),
              color =
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              border =
                if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier =
                Modifier.weight(1f)
                  .height(46.dp)
                  .testTag("setting_element_count_$count"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = count.toString(),
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color =
                    if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CalendarToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable { onCheckedChange(!checked) }
        .padding(vertical = 4.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(
      modifier = Modifier.weight(1f).padding(end = 12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
    )
  }
}

@Composable
private fun CalendarSettingsPreview(prefs: AppPreferences) {
  val isDarkBackground = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val weekendRed = if (isDarkBackground) Color(0xFFF87171) else Color(0xFFDC2626)
  val fillAlpha = (prefs.cellFillPercent.coerceIn(0, 100) / 100f)

  val weekdayFontSp =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> 10.sp
      CalendarFontSize.MEDIUM -> 11.sp
      CalendarFontSize.LARGE -> 12.sp
    }
  val dayNumSizeSp =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> 11.sp
      CalendarFontSize.MEDIUM -> 13.sp
      CalendarFontSize.LARGE -> 15.sp
    }
  val weekNumSizeSp =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> 9.sp
      CalendarFontSize.MEDIUM -> 10.sp
      CalendarFontSize.LARGE -> 11.sp
    }
  val baseCellHeight =
    when (prefs.calendarFontSize) {
      CalendarFontSize.SMALL -> 54.dp
      CalendarFontSize.MEDIUM -> 60.dp
      CalendarFontSize.LARGE -> 66.dp
    }

  // Sample 2 weeks of May 2026 (includes 1 мая & 9 мая Russian holidays + Sat/Sun)
  val sampleMonday = remember { LocalDate.of(2026, 4, 27) }
  val workShiftColor = Color(0xFF10B981)
  val vacationColor = Color(0xFFF59E0B)
  val extraIncomeColor = if (isDarkBackground) ExtraIncomeDark else ExtraIncomeLight
  val sampleExtras = remember {
    listOf(
      AdditionalIncomeItem(1500.0),
      AdditionalIncomeItem(800.0),
      AdditionalIncomeItem(2200.0),
      AdditionalIncomeItem(600.0),
    )
  }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth().testTag("calendar_settings_preview"),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Май 2026",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 4.dp),
      )

      // Weekday header row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (prefs.showWeekNumbers) {
          Text(
            text = "№",
            fontSize = (weekdayFontSp.value - 1f).sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(20.dp),
          )
        }
        Formatters.weekDaysShort.forEachIndexed { index, label ->
          val isHighlightedWeekend =
            (index == 5 && prefs.highlightSaturday) ||
              (index == 6 && prefs.highlightSunday)
          Text(
            text = label,
            fontSize = weekdayFontSp,
            fontWeight = FontWeight.SemiBold,
            color =
              if (isHighlightedWeekend) weekendRed
              else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
          )
        }
      }

      // 2 sample weeks
      for (weekRow in 0 until 2) {
        val rowMonday = sampleMonday.plusWeeks(weekRow.toLong())
        val isoWeek = rowMonday.get(WeekFields.ISO.weekOfWeekBasedYear())
        val maxPillsInSampleRow =
          if (weekRow == 0) prefs.calendarElementCount.coerceIn(2, 5)
          else 2
        val rowHeight = baseCellHeight + ((maxPillsInSampleRow - 1).coerceAtLeast(0) * 14).dp

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (prefs.showWeekNumbers) {
            Box(
              modifier = Modifier.width(20.dp).height(rowHeight),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = isoWeek.toString(),
                fontSize = weekNumSizeSp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
              )
            }
          }

          for (col in 0 until 7) {
            val offset = weekRow * 7 + col
            val date = sampleMonday.plusDays(offset.toLong())
            val isHoliday = prefs.showHolidays && RussianHolidays.isHoliday(date)
            val isRedWeekend =
              (date.dayOfWeek == DayOfWeek.SATURDAY && prefs.highlightSaturday) ||
                (date.dayOfWeek == DayOfWeek.SUNDAY && prefs.highlightSunday)

            val shiftColor: Color? =
              when {
                offset == 10 -> vacationColor
                offset % 4 == 0 || offset % 4 == 1 -> workShiftColor
                else -> null
              }
            val samplePay: Double =
              when {
                offset == 10 -> 2500.0
                offset % 4 == 0 -> 4500.0
                offset % 4 == 1 -> 10000.0
                else -> 0.0
              }
            val cellPills =
              when (offset) {
                1 -> buildCalendarCellPills(samplePay, sampleExtras, prefs.calendarElementCount)
                8 -> buildCalendarCellPills(samplePay, listOf(AdditionalIncomeItem(1200.0)), prefs.calendarElementCount)
                else -> buildCalendarCellPills(samplePay, emptyList(), prefs.calendarElementCount)
              }

            val isSampleToday = offset == 8
            val todayColor = if (isDarkBackground) TodayHighlightDark else TodayHighlightLight

            val baseBgColor =
              when {
                shiftColor != null && fillAlpha > 0f -> shiftColor.copy(alpha = fillAlpha)
                shiftColor != null -> Color.Transparent
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
              }
            val bgColor =
              if (isSampleToday) {
                todayColor.copy(alpha = if (shiftColor != null && fillAlpha > 0f) 0.20f else 0.18f)
                  .compositeOver(baseBgColor)
              } else {
                baseBgColor
              }
            val borderStroke =
              when {
                isSampleToday -> BorderStroke(2.dp, todayColor)
                shiftColor != null && fillAlpha == 0f -> BorderStroke(1.5.dp, shiftColor)
                shiftColor != null -> BorderStroke(1.dp, shiftColor.copy(alpha = 0.45f))
                else -> null
              }

            val solidShiftTextContrast =
              if (shiftColor != null && prefs.cellFillPercent >= 100) {
                if (shiftColor.luminance() > 0.58f) Color(0xFF0F172A) else Color.White
              } else {
                null
              }

            val dayColor =
              when {
                isSampleToday -> Color.White
                solidShiftTextContrast != null -> {
                  if ((isHoliday || isRedWeekend) && shiftColor!!.luminance() > 0.65f) {
                    Color(0xFFDC2626)
                  } else {
                    solidShiftTextContrast
                  }
                }
                isHoliday || isRedWeekend -> weekendRed
                date.monthValue == 4 -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.onSurface
              }

            Column(
              modifier =
                Modifier.weight(1f)
                  .height(rowHeight)
                  .clip(RoundedCornerShape(10.dp))
                  .background(bgColor)
                  .then(
                    if (borderStroke != null) {
                      Modifier.border(borderStroke, RoundedCornerShape(10.dp))
                    } else {
                      Modifier
                    }
                  )
                  .padding(horizontal = 2.dp, vertical = 4.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    if (isSampleToday) {
                      Modifier
                        .defaultMinSize(minWidth = 18.dp, minHeight = 16.dp)
                        .clip(CircleShape)
                        .background(todayColor)
                        .padding(horizontal = 3.dp, vertical = 0.5.dp)
                    } else {
                      Modifier
                    },
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = date.dayOfMonth.toString(),
                    fontSize = dayNumSizeSp,
                    fontWeight = if (isSampleToday || isHoliday) FontWeight.ExtraBold else FontWeight.Bold,
                    color = dayColor,
                  )
                }
                if (isHoliday) {
                  Box(
                    modifier =
                      Modifier.size(5.dp)
                        .clip(CircleShape)
                        .background(
                          if (solidShiftTextContrast != null && shiftColor!!.luminance() <= 0.65f) {
                            Color(0xFFFCA5A5)
                          } else {
                            weekendRed
                          }
                        )
                  )
                }
              }

              if (cellPills.isNotEmpty()) {
                val sizeOffset =
                  when (prefs.calendarFontSize) {
                    CalendarFontSize.SMALL -> -0.8f
                    CalendarFontSize.MEDIUM -> 0f
                    CalendarFontSize.LARGE -> 0.8f
                  }
                val multiPenalty = if (cellPills.size >= 3) -0.5f else 0f
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  verticalArrangement = Arrangement.spacedBy(1.5.dp),
                ) {
                  cellPills.forEach { pill ->
                    val fullText = Formatters.formatFullCellMoney(pill.amount, prefs.currency.symbol)
                    val baseSize =
                      when {
                        fullText.length >= 8 -> 6.5f
                        fullText.length >= 7 -> 7.5f
                        else -> 8.5f
                      }
                    val pillFontSize = (baseSize + sizeOffset + multiPenalty).coerceAtLeast(5.5f).sp
                    val lift = if (prefs.cellFillPercent >= 100) 0.42f else 0.24f
                    val pillBgColor =
                      if (pill.isExtra) extraIncomeColor
                      else lerp(shiftColor ?: MaterialTheme.colorScheme.primary, Color.White, lift).copy(alpha = 0.92f)
                    val pillTextColor =
                      if (pill.isExtra) Color.White
                      else if (pillBgColor.luminance() > 0.58f) Color(0xFF0F172A) else Color.White

                    Box(
                      modifier =
                        Modifier.fillMaxWidth()
                          .clip(RoundedCornerShape(4.dp))
                          .background(pillBgColor)
                          .padding(horizontal = 1.dp, vertical = 1.dp),
                      contentAlignment = Alignment.Center,
                    ) {
                      Text(
                        text = fullText,
                        fontSize = pillFontSize,
                        lineHeight = (pillFontSize.value + 1f).sp,
                        fontWeight = FontWeight.Bold,
                        color = pillTextColor,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                      )
                    }
                  }
                }
              } else {
                Spacer(modifier = Modifier.height(10.dp))
              }
            }
          }
        }
      }
    }
  }
}
