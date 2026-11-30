package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.cloud.CloudSyncRepository
import com.example.data.cloud.FirestoreDayEntry
import com.example.data.cloud.FirestorePreferences
import com.example.data.cloud.FirestoreScheduleRule
import com.example.data.cloud.FirestoreShiftType
import com.example.data.db.AppDatabase
import com.example.data.db.DayEntryEntity
import com.example.data.db.ScheduleRuleEntity
import com.example.data.db.ShiftTypeEntity
import com.example.data.prefs.AppPreferences
import com.example.data.prefs.UserPreferencesRepository
import com.example.data.repository.ShiftRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface CloudSyncStatus {
  data object Syncing : CloudSyncStatus

  data class Synced(val syncedAtMillis: Long) : CloudSyncStatus

  data class Error(val message: String) : CloudSyncStatus
}

private data class RemoteCloudSnapshot(
  val shiftTypes: List<FirestoreShiftType>,
  val scheduleRules: List<FirestoreScheduleRule>,
  val dayEntries: List<FirestoreDayEntry>,
  val preferences: FirestorePreferences?,
)

class CloudSyncViewModel(
  private val cloudRepo: CloudSyncRepository,
  private val shiftRepo: ShiftRepository,
  private val prefsRepo: UserPreferencesRepository,
  private val currentUserId: String,
  private val onRemoteDataApplied: () -> Unit,
) : ViewModel() {

  private val _syncStatus = MutableStateFlow<CloudSyncStatus>(CloudSyncStatus.Syncing)
  val syncStatus: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

  private var knownRemoteShiftTypeIds = setOf<Long>()
  private var knownRemoteRuleIds = setOf<Long>()
  private var knownRemoteEntryDays = setOf<Long>()
  private var knownRemotePrefsExists = false
  private var hasCompletedInitialMerge = false

  private var listenerJob: Job? = null

  init {
    startObservingRemote()
  }

  private fun startObservingRemote() {
    listenerJob?.cancel()
    listenerJob =
      viewModelScope.launch {
        _syncStatus.value = CloudSyncStatus.Syncing
        combine(
            cloudRepo.observeShiftTypes(currentUserId),
            cloudRepo.observeScheduleRules(currentUserId),
            cloudRepo.observeDayEntries(currentUserId),
            cloudRepo.observePreferences(currentUserId),
          ) { types, rules, entries, prefs ->
            RemoteCloudSnapshot(types, rules, entries, prefs)
          }
          .catch { error ->
            val firestoreError =
              generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing cloud sync", rootError)
            _syncStatus.value =
              CloudSyncStatus.Error(rootError.localizedMessage ?: "Ошибка синхронизации")
          }
          .collect { remote ->
            handleRemoteSnapshot(remote)
          }
      }
  }

  private suspend fun handleRemoteSnapshot(remote: RemoteCloudSnapshot) {
    val remoteTypes = remote.shiftTypes.map { it.toEntity() }
    val remoteRules = remote.scheduleRules.map { it.toEntity() }
    val remoteEntries = remote.dayEntries.map { it.toEntity() }

    knownRemoteShiftTypeIds = remoteTypes.map { it.id }.toSet()
    knownRemoteRuleIds = remoteRules.map { it.id }.toSet()
    knownRemoteEntryDays = remoteEntries.map { it.epochDay }.toSet()
    knownRemotePrefsExists = remote.preferences != null

    val localTypes = shiftRepo.getShiftTypesOnce()
    val localRules = shiftRepo.getScheduleRulesOnce()
    val localEntries = shiftRepo.getAllDayEntriesOnce()
    val localPrefs = prefsRepo.preferencesFlow.first()

    if (!hasCompletedInitialMerge) {
      hasCompletedInitialMerge = true
      val isCloudEmpty =
        remoteTypes.isEmpty() &&
          remoteRules.isEmpty() &&
          remoteEntries.isEmpty() &&
          remote.preferences == null

      if (isCloudEmpty) {
        pushAllLocalData(localTypes, localRules, localEntries, localPrefs)
        _syncStatus.value = CloudSyncStatus.Synced(System.currentTimeMillis())
        return
      }

      // Merge cloud + local offline changes without losing either
      val localEntriesByDay = localEntries.associateBy { it.epochDay }
      val remoteEntriesByDay = remoteEntries.associateBy { it.epochDay }

      val mergedEntriesToRoom = mutableListOf<DayEntryEntity>()
      val entriesToPush = mutableListOf<DayEntryEntity>()

      for (remoteEntry in remoteEntries) {
        val local = localEntriesByDay[remoteEntry.epochDay]
        if (local == null || remoteEntry.updatedAt >= local.updatedAt) {
          mergedEntriesToRoom.add(remoteEntry)
        } else {
          entriesToPush.add(local)
        }
      }
      for (localEntry in localEntries) {
        if (localEntry.epochDay !in remoteEntriesByDay) {
          entriesToPush.add(localEntry)
        }
      }

      val localRulesById = localRules.associateBy { it.id }
      val remoteRuleKeys =
        remoteRules.map { "${it.startDateEpochDay}:${it.patternShiftTypeIdsCsv}" }.toSet()
      val rulesToPush =
        localRules.filter { local ->
          local.id !in knownRemoteRuleIds &&
            "${local.startDateEpochDay}:${local.patternShiftTypeIdsCsv}" !in remoteRuleKeys
        }

      val localTypesById = localTypes.associateBy { it.id }
      val typesToPush = localTypes.filter { it.id !in knownRemoteShiftTypeIds }

      // Apply remote snapshot into Room
      val effectiveTypes =
        if (remoteTypes.isNotEmpty()) {
          val mergedTypesMap = localTypesById.toMutableMap()
          remoteTypes.forEach { mergedTypesMap[it.id] = it }
          mergedTypesMap.values.sortedBy { it.sortOrder }
        } else {
          localTypes
        }

      val effectiveRules =
        if (remoteRules.isNotEmpty()) {
          (remoteRules + rulesToPush).distinctBy { it.id }
        } else {
          localRules
        }

      shiftRepo.applyRemoteSnapshot(
        shiftTypes = effectiveTypes,
        scheduleRules = effectiveRules,
        dayEntries = mergedEntriesToRoom,
        replaceEntriesAndRules = false,
      )

      remote.preferences?.let { remotePrefs ->
        val parsedPrefs = remotePrefs.toAppPreferences()
        if (
          parsedPrefs.currency != localPrefs.currency ||
            parsedPrefs.themeMode != localPrefs.themeMode ||
            parsedPrefs.incomeMode != localPrefs.incomeMode
        ) {
          prefsRepo.applySyncedPreferences(parsedPrefs)
        }
      } ?: run {
        cloudRepo.upsertPreferences(currentUserId, localPrefs, existsRemotely = false)
      }

      // Push any local-only or newer local records
      typesToPush.forEach { cloudRepo.upsertShiftType(currentUserId, it, existsRemotely = false) }
      rulesToPush.forEach { cloudRepo.upsertScheduleRule(currentUserId, it, existsRemotely = false) }
      entriesToPush.forEach { entry ->
        cloudRepo.upsertDayEntry(
          currentUserId,
          entry,
          existsRemotely = entry.epochDay in knownRemoteEntryDays,
        )
      }

      onRemoteDataApplied()
      _syncStatus.value = CloudSyncStatus.Synced(System.currentTimeMillis())
      return
    }

    // Ongoing live updates from another device
    val needsRoomUpdate =
      (remoteTypes.isNotEmpty() && remoteTypes.sortedBy { it.id } != localTypes.sortedBy { it.id }) ||
        remoteRules.sortedBy { it.id } != localRules.sortedBy { it.id } ||
        remoteEntries.sortedBy { it.epochDay } != localEntries.sortedBy { it.epochDay }

    if (needsRoomUpdate) {
      shiftRepo.applyRemoteSnapshot(
        shiftTypes = remoteTypes,
        scheduleRules = remoteRules,
        dayEntries = remoteEntries,
        replaceEntriesAndRules = true,
      )
      onRemoteDataApplied()
    }

    remote.preferences?.toAppPreferences()?.let { remoteAppPrefs ->
      if (
        remoteAppPrefs.currency != localPrefs.currency ||
          remoteAppPrefs.themeMode != localPrefs.themeMode ||
          remoteAppPrefs.incomeMode != localPrefs.incomeMode
      ) {
        prefsRepo.applySyncedPreferences(remoteAppPrefs)
      }
    }

    _syncStatus.value = CloudSyncStatus.Synced(System.currentTimeMillis())
  }

  fun handleLocalMutation(event: LocalMutationEvent) {
    viewModelScope.launch {
      _syncStatus.value = CloudSyncStatus.Syncing
      val result: Result<Unit> =
        when (event) {
          is LocalMutationEvent.ShiftTypeSaved ->
            cloudRepo.upsertShiftType(
              currentUserId,
              event.entity,
              existsRemotely = event.entity.id in knownRemoteShiftTypeIds,
            )
          is LocalMutationEvent.ShiftTypeDeleted ->
            cloudRepo.deleteShiftType(currentUserId, event.id)
          is LocalMutationEvent.ScheduleRuleSaved ->
            cloudRepo.upsertScheduleRule(
              currentUserId,
              event.entity,
              existsRemotely = event.entity.id in knownRemoteRuleIds,
            )
          is LocalMutationEvent.ScheduleRuleDeleted ->
            cloudRepo.deleteScheduleRule(currentUserId, event.id)
          is LocalMutationEvent.DayEntrySaved ->
            cloudRepo.upsertDayEntry(
              currentUserId,
              event.entity,
              existsRemotely = event.entity.epochDay in knownRemoteEntryDays,
            )
          is LocalMutationEvent.DayEntryDeleted ->
            cloudRepo.deleteDayEntry(currentUserId, event.epochDay)
          is LocalMutationEvent.PreferencesUpdated ->
            cloudRepo.upsertPreferences(
              currentUserId,
              event.preferences,
              existsRemotely = knownRemotePrefsExists,
            )
          is LocalMutationEvent.FullSyncRequested -> syncAllNowInternal()
        }

      _syncStatus.value =
        result.fold(
          onSuccess = { CloudSyncStatus.Synced(System.currentTimeMillis()) },
          onFailure = { e -> CloudSyncStatus.Error(e.localizedMessage ?: "Ошибка синхронизации") },
        )
    }
  }

  fun syncNow() {
    viewModelScope.launch {
      _syncStatus.value = CloudSyncStatus.Syncing
      val result = syncAllNowInternal()
      _syncStatus.value =
        result.fold(
          onSuccess = { CloudSyncStatus.Synced(System.currentTimeMillis()) },
          onFailure = { e -> CloudSyncStatus.Error(e.localizedMessage ?: "Ошибка синхронизации") },
        )
    }
  }

  private suspend fun syncAllNowInternal(): Result<Unit> {
    val types = shiftRepo.getShiftTypesOnce()
    val rules = shiftRepo.getScheduleRulesOnce()
    val entries = shiftRepo.getAllDayEntriesOnce()
    val prefs = prefsRepo.preferencesFlow.first()
    return pushAllLocalData(types, rules, entries, prefs)
  }

  private suspend fun pushAllLocalData(
    types: List<ShiftTypeEntity>,
    rules: List<ScheduleRuleEntity>,
    entries: List<DayEntryEntity>,
    prefs: AppPreferences,
  ): Result<Unit> {
    for (type in types) {
      val res =
        cloudRepo.upsertShiftType(
          currentUserId,
          type,
          existsRemotely = type.id in knownRemoteShiftTypeIds,
        )
      if (res.isFailure) return res
    }
    for (rule in rules) {
      val res =
        cloudRepo.upsertScheduleRule(
          currentUserId,
          rule,
          existsRemotely = rule.id in knownRemoteRuleIds,
        )
      if (res.isFailure) return res
    }
    for (entry in entries) {
      val res =
        cloudRepo.upsertDayEntry(
          currentUserId,
          entry,
          existsRemotely = entry.epochDay in knownRemoteEntryDays,
        )
      if (res.isFailure) return res
    }
    return cloudRepo.upsertPreferences(
      currentUserId,
      prefs,
      existsRemotely = knownRemotePrefsExists,
    )
  }

  fun stopListenersForSignOut() {
    listenerJob?.cancel()
    listenerJob = null
  }

  override fun onCleared() {
    super.onCleared()
    listenerJob?.cancel()
  }

  class Factory(
    private val databaseId: String,
    private val db: AppDatabase,
    private val prefsRepo: UserPreferencesRepository,
    private val currentUserId: String,
    private val onRemoteDataApplied: () -> Unit,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      val firestore = FirebaseFirestore.getInstance(databaseId)
      val cloudRepo = CloudSyncRepository(firestore)
      val shiftRepo = ShiftRepository(db)
      return CloudSyncViewModel(
        cloudRepo = cloudRepo,
        shiftRepo = shiftRepo,
        prefsRepo = prefsRepo,
        currentUserId = currentUserId,
        onRemoteDataApplied = onRemoteDataApplied,
      ) as T
    }
  }

  private companion object {
    const val TAG = "CloudSyncVM"
  }
}
