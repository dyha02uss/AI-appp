package com.example.data.ai

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.LocalDate
import java.time.YearMonth
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class OcrToken(
  val text: String,
  val left: Int,
  val top: Int,
  val right: Int,
  val bottom: Int,
) {
  val centerX: Float get() = (left + right) / 2f
  val centerY: Float get() = (top + bottom) / 2f
  val width: Int get() = (right - left).coerceAtLeast(1)
  val height: Int get() = (bottom - top).coerceAtLeast(1)
}

class LocalCalendarOcrParser {

  suspend fun recognizeAndParse(
    bitmap: Bitmap,
    today: LocalDate = LocalDate.now(),
    fallbackYearMonth: YearMonth = YearMonth.now().minusMonths(1),
  ): NalabeScreenshotParseResult {
    val visionText = recognizeText(bitmap)
    val tokens = extractTokens(visionText, bitmap.width)
    return parseTokens(
      tokens = tokens,
      imageWidth = bitmap.width,
      imageHeight = bitmap.height,
      today = today,
      fallbackYearMonth = fallbackYearMonth,
    )
  }

  private suspend fun recognizeText(bitmap: Bitmap): Text =
    suspendCancellableCoroutine { cont ->
      val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
      val image = InputImage.fromBitmap(bitmap, 0)
      recognizer
        .process(image)
        .addOnSuccessListener { result ->
          recognizer.close()
          if (cont.isActive) cont.resume(result)
        }
        .addOnFailureListener { error ->
          recognizer.close()
          if (cont.isActive) cont.resumeWithException(error)
        }
    }

  private fun extractTokens(visionText: Text, imageWidth: Int): List<OcrToken> {
    val tokens = mutableListOf<OcrToken>()
    for (block in visionText.textBlocks) {
      for (line in block.lines) {
        val elements = line.elements.filter { it.boundingBox != null }
        if (elements.isEmpty()) {
          val box = line.boundingBox ?: continue
          tokens.add(OcrToken(line.text, box.left, box.top, box.right, box.bottom))
          continue
        }
        // Group adjacent elements separated only by a narrow space (e.g. "+27" + "000" -> "+27 000")
        // while splitting elements that sit across different calendar columns (e.g. "2" "3" "4" "5").
        val sortedElements = elements.sortedBy { it.boundingBox!!.left }
        var groupText = StringBuilder(sortedElements.first().text)
        var gLeft = sortedElements.first().boundingBox!!.left
        var gTop = sortedElements.first().boundingBox!!.top
        var gRight = sortedElements.first().boundingBox!!.right
        var gBottom = sortedElements.first().boundingBox!!.bottom

        for (i in 1 until sortedElements.size) {
          val el = sortedElements[i]
          val box = el.boundingBox!!
          val gap = box.left - gRight
          val charHeight = max(gBottom - gTop, box.height())
          val maxSameTokenGap = max(charHeight * 1.15f, imageWidth * 0.036f)
          val sameVerticalBand = abs(((gTop + gBottom) / 2f) - box.exactCenterY()) < charHeight * 0.9f
          val nextStartsSign = el.text.startsWith("+") || el.text.startsWith("-")
          val fitsSingleColumn = (box.right - gLeft) <= imageWidth * 0.155f

          if (sameVerticalBand && gap <= maxSameTokenGap && !nextStartsSign && fitsSingleColumn) {
            groupText.append(' ').append(el.text)
            gLeft = min(gLeft, box.left)
            gTop = min(gTop, box.top)
            gRight = max(gRight, box.right)
            gBottom = max(gBottom, box.bottom)
          } else {
            tokens.add(OcrToken(groupText.toString(), gLeft, gTop, gRight, gBottom))
            groupText = StringBuilder(el.text)
            gLeft = box.left
            gTop = box.top
            gRight = box.right
            gBottom = box.bottom
          }
        }
        tokens.add(OcrToken(groupText.toString(), gLeft, gTop, gRight, gBottom))
      }
    }
    return tokens
  }

