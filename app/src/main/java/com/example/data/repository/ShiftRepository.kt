package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.backup.NalabeImportResult
import com.example.data.backup.ParsedBackup
import com.example.data.db.AppDatabase
import com.example.data.db.DayEntryEntity
import com.example.data.db.ScheduleRuleEntity
import com.example.data.db.ShiftDao
import com.example.data.db.ShiftTypeEntity
import com.example.domain.AdditionalIncomeCodec
import kotlinx.coroutines.flow.Flow

class ShiftRepository(
  private val database: AppDatabase,
  private val shiftDao: ShiftDao = database.shiftDao(),
) {
  val shiftTypes: Flow<List<ShiftTypeEntity>> = shiftDao.observeShiftTypes()
  val scheduleRules: Flow<List<ScheduleRuleEntity>> = shiftDao.observeScheduleRules()
  val dayEntries: Flow<List<DayEntryEntity>> = shiftDao.observeAllDayEntries()

  suspend fun ensureDefaultShiftTypes() {
    val existing = shiftDao.getShiftTypesOnce()
    if (existing.isEmpty()) {
      shiftDao.insertShiftTypes(ShiftTypeEntity.defaults())
    }
  }

  suspend fun getShiftTypesOnce(): List<ShiftTypeEntity> = shiftDao.getShiftTypesOnce()

  suspend fun getScheduleRulesOnce(): List<ScheduleRuleEntity> = shiftDao.getScheduleRulesOnce()

  suspend fun getAllDayEntriesOnce(): List<DayEntryEntity> = shiftDao.getAllDayEntriesOnce()

  suspend fun saveShiftType(shiftType: ShiftTypeEntity): ShiftTypeEntity {
    return if (shiftType.id == 0L) {
      val currentMaxOrder = shiftDao.getShiftTypesOnce().maxOfOrNull { it.sortOrder } ?: -1
      val toInsert = shiftType.copy(sortOrder = currentMaxOrder + 1)
      val newId = shiftDao.insertShiftType(toInsert)
      toInsert.copy(id = newId)
    } else {
      shiftDao.updateShiftType(shiftType)
      shiftType
    }
  }

  suspend fun deleteShiftType(id: Long) {
    shiftDao.deleteShiftTypeById(id)
  }

  suspend fun addScheduleRule(rule: ScheduleRuleEntity): ScheduleRuleEntity {
    val newId = shiftDao.insertScheduleRule(rule)
    return rule.copy(id = newId)
  }

  suspend fun deleteScheduleRule(id: Long) {
    shiftDao.deleteScheduleRuleById(id)
  }

  suspend fun upsertDayEntry(entry: DayEntryEntity): DayEntryEntity? {
    val parsedExtras = AdditionalIncomeCodec.parse(entry.additionalIncomesJson)
    val isEmptyEntry =
      entry.overrideShiftTypeId == null &&
        !entry.isExplicitlyNoShift &&
        entry.basePay == null &&
        entry.bonusPay == 0.0 &&
        entry.actualHours == null &&
        entry.note.isBlank() &&
        parsedExtras.isEmpty()
    return if (isEmptyEntry) {
      shiftDao.deleteDayEntry(entry.epochDay)
      null
    } else {
      val updated =
        entry.copy(
          additionalIncomesJson = AdditionalIncomeCodec.encode(parsedExtras),
          updatedAt = System.currentTimeMillis(),
        )
      shiftDao.upsertDayEntry(updated)
      updated
    }
  }

  suspend fun deleteDayEntry(epochDay: Long) {
    shiftDao.deleteDayEntry(epochDay)
  }

  suspend fun snapshotForBackup(): Triple<List<ShiftTypeEntity>, List<ScheduleRuleEntity>, List<DayEntryEntity>> {
    return Triple(
      shiftDao.getShiftTypesOnce(),
      shiftDao.getScheduleRulesOnce(),
      shiftDao.getAllDayEntriesOnce(),
    )
  }

  suspend fun restoreFromBackup(parsed: ParsedBackup) {
    database.withTransaction {
      shiftDao.clearDayEntries()
      shiftDao.clearScheduleRules()
      shiftDao.clearShiftTypes()
      shiftDao.insertShiftTypes(parsed.shiftTypes)
      if (parsed.scheduleRules.isNotEmpty()) {
        shiftDao.insertScheduleRules(parsed.scheduleRules)
      }
      if (parsed.dayEntries.isNotEmpty()) {
        shiftDao.insertDayEntries(parsed.dayEntries)
      }
    }
  }

  suspend fun mergeNalabeImport(result: NalabeImportResult) {
    database.withTransaction {
      if (result.newShiftTypes.isNotEmpty()) {
        shiftDao.insertShiftTypes(result.newShiftTypes)
      }
      if (result.scheduleRules.isNotEmpty()) {
        shiftDao.insertScheduleRules(result.scheduleRules)
      }
      if (result.dayEntries.isNotEmpty()) {
        shiftDao.insertDayEntries(result.dayEntries)
      }
    }
  }

  suspend fun applyRemoteSnapshot(
    shiftTypes: List<ShiftTypeEntity>,
    scheduleRules: List<ScheduleRuleEntity>,
    dayEntries: List<DayEntryEntity>,
    replaceEntriesAndRules: Boolean,
  ) {
    database.withTransaction {
      if (shiftTypes.isNotEmpty()) {
        shiftDao.insertShiftTypes(shiftTypes)
      }
      if (replaceEntriesAndRules) {
        shiftDao.clearScheduleRules()
        if (scheduleRules.isNotEmpty()) {
          shiftDao.insertScheduleRules(scheduleRules)
        }
        shiftDao.clearDayEntries()
        if (dayEntries.isNotEmpty()) {
          shiftDao.insertDayEntries(dayEntries)
        }
      } else {
        if (scheduleRules.isNotEmpty()) {
          shiftDao.insertScheduleRules(scheduleRules)
        }
        if (dayEntries.isNotEmpty()) {
          shiftDao.insertDayEntries(dayEntries)
        }
      }
    }
  }
}
