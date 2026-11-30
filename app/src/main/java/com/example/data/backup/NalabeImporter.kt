package com.example.data.backup

import com.example.data.db.DayEntryEntity
import com.example.data.db.ScheduleRuleEntity
import com.example.data.db.ShiftTypeEntity
import com.example.ui.theme.ShiftColorPalette
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class NalabeImportResult(
  val newShiftTypes: List<ShiftTypeEntity>,
  val scheduleRules: List<ScheduleRuleEntity>,
  val dayEntries: List<DayEntryEntity>,
  val sourceFormat: String,
)

class NalabeImporter(private val backupManager: BackupManager = BackupManager()) {
  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val anyAdapter = moshi.adapter(Any::class.java)

  fun parse(rawText: String, existingShiftTypes: List<ShiftTypeEntity>): NalabeImportResult {
    val trimmed = rawText.trim().removePrefix("\uFEFF")
    require(trimmed.isNotEmpty()) { "Выбранный файл пуст" }

    // 1. iCalendar (.ics)
    if (trimmed.contains("BEGIN:VCALENDAR", ignoreCase = true) ||
      trimmed.contains("BEGIN:VEVENT", ignoreCase = true)
    ) {
      return parseIcs(trimmed, existingShiftTypes)
    }

    // 2. JSON (.json)
    if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
      val smenyParsed = runCatching { backupManager.deserialize(trimmed) }.getOrNull()
      if (smenyParsed != null) {
        return NalabeImportResult(
          newShiftTypes = smenyParsed.shiftTypes,
          scheduleRules = smenyParsed.scheduleRules,
          dayEntries = smenyParsed.dayEntries,
          sourceFormat = "JSON (Смены)",
        )
      }
      return parseNalabeJson(trimmed, existingShiftTypes)
    }