  internal fun parseTokens(
    tokens: List<OcrToken>,
    imageWidth: Int,
    imageHeight: Int,
    today: LocalDate,
    fallbackYearMonth: YearMonth,
  ): NalabeScreenshotParseResult {
    if (imageWidth <= 0 || imageHeight <= 0 || tokens.isEmpty()) {
      throw IllegalStateException("На скриншоте не обнаружен текст")
    }

    // Filter out system status bar and bottom navigation bar
    val minBodyY = imageHeight * 0.03f
    val maxBodyY = imageHeight * 0.90f
    val bodyTokens = tokens.filter { it.centerY in minBodyY..maxBodyY }

    val detectedYear = detectYear(bodyTokens, imageHeight)
    val textDetectedMonth = detectMonthFromText(bodyTokens, imageHeight)

    // Try calendar 7-column grid recognition first
    val gridResult =
      tryParseCalendarGrid(
        tokens = bodyTokens,
        imageWidth = imageWidth,
        imageHeight = imageHeight,
        detectedYear = detectedYear,
        textDetectedMonth = textDetectedMonth,
        today = today,
        fallbackYearMonth = fallbackYearMonth,
      )
    if (gridResult != null) {
      return gridResult
    }

    // Fallback: vertical list with date + amount on the same row
    val listResult =
      tryParseListRows(
        tokens = bodyTokens,
        imageHeight = imageHeight,
        detectedYear = detectedYear,
        textDetectedMonth = textDetectedMonth,
        today = today,
        fallbackYearMonth = fallbackYearMonth,
      )
    if (listResult != null) {
      return listResult
    }

    throw IllegalStateException(
      "На скриншоте не найдено ни одного дня с суммой дохода. Проверьте, что числа хорошо видны."
    )
  }

  private fun detectYear(tokens: List<OcrToken>, imageHeight: Int): Int {
    val headerLimit = imageHeight * 0.30f
    val yearRegex = Regex("\\b(20[1-4][0-9])\\b")
    val headerMatch =
      tokens
        .filter { it.centerY <= headerLimit }
        .sortedBy { it.centerY }
        .firstNotNullOfOrNull { token ->
          yearRegex.find(token.text)?.groupValues?.get(1)?.toIntOrNull()
        }
    if (headerMatch != null && headerMatch in 2015..2045) {
      return headerMatch
    }
    return tokens.firstNotNullOfOrNull { token ->
      yearRegex.find(token.text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 2015..2045 }
    } ?: 0
  }

  private fun detectMonthFromText(tokens: List<OcrToken>, imageHeight: Int): Int {
    val headerTokens = tokens.filter { it.centerY <= imageHeight * 0.30f }
    for (token in headerTokens) {
      val norm = normalizeConfusables(token.text)
      for ((monthNum, patterns) in MONTH_PATTERNS) {
        if (patterns.any { norm.contains(it) }) {
          return monthNum
        }
      }
    }
    return 0
  }

  private fun normalizeConfusables(raw: String): String {
    val sb = StringBuilder(raw.length)
    for (ch in raw.lowercase()) {
      sb.append(
        when (ch) {
          'а', 'a' -> 'a'
          'в', 'b', '6' -> 'b'
          'с', 'c' -> 'c'
          'е', 'e', 'ё' -> 'e'
          'к', 'k' -> 'k'
          'м', 'm' -> 'm'
          'н', 'h' -> 'h'
          'о', 'o', '0' -> 'o'
          'р', 'p' -> 'p'
          'т', 't' -> 't'
          'у', 'y' -> 'y'
          'х', 'x' -> 'x'
          'д', 'd' -> 'd'
          'и', 'й', 'u', 'n' -> 'i'
          'л', 'l' -> 'l'
          'я', 'r' -> 'r'
          'ь', 'ъ' -> 'b'
          'г' -> 'g'
          'ф' -> 'f'
          'п' -> 'p'
          'з', '3' -> 'z'
          'ч', '4' -> '4'
          'ю' -> 'u'
          else -> ch
        }
      )
    }
    return sb.toString()
  }

  private data class DayHeaderCandidate(
    val day: Int,
    val col: Int,
    val token: OcrToken,
  )

  private data class SalaryCandidate(
    val amount: Double,
    val col: Int,
    val token: OcrToken,
  )

  private fun columnForX(centerX: Float, imageWidth: Int): Int {
    val gridLeft = imageWidth * 0.02f
    val gridWidth = imageWidth * 0.96f
    return (((centerX - gridLeft) / gridWidth) * 7f).toInt().coerceIn(0, 6)
  }

