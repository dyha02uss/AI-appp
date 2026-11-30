package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.data.db.DayEntryEntity
import com.example.data.db.ScheduleRuleEntity
import com.example.data.db.ShiftTypeEntity
import com.example.data.prefs.AppPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

  private fun userDoc(userId: String) = db.collection("users").document(userId)

  private fun shiftTypesCol(userId: String) = userDoc(userId).collection("shiftTypes")

  private fun scheduleRulesCol(userId: String) = userDoc(userId).collection("scheduleRules")

  private fun dayEntriesCol(userId: String) = userDoc(userId).collection("dayEntries")

  private fun preferencesDoc(userId: String) =
    userDoc(userId).collection("settings").document("preferences")

  fun observeShiftTypes(userId: String): Flow<List<FirestoreShiftType>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Signed-in user mismatch" }
    val path = "users/$uid/shiftTypes"
    emitAll(
      shiftTypesCol(uid)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            FirestoreShiftType::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeScheduleRules(userId: String): Flow<List<FirestoreScheduleRule>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Signed-in user mismatch" }
    val path = "users/$uid/scheduleRules"
    emitAll(
      scheduleRulesCol(uid)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            FirestoreScheduleRule::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeDayEntries(userId: String): Flow<List<FirestoreDayEntry>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Signed-in user mismatch" }
    val path = "users/$uid/dayEntries"
    emitAll(
      dayEntriesCol(uid)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            FirestoreDayEntry::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observePreferences(userId: String): Flow<FirestorePreferences?> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Signed-in user mismatch" }
    val path = "users/$uid/settings/preferences"
    emitAll(
      preferencesDoc(uid)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(
              FirestorePreferences::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          } else {
            null
          }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  suspend fun upsertShiftType(
    userId: String,
    entity: ShiftTypeEntity,
    existsRemotely: Boolean,
  ): Result<Unit> {
    var docPath = "users/$userId/shiftTypes/${entity.id}"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
      require(entity.id >= 1L) { "ShiftType localId must be >= 1" }
      val cleanName = entity.name.trim().ifEmpty { "Смена" }.take(60)
      val cleanCode = entity.shortCode.trim().take(10)
      val docRef = shiftTypesCol(uid).document(entity.id.toString())
      docPath = docRef.path

      val updatePayload =
        mapOf(
          "name" to cleanName,
          "shortCode" to cleanCode,
          "colorHex" to entity.colorHex,
          "startTimeMinutes" to entity.startTimeMinutes.coerceIn(0, 1440),
          "endTimeMinutes" to entity.endTimeMinutes.coerceIn(0, 1440),
          "durationHours" to entity.durationHours.coerceIn(0.0, 24.0),
          "defaultPayRate" to entity.defaultPayRate.coerceIn(0.0, 10_000_000.0),
          "workingShift" to entity.isWorkingShift,
          "sortOrder" to entity.sortOrder.coerceIn(0, 1000),
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      if (existsRemotely) {
        try {
          docRef.update(updatePayload).await()
        } catch (e: FirebaseFirestoreException) {
          if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
            docRef.set(buildShiftTypeCreatePayload(uid, entity, cleanName, cleanCode)).await()
          } else {
            throw e
          }
        }
      } else {
        docRef.set(buildShiftTypeCreatePayload(uid, entity, cleanName, cleanCode)).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(
        e,
        if (existsRemotely) OperationType.UPDATE else OperationType.CREATE,
        docPath,
      )
      Result.failure(e)
    }
  }

  private fun buildShiftTypeCreatePayload(
    uid: String,
    entity: ShiftTypeEntity,
    cleanName: String,
    cleanCode: String,
  ): Map<String, Any> =
    mapOf(
      "userId" to uid,
      "localId" to entity.id,
      "name" to cleanName,
      "shortCode" to cleanCode,
      "colorHex" to entity.colorHex,
      "startTimeMinutes" to entity.startTimeMinutes.coerceIn(0, 1440),
      "endTimeMinutes" to entity.endTimeMinutes.coerceIn(0, 1440),
      "durationHours" to entity.durationHours.coerceIn(0.0, 24.0),
      "defaultPayRate" to entity.defaultPayRate.coerceIn(0.0, 10_000_000.0),
      "workingShift" to entity.isWorkingShift,
      "sortOrder" to entity.sortOrder.coerceIn(0, 1000),
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  suspend fun deleteShiftType(userId: String, localId: Long): Result<Unit> {
    var docPath = "users/$userId/shiftTypes/$localId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
      require(localId >= 1L) { "ShiftType localId must be >= 1" }
      val docRef = shiftTypesCol(uid).document(localId.toString())
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun upsertScheduleRule(
    userId: String,
    entity: ScheduleRuleEntity,
    existsRemotely: Boolean,
  ): Result<Unit> {
    var docPath = "users/$userId/scheduleRules/${entity.id}"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
      require(entity.id >= 1L) { "ScheduleRule localId must be >= 1" }
      val cleanName = entity.name.trim().ifEmpty { "График" }.take(100)
      val cleanCsv = entity.patternShiftTypeIdsCsv.trim().take(500)
      require(cleanCsv.isNotEmpty()) { "ScheduleRule pattern cannot be empty" }
      val clampedEpochDay = entity.startDateEpochDay.coerceIn(-100000L, 200000L)
      val cleanLocalCreatedAt = entity.createdAt.coerceAtLeast(0L)
      val docRef = scheduleRulesCol(uid).document(entity.id.toString())
      docPath = docRef.path

      val updatePayload =
        mapOf(
          "name" to cleanName,
          "startDateEpochDay" to clampedEpochDay,
          "patternShiftTypeIdsCsv" to cleanCsv,
          "localCreatedAt" to cleanLocalCreatedAt,
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      if (existsRemotely) {
        try {
          docRef.update(updatePayload).await()
        } catch (e: FirebaseFirestoreException) {
          if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
            docRef
              .set(
                buildScheduleRuleCreatePayload(
                  uid,
                  entity.id,
                  cleanName,
                  clampedEpochDay,
                  cleanCsv,
                  cleanLocalCreatedAt,
                )
              )
              .await()
          } else {
            throw e
          }
        }
      } else {
        docRef
          .set(
            buildScheduleRuleCreatePayload(
              uid,
              entity.id,
              cleanName,
              clampedEpochDay,
              cleanCsv,
              cleanLocalCreatedAt,
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(
        e,
        if (existsRemotely) OperationType.UPDATE else OperationType.CREATE,
        docPath,
      )
      Result.failure(e)
    }
  }

  private fun buildScheduleRuleCreatePayload(
    uid: String,
    localId: Long,
    cleanName: String,
    startDateEpochDay: Long,
    patternCsv: String,
    localCreatedAt: Long,
  ): Map<String, Any> =
    mapOf(
      "userId" to uid,
      "localId" to localId,
      "name" to cleanName,
      "startDateEpochDay" to startDateEpochDay,
      "patternShiftTypeIdsCsv" to patternCsv,
      "localCreatedAt" to localCreatedAt,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  suspend fun deleteScheduleRule(userId: String, localId: Long): Result<Unit> {
    var docPath = "users/$userId/scheduleRules/$localId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
      require(localId >= 1L) { "ScheduleRule localId must be >= 1" }
      val docRef = scheduleRulesCol(uid).document(localId.toString())
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun upsertDayEntry(
    userId: String,
    entity: DayEntryEntity,
    existsRemotely: Boolean,
  ): Result<Unit> {
    var docPath = "users/$userId/dayEntries/${entity.epochDay}"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
      val clampedEpochDay = entity.epochDay.coerceIn(-100000L, 200000L)
      val cleanOverride = entity.overrideShiftTypeId?.takeIf { it >= 1L }
      val cleanBasePay = entity.basePay?.coerceIn(0.0, 100_000_000.0)
      val cleanBonusPay = entity.bonusPay.coerceIn(0.0, 100_000_000.0)
      val cleanActualHours = entity.actualHours?.coerceIn(0.0, 24.0)
      val cleanNote = entity.note.take(1000)
      val cleanAdditionalIncomesJson =
        entity.additionalIncomesJson.trim().takeIf { it.isNotEmpty() }?.take(4000)
      val cleanLocalUpdatedAt = entity.updatedAt.coerceAtLeast(0L)

      val docRef = dayEntriesCol(uid).document(clampedEpochDay.toString())
      docPath = docRef.path

      val updatePayload =
        mapOf(
          "overrideShiftTypeId" to (cleanOverride ?: FieldValue.delete()),
          "explicitlyNoShift" to entity.isExplicitlyNoShift,
          "basePay" to (cleanBasePay ?: FieldValue.delete()),
          "bonusPay" to cleanBonusPay,
          "actualHours" to (cleanActualHours ?: FieldValue.delete()),
          "note" to cleanNote,
          "additionalIncomesJson" to (cleanAdditionalIncomesJson ?: FieldValue.delete()),
          "localUpdatedAt" to cleanLocalUpdatedAt,
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      if (existsRemotely) {
        try {
          docRef.update(updatePayload).await()
        } catch (e: FirebaseFirestoreException) {
          if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
            docRef
              .set(
                buildDayEntryCreatePayload(
                  uid,
                  clampedEpochDay,
                  cleanOverride,
                  entity.isExplicitlyNoShift,
                  cleanBasePay,
                  cleanBonusPay,
                  cleanActualHours,
                  cleanNote,
                  cleanAdditionalIncomesJson,
                  cleanLocalUpdatedAt,
                )
              )
              .await()
          } else {
            throw e
          }
        }
      } else {
        docRef
          .set(
            buildDayEntryCreatePayload(
              uid,
              clampedEpochDay,
              cleanOverride,
              entity.isExplicitlyNoShift,
              cleanBasePay,
              cleanBonusPay,
              cleanActualHours,
              cleanNote,
              cleanAdditionalIncomesJson,
              cleanLocalUpdatedAt,
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(
        e,
        if (existsRemotely) OperationType.UPDATE else OperationType.CREATE,
        docPath,
      )
      Result.failure(e)
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun buildDayEntryCreatePayload(
    uid: String,
    epochDay: Long,
    overrideShiftTypeId: Long?,
    explicitlyNoShift: Boolean,
    basePay: Double?,
    bonusPay: Double,
    actualHours: Double?,
    note: String,
    additionalIncomesJson: String?,
    localUpdatedAt: Long,
  ): Map<String, Any> =
    mapOf(
        "userId" to uid,
        "epochDay" to epochDay,
        "overrideShiftTypeId" to overrideShiftTypeId,
        "explicitlyNoShift" to explicitlyNoShift,
        "basePay" to basePay,
        "bonusPay" to bonusPay,
        "actualHours" to actualHours,
        "note" to note,
        "additionalIncomesJson" to additionalIncomesJson,
        "localUpdatedAt" to localUpdatedAt,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      .filterValues { it != null } as Map<String, Any>

  suspend fun deleteDayEntry(userId: String, epochDay: Long): Result<Unit> {
    var docPath = "users/$userId/dayEntries/$epochDay"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
      val docRef = dayEntriesCol(uid).document(epochDay.toString())
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun upsertPreferences(
    userId: String,
    preferences: AppPreferences,
    existsRemotely: Boolean,
  ): Result<Unit> {
    val docRef = preferencesDoc(userId)
    val docPath = docRef.path
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing cross-user write." }

      val updatePayload =
        mapOf(
          "currencyCode" to preferences.currency.code,
          "themeKey" to preferences.themeMode.key,
          "incomeModeKey" to preferences.incomeMode.key,
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      if (existsRemotely) {
        try {
          docRef.update(updatePayload).await()
        } catch (e: FirebaseFirestoreException) {
          if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
            docRef
              .set(
                mapOf(
                  "userId" to uid,
                  "currencyCode" to preferences.currency.code,
                  "themeKey" to preferences.themeMode.key,
                  "incomeModeKey" to preferences.incomeMode.key,
                  "createdAt" to FieldValue.serverTimestamp(),
                  "updatedAt" to FieldValue.serverTimestamp(),
                )
              )
              .await()
          } else {
            throw e
          }
        }
      } else {
        docRef
          .set(
            mapOf(
              "userId" to uid,
              "currencyCode" to preferences.currency.code,
              "themeKey" to preferences.themeMode.key,
              "incomeModeKey" to preferences.incomeMode.key,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(
        e,
        if (existsRemotely) OperationType.UPDATE else OperationType.CREATE,
        docPath,
      )
      Result.failure(e)
    }
  }
}