    // 3. CSV / TSV
    return parseCsv(trimmed, existingShiftTypes)
  }

  @Suppress("UNCHECKED_CAST")
  private fun parseNalabeJson(
    rawJson: String,
    existingShiftTypes: List<ShiftTypeEntity>,
  ): NalabeImportResult {
    val parsedRoot =
      anyAdapter.fromJson(rawJson) ?: throw IllegalArgumentException("Некорректный JSON-файл")

    val shiftTypesByName = existingShiftTypes.associateBy { it.name.lowercase() }.toMutableMap()
    val shiftTypesByCode = existingShiftTypes.associateBy { it.shortCode.lowercase() }.toMutableMap()
    val externalIdToLocalId = mutableMapOf<String, Long>()
    val createdShiftTypes = mutableListOf<ShiftTypeEntity>()

    var nextSyntheticId =
      ((existingShiftTypes.maxOfOrNull { it.id } ?: 0L) + 1L).coerceAtLeast(100L)
    var nextSortOrder = (existingShiftTypes.maxOfOrNull { it.sortOrder } ?: 0) + 1
    var paletteIndex = 0

    fun getOrCreateShiftType(
      nameRaw: String?,
      codeRaw: String?,
      colorHex: Long? = null,
      startMin: Int = 8 * 60,
      endMin: Int = 20 * 60,
      durationHours: Double? = null,
      payRate: Double = 0.0,
      externalId: String? = null,
      isWorkingHint: Boolean? = null,
    ): ShiftTypeEntity? {
      val cleanName = nameRaw?.trim().orEmpty()
      val cleanCode = codeRaw?.trim().orEmpty()
      if (cleanName.isEmpty() && cleanCode.isEmpty()) return null

      val existing =
        externalId?.let { ext ->
          val localId = externalIdToLocalId[ext]
          existingShiftTypes.firstOrNull { it.id == localId }
            ?: createdShiftTypes.firstOrNull { it.id == localId }
        }
          ?: shiftTypesByName[cleanName.lowercase()]
          ?: shiftTypesByCode[cleanCode.lowercase()]

      if (existing != null) {
        if (externalId != null) externalIdToLocalId[externalId] = existing.id
        return existing
      }

      val resolvedName = cleanName.ifEmpty { cleanCode }
      val resolvedCode =
        cleanCode.ifEmpty { deriveShortCode(resolvedName) }.uppercase().take(2)
      val lowerName = resolvedName.lowercase()
      val inferredWorking =
        isWorkingHint
          ?: !(lowerName.contains("выход") ||
            lowerName.contains("отпуск") ||
            lowerName.contains("off") ||
            lowerName.contains("rest") ||
            lowerName.contains("больнич"))

      val assignedId = nextSyntheticId++
      val assignedColor =
        colorHex ?: ShiftColorPalette[paletteIndex++ % ShiftColorPalette.size]
      val created =
        ShiftTypeEntity(
          id = assignedId,
          name = resolvedName,
          shortCode = resolvedCode,
          colorHex = assignedColor,
          startTimeMinutes = if (inferredWorking) startMin else 0,
          endTimeMinutes = if (inferredWorking) endMin else 0,
          durationHours = durationHours ?: if (inferredWorking) 11.5 else 0.0,
          defaultPayRate = payRate,
          isWorkingShift = inferredWorking,
          sortOrder = nextSortOrder++,
        )
      createdShiftTypes.add(created)
      shiftTypesByName[created.name.lowercase()] = created
      shiftTypesByCode[created.shortCode.lowercase()] = created
      if (externalId != null) externalIdToLocalId[externalId] = created.id
      return created
    }

    val rootObj = parsedRoot as? Map<String, Any?>
    val rootArr = parsedRoot as? List<Any?>

    // Step A: Parse shift types / templates if present
    if (rootObj != null) {
      val templateKeys =
        listOf(
          "shiftTypes",
          "shift_types",
          "shifttypes",
          "templates",
          "shiftTemplates",
          "shift_templates",
          "types",
          "labels",
          "workShifts",
        )
      for (key in templateKeys) {
        val arr = rootObj[key] as? List<*> ?: continue
        for (rawItem in arr) {
          val item = rawItem as? Map<String, Any?> ?: continue
          val extId = item.optStringAny("id", "typeId", "templateId", "key")
          val name = item.optStringAny("name", "title", "label", "shiftName")
          val code = item.optStringAny("shortCode", "code", "short_code", "shortName", "abbr")
          val color = parseColorFlexible(item["color"] ?: item["colorHex"] ?: item["bgColor"])
          val startMin = parseMinutesFlexible(item.optStringAny("startTime", "start", "from")) ?: (8 * 60)
          val endMin = parseMinutesFlexible(item.optStringAny("endTime", "end", "to")) ?: (20 * 60)
          val duration = item.optDoubleAny("durationHours", "duration", "hours", "workHours")
          val rate = item.optDoubleAny("defaultPayRate", "rate", "payRate", "salary", "pay") ?: 0.0
          val working =
            (item["isWorkingShift"] as? Boolean) ?: (item["isWorking"] as? Boolean)
          getOrCreateShiftType(
            nameRaw = name,
            codeRaw = code,
            colorHex = color,
            startMin = startMin,
            endMin = endMin,
            durationHours = duration,
            payRate = rate,
            externalId = extId,
            isWorkingHint = working,
          )
        }
      }
    }

    // Step B: Parse day entries / events / records
    val entriesMap = linkedMapOf<Long, DayEntryEntity>()

    fun processDayObject(obj: Map<String, Any?>, fallbackDateKey: String? = null) {
      val dateRaw =
        obj["date"]
          ?: obj["day"]
          ?: obj["workDate"]
          ?: obj["startDate"]
          ?: obj["timestamp"]
          ?: obj["epochDay"]
          ?: obj["plannedStartTime"]
          ?: fallbackDateKey
      val date = parseDateFlexible(dateRaw) ?: return

      val shiftExtId = obj.optStringAny("shiftTypeId", "shift_type_id", "typeId", "templateId", "shiftId")
      val shiftName =
        obj.optStringAny("shiftName", "shift", "type", "title", "name", "label", "status")
      val shiftCode = obj.optStringAny("shortCode", "code", "short_code", "abbr")

      val hours = obj.optDoubleAny("actualHours", "hours", "durationHours", "duration", "workedHours")
      val basePay =
        obj.optDoubleAny("basePay", "pay", "income", "earnings", "salary", "amount", "money")
      val bonus = obj.optDoubleAny("bonusPay", "bonus", "tips", "overtime", "extraPay") ?: 0.0
      val note =
        obj.optStringAny("note", "notes", "comment", "description", "memo").orEmpty().trim()

      val matchedShift =
        when {
          shiftExtId != null && externalIdToLocalId.containsKey(shiftExtId) -> {
            val id = externalIdToLocalId[shiftExtId]
            existingShiftTypes.firstOrNull { it.id == id }
              ?: createdShiftTypes.firstOrNull { it.id == id }
          }
          !shiftName.isNullOrBlank() || !shiftCode.isNullOrBlank() -> {
            getOrCreateShiftType(
              nameRaw = shiftName,
              codeRaw = shiftCode,
              durationHours = hours,
              payRate = basePay ?: 0.0,
              externalId = shiftExtId,
            )
          }
          else -> null
        }

      if (matchedShift == null && basePay == null && bonus == 0.0 && hours == null && note.isEmpty()) {
        return
      }

      entriesMap[date.toEpochDay()] =
        DayEntryEntity(
          epochDay = date.toEpochDay(),
          overrideShiftTypeId = matchedShift?.id,
          isExplicitlyNoShift = false,
          basePay = basePay,
          bonusPay = bonus,
          actualHours = hours,
          note = note,
        )
    }

    if (rootArr != null) {
      for (rawItem in rootArr) {
        (rawItem as? Map<String, Any?>)?.let { processDayObject(it) }
      }
    } else if (rootObj != null) {
      val dayArrayKeys =
        listOf(
          "days",
          "dayEntries",
          "day_entries",
          "entries",
          "shifts",
          "events",
          "records",
          "workDays",
          "work_days",
          "calendar",
          "data",
          "items",
        )
      var foundArray = false
      for (key in dayArrayKeys) {
        when (val value = rootObj[key]) {
          is List<*> -> {
            foundArray = true
            for (rawItem in value) {
              (rawItem as? Map<String, Any?>)?.let { processDayObject(it) }
            }
          }
          is Map<*, *> -> {
            for ((dateKey, dayVal) in value) {
              val kStr = dateKey?.toString()
              (dayVal as? Map<String, Any?>)?.let { processDayObject(it, kStr) }
            }
          }
        }
      }

      if (!foundArray && entriesMap.isEmpty()) {
        for ((k, v) in rootObj) {
          if (parseDateFlexible(k) != null) {
            (v as? Map<String, Any?>)?.let { processDayObject(it, k) }
          }
        }
      }
    }

    // Step C: Parse schedule pattern / cycle if present
    val rules = mutableListOf<ScheduleRuleEntity>()
    if (rootObj != null) {
      val ruleArrays = listOf("scheduleRules", "schedule_rules", "schedules", "patterns", "cycles")
      for (key in ruleArrays) {
        val arr = rootObj[key] as? List<*> ?: continue
        for (rawItem in arr) {
          val item = rawItem as? Map<String, Any?> ?: continue
          val start = parseDateFlexible(item["startDate"] ?: item["start"]) ?: LocalDate.now()
          val name = item.optStringAny("name", "title") ?: "Импорт Nalabe"
          val patArr = (item["pattern"] ?: item["cycle"] ?: item["shifts"]) as? List<*>
          val ids = mutableListOf<Long>()
          if (patArr != null) {
            for (rawElem in patArr) {
              val elem = rawElem?.toString()?.trim().orEmpty()
              val mappedId =
                externalIdToLocalId[elem]
                  ?: elem.toLongOrNull()?.let { num ->
                    existingShiftTypes.firstOrNull { it.id == num }?.id
                  }
                  ?: shiftTypesByName[elem.lowercase()]?.id
                  ?: shiftTypesByCode[elem.lowercase()]?.id
                  ?: getOrCreateShiftType(elem, null)?.id
              if (mappedId != null) ids.add(mappedId)
            }
          }
          if (ids.isNotEmpty()) {
            rules.add(
              ScheduleRuleEntity(
                name = name,
                startDateEpochDay = start.toEpochDay(),
                patternShiftTypeIdsCsv = ids.joinToString(","),
              )
            )
          }
        }
      }
    }

    require(entriesMap.isNotEmpty() || rules.isNotEmpty() || createdShiftTypes.isNotEmpty()) {
      "Не удалось найти записи о сменах в JSON-файле Nalabe"
    }

    return NalabeImportResult(
      newShiftTypes = existingShiftTypes + createdShiftTypes,
      scheduleRules = rules,
      dayEntries = entriesMap.values.toList(),
      sourceFormat = "JSON (Nalabe)",
    )
  }

  private fun parseIcs(
    rawIcs: String,
    existingShiftTypes: List<ShiftTypeEntity>,
  ): NalabeImportResult {
    val unfolded =
      rawIcs.replace("\r\n ", "").replace("\r\n\t", "").replace("\n ", "").replace("\n\t", "")
    val lines = unfolded.lines()

    val shiftTypesByName = existingShiftTypes.associateBy { it.name.lowercase() }.toMutableMap()
    val shiftTypesByCode = existingShiftTypes.associateBy { it.shortCode.lowercase() }.toMutableMap()
    val createdShiftTypes = mutableListOf<ShiftTypeEntity>()
    var nextId = ((existingShiftTypes.maxOfOrNull { it.id } ?: 0L) + 1L).coerceAtLeast(100L)
    var nextSort = (existingShiftTypes.maxOfOrNull { it.sortOrder } ?: 0) + 1
    var paletteIdx = 0

    val entriesMap = linkedMapOf<Long, DayEntryEntity>()

    var inEvent = false
    var dtStartRaw: String? = null
    var dtEndRaw: String? = null
    var summary: String? = null
    var description: String? = null

    fun flushEvent() {
      val startParsed = parseIcsDateTime(dtStartRaw) ?: return
      val endParsed = parseIcsDateTime(dtEndRaw)
      val date = startParsed.first
      val startTime = startParsed.second
      val endTime = endParsed?.second

      val cleanSummary = summary?.trim().orEmpty().ifEmpty { "Смена" }
      val lower = cleanSummary.lowercase()
      val isWorking = !(lower.contains("выход") || lower.contains("отпуск") || lower.contains("off"))

      val durationHours =
        if (startTime != null && endTime != null && endParsed != null) {
          val startDt = LocalDateTime.of(date, startTime)
          val endDt = LocalDateTime.of(endParsed.first, endTime)
          val mins = ChronoUnit.MINUTES.between(startDt, endDt).coerceAtLeast(0)
          (mins / 60.0)
        } else null

      val existing =
        shiftTypesByName[lower]
          ?: shiftTypesByCode[lower]
          ?: existingShiftTypes.firstOrNull {
            lower.startsWith(it.name.lowercase()) || lower == it.shortCode.lowercase()
          }

      val shift =
        existing
          ?: run {
            val created =
              ShiftTypeEntity(
                id = nextId++,
                name = cleanSummary.take(24),
                shortCode = deriveShortCode(cleanSummary),
                colorHex = ShiftColorPalette[paletteIdx++ % ShiftColorPalette.size],
                startTimeMinutes =
                  startTime?.let { it.hour * 60 + it.minute } ?: if (isWorking) 8 * 60 else 0,
                endTimeMinutes =
                  endTime?.let { it.hour * 60 + it.minute } ?: if (isWorking) 20 * 60 else 0,
                durationHours = durationHours ?: if (isWorking) 11.5 else 0.0,
                defaultPayRate = 0.0,
                isWorkingShift = isWorking,
                sortOrder = nextSort++,
              )
            createdShiftTypes.add(created)
            shiftTypesByName[created.name.lowercase()] = created
            shiftTypesByCode[created.shortCode.lowercase()] = created
            created
          }

      entriesMap[date.toEpochDay()] =
        DayEntryEntity(
          epochDay = date.toEpochDay(),
          overrideShiftTypeId = shift.id,
          isExplicitlyNoShift = false,
          basePay = null,
          bonusPay = 0.0,
          actualHours = durationHours,
          note = description?.replace("\\n", "\n")?.trim().orEmpty(),
        )
    }

    for (line in lines) {
      val trimmed = line.trim()
      when {
        trimmed.equals("BEGIN:VEVENT", ignoreCase = true) -> {
          inEvent = true
          dtStartRaw = null
          dtEndRaw = null
          summary = null
          description = null
        }
        trimmed.equals("END:VEVENT", ignoreCase = true) -> {
          if (inEvent) flushEvent()
          inEvent = false
        }
        inEvent -> {
          val colonIdx = trimmed.indexOf(':')
          if (colonIdx > 0) {
            val keyPart = trimmed.substring(0, colonIdx).substringBefore(';').uppercase()
            val valuePart = trimmed.substring(colonIdx + 1)
            when (keyPart) {
              "DTSTART" -> dtStartRaw = valuePart
              "DTEND" -> dtEndRaw = valuePart
              "SUMMARY" -> summary = valuePart
              "DESCRIPTION" -> description = valuePart
            }
          }
        }
      }
    }

    require(entriesMap.isNotEmpty()) { "В файле календаря (.ics) не найдено событий смен" }
    return NalabeImportResult(
      newShiftTypes = existingShiftTypes + createdShiftTypes,
      scheduleRules = emptyList(),
      dayEntries = entriesMap.values.toList(),
      sourceFormat = "ICS (календарь Nalabe)",
    )
  }

  private fun parseCsv(
    rawCsv: String,
    existingShiftTypes: List<ShiftTypeEntity>,
  ): NalabeImportResult {
    val lines = rawCsv.lines().map { it.trim() }.filter { it.isNotEmpty() }
    require(lines.isNotEmpty()) { "Файл CSV пуст" }

    val firstLine = lines.first()
    val delimiter =
      when {
        firstLine.count { it == ';' } >= firstLine.count { it == ',' } &&
          firstLine.count { it == ';' } >= firstLine.count { it == '\t' } &&
          firstLine.contains(';') -> ';'
        firstLine.count { it == '\t' } > firstLine.count { it == ',' } -> '\t'
        else -> ','
      }

    val firstCols = splitCsvLine(firstLine, delimiter).map { it.lowercase().trim() }
    val hasHeader = parseDateFlexible(firstCols.firstOrNull()) == null

    var dateCol = 0
    var shiftCol = 1
    var hoursCol = 2
    var payCol = 3
    var bonusCol = -1
    var noteCol = 4

    if (hasHeader) {
      firstCols.forEachIndexed { idx, col ->
        when {
          col.contains("дат") || col.contains("date") -> dateCol = idx
          col.contains("смен") || col.contains("shift") || col.contains("тип") || col.contains("type") ->
            shiftCol = idx
          col.contains("час") || col.contains("hour") || col.contains("длител") -> hoursCol = idx
          col.contains("бонус") || col.contains("прем") || col.contains("чаев") || col.contains("bonus") ->
            bonusCol = idx
          col.contains("доход") || col.contains("сумм") || col.contains("оплат") || col.contains("ставк") ||
            col.contains("pay") || col.contains("income") || col.contains("earn") ->
            payCol = idx
          col.contains("замет") || col.contains("коммент") || col.contains("note") || col.contains("desc") ->
            noteCol = idx
        }
      }
    }

    val shiftTypesByName = existingShiftTypes.associateBy { it.name.lowercase() }.toMutableMap()
    val shiftTypesByCode = existingShiftTypes.associateBy { it.shortCode.lowercase() }.toMutableMap()
    val createdShiftTypes = mutableListOf<ShiftTypeEntity>()
    var nextId = ((existingShiftTypes.maxOfOrNull { it.id } ?: 0L) + 1L).coerceAtLeast(100L)
    var nextSort = (existingShiftTypes.maxOfOrNull { it.sortOrder } ?: 0) + 1
    var paletteIdx = 0

    val entriesMap = linkedMapOf<Long, DayEntryEntity>()
    val startIndex = if (hasHeader) 1 else 0

    for (i in startIndex until lines.size) {
      val cols = splitCsvLine(lines[i], delimiter)
      if (cols.isEmpty()) continue
      val date = parseDateFlexible(cols.getOrNull(dateCol)) ?: continue
      val shiftLabel = cols.getOrNull(shiftCol)?.trim().orEmpty()
      val hours = cols.getOrNull(hoursCol)?.replace(',', '.')?.toDoubleOrNull()
      val pay = cols.getOrNull(payCol)?.replace(" ", "")?.replace(',', '.')?.toDoubleOrNull()
      val bonus =
        if (bonusCol >= 0) {
          cols.getOrNull(bonusCol)?.replace(" ", "")?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
        } else 0.0
      val note = cols.getOrNull(noteCol)?.trim().orEmpty()

      val matchedShift =
        if (shiftLabel.isNotEmpty()) {
          val lower = shiftLabel.lowercase()
          shiftTypesByName[lower]
            ?: shiftTypesByCode[lower]
            ?: run {
              val isWorking =
                !(lower.contains("выход") || lower.contains("отпуск") || lower.contains("off"))
              val created =
                ShiftTypeEntity(
                  id = nextId++,
                  name = shiftLabel.take(24),
                  shortCode = deriveShortCode(shiftLabel),
                  colorHex = ShiftColorPalette[paletteIdx++ % ShiftColorPalette.size],
                  startTimeMinutes = if (isWorking) 8 * 60 else 0,
                  endTimeMinutes = if (isWorking) 20 * 60 else 0,
                  durationHours = hours ?: if (isWorking) 11.5 else 0.0,
                  defaultPayRate = pay ?: 0.0,
                  isWorkingShift = isWorking,
                  sortOrder = nextSort++,
                )
              createdShiftTypes.add(created)
              shiftTypesByName[created.name.lowercase()] = created
              shiftTypesByCode[created.shortCode.lowercase()] = created
              created
            }
        } else null

      entriesMap[date.toEpochDay()] =
        DayEntryEntity(
          epochDay = date.toEpochDay(),
          overrideShiftTypeId = matchedShift?.id,
          isExplicitlyNoShift = false,
          basePay = pay,
          bonusPay = bonus,
          actualHours = hours,
          note = note,
        )
    }

    require(entriesMap.isNotEmpty()) { "Не найдены строки с датами в CSV-файле" }
    return NalabeImportResult(
      newShiftTypes = existingShiftTypes + createdShiftTypes,
      scheduleRules = emptyList(),
      dayEntries = entriesMap.values.toList(),
      sourceFormat = "CSV (таблица Nalabe)",
    )
  }

  private fun splitCsvLine(line: String, delimiter: Char): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    for (ch in line) {
      when {
        ch == '"' -> inQuotes = !inQuotes
        ch == delimiter && !inQuotes -> {
          result.add(current.toString().trim())
          current.clear()
        }
        else -> current.append(ch)
      }
    }
    result.add(current.toString().trim())
    return result
  }

  private fun parseDateFlexible(raw: Any?): LocalDate? {
    if (raw == null) return null
    if (raw is Number) {
      val num = raw.toLong()
      return when {
        num in 10_000..100_000 -> LocalDate.ofEpochDay(num)
        num > 1_000_000_000_000L ->
          Instant.ofEpochMilli(num).atZone(ZoneId.systemDefault()).toLocalDate()
        num > 1_000_000_000L ->
          Instant.ofEpochSecond(num).atZone(ZoneId.systemDefault()).toLocalDate()
        else -> null
      }
    }
    val str = raw.toString().trim()
    if (str.isEmpty()) return null
    str.toLongOrNull()?.let { num ->
      return when {
        num in 10_000..100_000 -> LocalDate.ofEpochDay(num)
        num > 1_000_000_000_000L ->
          Instant.ofEpochMilli(num).atZone(ZoneId.systemDefault()).toLocalDate()
        num > 1_000_000_000L ->
          Instant.ofEpochSecond(num).atZone(ZoneId.systemDefault()).toLocalDate()
        str.length == 8 ->
          runCatching { LocalDate.parse(str, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()
        else -> null
      }
    }
    val datePart = str.substringBefore('T').substringBefore(' ').trim()
    val formatters =
      listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("dd.MM.yyyy"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd"),
        DateTimeFormatter.BASIC_ISO_DATE,
      )
    for (fmt in formatters) {
      val parsed = runCatching { LocalDate.parse(datePart, fmt) }.getOrNull()
      if (parsed != null) return parsed
    }
    return null
  }

  private fun parseIcsDateTime(raw: String?): Pair<LocalDate, LocalTime?>? {
    if (raw.isNullOrBlank()) return null
    val clean = raw.trim().removeSuffix("Z")
    return if (clean.contains('T')) {
      val dateStr = clean.substringBefore('T')
      val timeStr = clean.substringAfter('T')
      val date =
        runCatching { LocalDate.parse(dateStr, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()
          ?: return null
      val time =
        if (timeStr.length >= 4) {
          val hh = timeStr.substring(0, 2).toIntOrNull() ?: 0
          val mm = timeStr.substring(2, 4).toIntOrNull() ?: 0
          LocalTime.of(hh.coerceIn(0, 23), mm.coerceIn(0, 59))
        } else null
      date to time
    } else {
      val date = parseDateFlexible(clean) ?: return null
      date to null
    }
  }

  private fun parseColorFlexible(raw: Any?): Long? {
    if (raw == null) return null
    if (raw is Number) {
      val v = raw.toLong()
      return if (v in 0..0xFFFFFFL) 0xFF000000L or v else v
    }
    val s = raw.toString().trim().removePrefix("#")
    val parsed = s.toLongOrNull(16) ?: return null
    return when (s.length) {
      6 -> 0xFF000000L or parsed
      8 -> parsed
      else -> null
    }
  }

  private fun parseMinutesFlexible(raw: String?): Int? {
    if (raw.isNullOrBlank()) return null
    val parts = raw.trim().split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    return (h.coerceIn(0, 23) * 60) + m.coerceIn(0, 59)
  }

  private fun deriveShortCode(name: String): String {
    val letters = name.trim().filter { it.isLetterOrDigit() }
    return if (letters.isEmpty()) "С" else letters.take(2).uppercase()
  }

  private fun Map<String, Any?>.optStringAny(vararg keys: String): String? {
    for (k in keys) {
      val v = this[k] ?: continue
      val s = v.toString().trim()
      if (s.isNotEmpty() && s != "null") return s
    }
    return null
  }

  private fun Map<String, Any?>.optDoubleAny(vararg keys: String): Double? {
    for (k in keys) {
      val v = this[k] ?: continue
      when (v) {
        is Number -> return v.toDouble()
        is String -> v.replace(" ", "").replace(',', '.').toDoubleOrNull()?.let { return it }
      }
    }
    return null
  }
}