  private fun tryParseCalendarGrid(
    tokens: List<OcrToken>,
    imageWidth: Int,
    imageHeight: Int,
    detectedYear: Int,
    textDetectedMonth: Int,
    today: LocalDate,
    fallbackYearMonth: YearMonth,
  ): NalabeScreenshotParseResult? {
    val gridMinY = imageHeight * 0.11f
    val dayCandidates =
      tokens.mapNotNull { token ->
        if (token.centerY < gridMinY) return@mapNotNull null
        val trimmed = token.text.trim()
        if (!Regex("^\\d{1,2}$").matches(trimmed)) return@mapNotNull null
        val num = trimmed.toIntOrNull() ?: return@mapNotNull null
        if (num !in 1..31) return@mapNotNull null
        DayHeaderCandidate(day = num, col = columnForX(token.centerX, imageWidth), token = token)
      }

    if (dayCandidates.size < 5) return null

    // Group day-header candidates into horizontal week rows by centerY proximity
    val sortedByY = dayCandidates.sortedBy { it.token.centerY }
    val rowThreshold = imageHeight * 0.042f
    val rawRows = mutableListOf<MutableList<DayHeaderCandidate>>()
    for (cand in sortedByY) {
      val lastRow = rawRows.lastOrNull()
      if (lastRow == null || abs(cand.token.centerY - lastRow.first().token.centerY) > rowThreshold) {
        rawRows.add(mutableListOf(cand))
      } else {
        lastRow.add(cand)
      }
    }

    // Score which firstDayCol (0..6) and row->weekOffset yields the largest consistent calendar match
    var bestFirstDayCol = -1
    var bestScore = 0
    var bestRowToWeekIdx = emptyMap<Int, Int>()
    var bestMatchedTokens = emptySet<OcrToken>()

    for (firstCol in 0..6) {
      val rowToWeek = mutableMapOf<Int, Int>()
      val matched = mutableSetOf<OcrToken>()
      for (rowIdx in rawRows.indices) {
        val row = rawRows[rowIdx]
        // Infer week index from each candidate in this row: (day - 1 + firstCol) / 7
        val weekVotes = mutableMapOf<Int, Int>()
        for (c in row) {
          val expectedWeek = (c.day - 1 + firstCol) / 7
          val expectedCol = (c.day - 1 + firstCol) % 7
          if (expectedCol == c.col && expectedWeek in 0..5) {
            weekVotes[expectedWeek] = (weekVotes[expectedWeek] ?: 0) + 1
          }
        }
        val winningWeek = weekVotes.maxByOrNull { it.value }?.key
        if (winningWeek != null && !rowToWeek.values.contains(winningWeek)) {
          rowToWeek[rowIdx] = winningWeek
          for (c in row) {
            if ((c.day - 1 + firstCol) / 7 == winningWeek && (c.day - 1 + firstCol) % 7 == c.col) {
              matched.add(c.token)
            }
          }
        }
      }
      if (matched.size > bestScore) {
        bestScore = matched.size
        bestFirstDayCol = firstCol
        bestRowToWeekIdx = rowToWeek
        bestMatchedTokens = matched
      }
    }

    if (bestFirstDayCol !in 0..6 || bestScore < 5) return null

    // Compute exact Y center for each week row 0..5 (interpolating any missing row)
    val knownWeekYs =
      bestRowToWeekIdx.entries.associate { (rowIdx, weekIdx) ->
        val row = rawRows[rowIdx].filter { it.token in bestMatchedTokens }
        val avgY = row.map { it.token.centerY }.average().toFloat()
        weekIdx to avgY
      }
    if (knownWeekYs.isEmpty()) return null

    val rowSpacings =
      knownWeekYs.keys.sorted().zipWithNext().mapNotNull { (w1, w2) ->
        val dy = knownWeekYs[w2]!! - knownWeekYs[w1]!!
        if (w2 > w1 && dy > 0f) dy / (w2 - w1) else null
      }
    val avgRowHeight =
      if (rowSpacings.isNotEmpty()) rowSpacings.average().toFloat() else imageHeight * 0.12f

    val anchorWeek = knownWeekYs.keys.min()
    val anchorY = knownWeekYs[anchorWeek]!!
    val weekRowY = FloatArray(6) { week ->
      knownWeekYs[week] ?: (anchorY + (week - anchorWeek) * avgRowHeight)
    }

    val maxObservedDay =
      dayCandidates
        .filter { it.token in bestMatchedTokens }
        .maxOfOrNull { it.day } ?: 28

    // Resolve Year & Month using OCR year, calendar weekday geometry, and header month text
    val resolvedYear =
      when {
        detectedYear in 2015..2045 -> detectedYear
        textDetectedMonth in 1..12 ->
          if (textDetectedMonth > today.monthValue) today.year - 1 else today.year
        else -> fallbackYearMonth.year
      }

    val resolvedMonth =
      resolveMonthFromGeometry(
        year = resolvedYear,
        firstDayCol = bestFirstDayCol,
        maxObservedDay = maxObservedDay,
        textDetectedMonth = textDetectedMonth,
        fallbackYearMonth = fallbackYearMonth,
      )
    val targetYearMonth = YearMonth.of(resolvedYear, resolvedMonth)
    val daysInMonth = targetYearMonth.lengthOfMonth()

    // Extract salary pills (tokens inside the grid that are not matched day headers)
    val minSalaryY = weekRowY[0] + avgRowHeight * 0.10f
    val maxSalaryY = weekRowY[5] + avgRowHeight * 0.90f
    val salaryCandidates =
      tokens.mapNotNull { token ->
        if (token in bestMatchedTokens) return@mapNotNull null
        if (token.centerY < minSalaryY || token.centerY > maxSalaryY) return@mapNotNull null
        val amount = parseMoneyAmount(token.text) ?: return@mapNotNull null
        SalaryCandidate(
          amount = amount,
          col = columnForX(token.centerX, imageWidth),
          token = token,
        )
      }

    if (salaryCandidates.isEmpty()) return null

    // Pair each salary candidate to the day cell immediately above it in the same column
    val amountsByDay = linkedMapOf<Int, ParsedScreenshotDay>()
    for (salary in salaryCandidates) {
      var bestDay = -1
      var bestDy = Float.MAX_VALUE
      for (day in 1..daysInMonth) {
        val col = (day - 1 + bestFirstDayCol) % 7
        if (col != salary.col) continue
        val week = (day - 1 + bestFirstDayCol) / 7
        if (week !in 0..5) continue
        val headerY = weekRowY[week]
        val dy = salary.token.centerY - headerY
        // Salary pill sits below its day number (or just under it) and above the next week row
        if (dy in (avgRowHeight * 0.08f)..(avgRowHeight * 0.92f) && dy < bestDy) {
          bestDy = dy
          bestDay = day
        }
      }
      if (bestDay in 1..daysInMonth) {
        amountsByDay[bestDay] = ParsedScreenshotDay(dayOfMonth = bestDay, amount = salary.amount)
      }
    }

    val sortedDays = amountsByDay.values.sortedBy { it.dayOfMonth }
    if (sortedDays.isEmpty()) return null

    return NalabeScreenshotParseResult(
      targetYearMonth = targetYearMonth,
      detectedFromScreenshot = detectedYear in 2015..2045 || textDetectedMonth in 1..12 || bestScore >= 7,
      days = sortedDays,
    )
  }

