package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.Formatters
import java.time.Month
import java.time.YearMonth

@Composable
fun OneUiCard(
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surface,
  borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
  cornerRadius: Dp = 24.dp,
  content: @Composable ColumnScope.() -> Unit,
) {
  Card(
    modifier = modifier,
    shape = RoundedCornerShape(cornerRadius),
    colors = CardDefaults.cardColors(containerColor = containerColor),
    border = BorderStroke(1.dp, borderColor),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    content = content,
  )
}

@Composable
fun ShiftColorDot(
  colorHex: Long,
  modifier: Modifier = Modifier,
  size: Dp = 14.dp,
) {
  Box(
    modifier =
      modifier
        .size(size)
        .clip(androidx.compose.foundation.shape.CircleShape)
        .background(Color(colorHex))
  )
}

@Composable
fun ShiftNamePill(
  name: String,
  colorHex: Long,
  modifier: Modifier = Modifier,
) {
  val bgColor = Color(colorHex)
  val contentColor = if (bgColor.luminance() > 0.55f) Color(0xFF0F172A) else Color.White

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(9.dp),
    color = bgColor,
  ) {
    Text(
      text = name,
      color = contentColor,
      fontSize = 11.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}

@Composable
fun ShiftBadge(
  shortCode: String,
  colorHex: Long,
  modifier: Modifier = Modifier,
  size: Dp = 28.dp,
  fontSize: TextUnit = 12.sp,
  isOverridden: Boolean = false,
) {
  val bgColor = Color(colorHex)
  val contentColor = if (bgColor.luminance() > 0.55f) Color(0xFF0F172A) else Color.White

  Surface(
    modifier = modifier.size(width = if (shortCode.length > 1) size + 6.dp else size, height = size),
    shape = RoundedCornerShape(9.dp),
    color = bgColor,
    border =
      if (isOverridden) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurface)
      } else null,
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = shortCode,
        color = contentColor,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun MonthYearPickerDialog(
  initialYearMonth: YearMonth,
  onDismiss: () -> Unit,
  onConfirm: (YearMonth) -> Unit,
) {
  var selectedYear by remember(initialYearMonth) { mutableIntStateOf(initialYearMonth.year) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = { if (selectedYear > 2015) selectedYear-- }) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = "Предыдущий год",
          )
        }
        Text(
          text = selectedYear.toString(),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
        )
        IconButton(onClick = { if (selectedYear < 2045) selectedYear++ }) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Следующий год",
          )
        }
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val months = Month.entries.chunked(3)
        months.forEach { rowMonths ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            rowMonths.forEach { month ->
              val isCurrent =
                selectedYear == initialYearMonth.year && month == initialYearMonth.month
              Box(
                modifier =
                  Modifier.weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                      if (isCurrent) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .clickable { onConfirm(YearMonth.of(selectedYear, month)) },
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = Formatters.monthShortName(month),
                  style = MaterialTheme.typography.labelLarge,
                  color =
                    if (isCurrent) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(4.dp))
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Закрыть") }
    },
  )
}
