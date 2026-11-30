package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ShiftDao {
  // Shift Types
  @Query("SELECT * FROM shift_types ORDER BY sortOrder ASC, id ASC")
  fun observeShiftTypes(): Flow<List<ShiftTypeEntity>>

  @Query("SELECT * FROM shift_types ORDER BY sortOrder ASC, id ASC")
  suspend fun getShiftTypesOnce(): List<ShiftTypeEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertShiftType(shiftType: ShiftTypeEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertShiftTypes(shiftTypes: List<ShiftTypeEntity>)

  @Update
  suspend fun updateShiftType(shiftType: ShiftTypeEntity)

  @Query("DELETE FROM shift_types WHERE id = :id")
  suspend fun deleteShiftTypeById(id: Long)

  @Query("DELETE FROM shift_types")
  suspend fun clearShiftTypes()

  // Schedule Rules
  @Query("SELECT * FROM schedule_rules ORDER BY startDateEpochDay DESC, id DESC")
  fun observeScheduleRules(): Flow<List<ScheduleRuleEntity>>

  @Query("SELECT * FROM schedule_rules ORDER BY startDateEpochDay DESC, id DESC")
  suspend fun getScheduleRulesOnce(): List<ScheduleRuleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertScheduleRule(rule: ScheduleRuleEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertScheduleRules(rules: List<ScheduleRuleEntity>)

  @Query("DELETE FROM schedule_rules WHERE id = :id")
  suspend fun deleteScheduleRuleById(id: Long)

  @Query("DELETE FROM schedule_rules")
  suspend fun clearScheduleRules()

  // Day Entries
  @Query("SELECT * FROM day_entries ORDER BY epochDay ASC")
  fun observeAllDayEntries(): Flow<List<DayEntryEntity>>

  @Query("SELECT * FROM day_entries ORDER BY epochDay ASC")
  suspend fun getAllDayEntriesOnce(): List<DayEntryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDayEntry(entry: DayEntryEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertDayEntries(entries: List<DayEntryEntity>)

  @Query("DELETE FROM day_entries WHERE epochDay = :epochDay")
  suspend fun deleteDayEntry(epochDay: Long)

  @Query("DELETE FROM day_entries")
  suspend fun clearDayEntries()
}