  private fun resolveMonthFromGeometry(
    year: Int,
    firstDayCol: Int,
    maxObservedDay: Int,
    textDetectedMonth: Int,
    fallbackYearMonth: YearMonth,
  ): Int {
    val geometryMatches =
      (1..12).filter { m ->
        val ym = YearMonth.of(year, m)
        val col = ym.atDay(1).dayOfWeek.value - 1
        col == firstDayCol && ym.lengthOfMonth() >= maxObservedDay
      }

    if (geometryMatches.isEmpty()) {
      return if (textDetectedMonth in 1..12) textDetectedMonth else fallbackYearMonth.monthValue
    }

    if (textDetectedMonth in geometryMatches) {
      return textDetectedMonth
    }

    // If day 30 is max observed (no 31), prefer exact 30-day months over 31-day months
    val exactLengthMatches =
      if (maxObservedDay in 28..30) {
        geometryMatches.filter { YearMonth.of(year, it).lengthOfMonth() == maxObservedDay }
      } else {
        emptyList()
      }
    val pool = exactLengthMatches.ifEmpty { geometryMatches }
    if (pool.size == 1) return pool.first()

    return pool.minByOrNull { abs(it - fallbackYearMonth.monthValue) } ?: pool.first()
  }

  private fun tryParseListRows(
    tokens: List<OcrToken>,
    imageHeight: Int,
    detectedYear: Int,
    textDetectedMonth: Int,
    today: LocalDate,
    fallbackYearMonth: YearMonth,
  ): NalabeScreenshotParseResult? {
    val dateRegex = Regex("\\b(\\d{1,2})\\.(\\d{2})(?:\\.(\\d{4}))?\\b")
    var resolvedYear =
      if (detectedYear in 2015..2045) detectedYear else fallbackYearMonth.year
    var resolvedMonth =
      if (textDetectedMonth in 1..12) textDetectedMonth else fallbackYearMonth.monthValue

    val rowBand = imageHeight * 0.025f
    val parsedByDay = linkedMapOf<Int, ParsedScreenshotDay>()

    for (token in tokens) {
      val dateMatch = dateRegex.find(token.text) ?: continue
      val day = dateMatch.groupValues[1].toIntOrNull() ?: continue
      val month = dateMatch.groupValues[2].toIntOrNull() ?: continue
      val yearOpt = dateMatch.groupValues[3].toIntOrNull()
      if (day !in 1..31 || month !in 1..12) continue
      resolvedMonth = month
      if (yearOpt != null && yearOpt in 2015..2045) resolvedYear = yearOpt

      val sameRowTokens =
        tokens.filter { it !== token && abs(it.centerY - token.centerY) <= rowBand }
      val amount =
        sameRowTokens.firstNotNullOfOrNull { parseMoneyAmount(it.text) }
          ?: parseMoneyAmount(token.text.replace(dateMatch.value, ""))
          ?: continue
      parsedByDay[day] = ParsedScreenshotDay(dayOfMonth = day, amount = amount)
    }

    val sortedDays = parsedByDay.values.sortedBy { it.dayOfMonth }
    if (sortedDays.isEmpty()) return null
    val finalYear =
      if (resolvedYear in 2015..2045) resolvedYear else today.year

    return NalabeScreenshotParseResult(
      targetYearMonth = YearMonth.of(finalYear, resolvedMonth),
      detectedFromScreenshot = true,
      days = sortedDays,
    )
  }

  internal fun parseMoneyAmount(raw: String): Double? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    // Ignore time strings like "19:16" or percentage like "50%" or pure date strings
    if (trimmed.contains(':') || trimmed.contains('%')) return null
    if (Regex("\\b\\d{1,2}\\.\\d{2}\\.\\d{2,4}\\b").containsMatchIn(trimmed)) return null

    val hasPlusOrCurrency =
      trimmed.startsWith("+") ||
        Regex("[₽рРрубRUBpP]").containsMatchIn(trimmed)
    val hasThousandsSpace = Regex("\\d{1,3}[\\s\\u00A0]+\\d{3}").containsMatchIn(trimmed)

    // Strip spaces, +, and currency symbols (including Latin 'p' OCR'd from Cyrillic 'р')
    val normalized =
      trimmed
        .replace(Regex("[+\\s\\u00A0₽рРрубRUBpP]"), "")
        .replace(',', '.')

    if (!Regex("^\\d+(?:\\.\\d{1,2})?$").matches(normalized)) return null
    val value = normalized.toDoubleOrNull() ?: return null
    if (value <= 0.0 || value > 1_000_000.0) return null
    // Exclude calendar years 2015..2045 unless explicitly prefixed with '+' or currency symbol
    if (!hasPlusOrCurrency && !hasThousandsSpace && value in 2015.0..2045.0 && value % 1.0 == 0.0) {
      return null
    }
    // Exclude small 1..31 day-like integers unless explicitly formatted as money (+, currency, or thousands)
    if (!hasPlusOrCurrency && !hasThousandsSpace && value < 50.0) {
      return null
    }
    return value
  }

  companion object {
    private val MONTH_PATTERNS: List<Pair<Int, List<String>>> =
      listOf(
        1 to listOf("rhbap", "ahbap", "ihbap", "январ"),
        2 to listOf("febpa", "qebpa", "fevpa", "февра"),
        3 to listOf("mapt", "март"),
        4 to listOf("appел", "aprel", "апрел"),
        5 to listOf("mai", "mar", "май"),
        6 to listOf("iuh", "iyn", "июн"),
        7 to listOf("iul", "iyl", "июл"),
        8 to listOf("abg", "avg", "авг"),
        9 to listOf("ceht", "cent", "сент"),
        10 to listOf("okt", "окт"),
        11 to listOf("hoab", "ho96", "hoyb", "noab", "нояб"),
        12 to listOf("dek", "дека"),
      )
  }
}
