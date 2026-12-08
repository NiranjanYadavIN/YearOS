package com.yearos.android.data.repository

import android.content.Context
import android.net.Uri
import androidx.annotation.VisibleForTesting
import androidx.room.withTransaction
import com.yearos.android.data.local.YearOsDao
import com.yearos.android.data.local.YearOsDatabase
import com.yearos.android.data.preferences.FocusTimerPersistedState
import com.yearos.android.data.preferences.UserPreferencesRepository
import com.yearos.android.util.ImageSizeValidationException
import com.yearos.android.util.ImageValidationException
import com.yearos.android.util.SupportedImageFormat
import com.yearos.android.util.YearOsImageValidator
import com.yearos.android.worker.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@VisibleForTesting
enum class RestoreFaultPoint {
    AFTER_STAGE_IMAGES,
    AFTER_PREPARE_JOURNAL,
    BEFORE_BACKUP_RENAME,
    AFTER_BACKUP_RENAME,
    AFTER_FILES_SWAPPED,
    BEFORE_ROOM_COMMIT,
    AFTER_ROOM_COMMIT,
    BEFORE_TIMER_CANCEL,
    AFTER_TIMER_CANCEL,
    BEFORE_PREFS_COMMIT,
    AFTER_PREFS_COMMIT,
    BEFORE_CLEANUP,
    BEFORE_ROLLBACK_VISION_SWAP,
}

@VisibleForTesting
internal class SimulatedCrashException(message: String = "Simulated process death") : Error(message)

@Serializable
internal data class RestoreJournalState(
    val recoveryId: String,
    val phase: String,
    val visionBackupDirName: String,
    val visionStagingDirName: String,
    val preSnapshotFileName: String,
    val hadOriginalVisionDir: Boolean = false,
)

@Serializable
internal data class PreRestoreSnapshot(
    val bundle: YearOsBackupBundle,
    val focusTimer: FocusTimerPersistedState,
)

internal class BackupRecoveryCoordinator(
    private val db: YearOsDatabase,
    private val dao: YearOsDao,
    private val prefsRepo: UserPreferencesRepository,
    private val appContext: Context,
) {
    private val recoveryJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @VisibleForTesting
    internal var onRestoreFaultPoint: (suspend (RestoreFaultPoint) -> Unit)? = null

    @VisibleForTesting
    internal var timerCancelOverride: (suspend () -> Unit)? = null

    private val recoveryDir: File
        get() = File(appContext.filesDir, RECOVERY_DIR_NAME)

    private val journalFile: File
        get() = File(recoveryDir, JOURNAL_FILE_NAME)

    fun hasPendingRecoveryJournal(): Boolean = journalFile.exists()

    suspend fun reconcilePendingRestoreIfNeededLocked(
        clearTables: suspend () -> Unit,
    ) {
        if (!journalFile.exists()) {
            cleanupOrphanedTempDirs()
            return
        }
        withContext(Dispatchers.IO + NonCancellable) {
            val state = runCatching {
                recoveryJson.decodeFromString<RestoreJournalState>(journalFile.readText(Charsets.UTF_8))
            }.getOrNull()
            if (state == null) {
                return@withContext
            }
            if (state.phase == PHASE_PREFS_COMMITTED) {
                finishForwardCleanupLocked(state)
            } else {
                val snapFile = File(recoveryDir, state.preSnapshotFileName)
                if (!snapFile.exists()) {
                    throw BackupIoException("Pre-restore recovery snapshot is missing; preserving remaining backup files.")
                }
                val preSnap = recoveryJson.decodeFromString<PreRestoreSnapshot>(
                    snapFile.readText(Charsets.UTF_8),
                )
                rollbackFromJournalLocked(state, preSnap, clearTables)
            }
        }
    }

    suspend fun executeAtomicRestoreLocked(
        plan: ValidatedBackupPlan,
        decodedImages: Map<String, Pair<ByteArray, SupportedImageFormat>>,
        resolveInternalVisionFile: (String) -> File?,
        exportSnapshotLocked: suspend () -> YearOsBackupBundle,
        clearTables: suspend () -> Unit,
    ) {
        currentCoroutineContext().ensureActive()

        val previousBundle = exportSnapshotLocked()
        val previousTimer = prefsRepo.focusTimerFlow.first()
        val preSnapshot = PreRestoreSnapshot(
            bundle = previousBundle,
            focusTimer = previousTimer,
        )

        val recoveryId = UUID.randomUUID().toString()
        val visionDir = File(appContext.filesDir, "vision")
        val stagingDirName = "vision_staging_$recoveryId"
        val backupDirName = "vision_prev_$recoveryId"
        val stagingDir = File(appContext.filesDir, stagingDirName)
        val backupDir = File(appContext.filesDir, backupDirName)
        val snapFileName = "pre_restore_$recoveryId.json"
        val snapFile = File(recoveryDir, snapFileName)

        var journalState: RestoreJournalState? = null

        try {
            val remappedVisionItems = withContext(Dispatchers.IO) {
                if (!stagingDir.mkdirs()) {
                    throw BackupIoException("Unable to prepare temporary staging folder.")
                }
                val uriToFinalUri = mutableMapOf<String, String>()
                decodedImages.forEach { (origUri, pair) ->
                    val (decoded, format) = pair
                    val fileName = "vision_${UUID.randomUUID()}.${format.extension}"
                    val stagedFile = File(stagingDir, fileName)
                    writeAtomicBytes(stagedFile, decoded)
                    uriToFinalUri[origUri] = Uri.fromFile(File(visionDir, fileName)).toString()
                }
                // Preserve existing local files for legacy v1 backups without embedded image map
                plan.visionItems.map { item ->
                    val mapped = uriToFinalUri[item.imageUri]
                    if (mapped != null) {
                        item.copy(imageUri = mapped)
                    } else {
                        val existingFile = resolveInternalVisionFile(item.imageUri)
                        if (existingFile != null && existingFile.exists()) {
                            val copiedName = existingFile.name
                            existingFile.copyTo(File(stagingDir, copiedName), overwrite = true)
                            item.copy(imageUri = Uri.fromFile(File(visionDir, copiedName)).toString())
                        } else {
                            item
                        }
                    }
                }
            }
            onRestoreFaultPoint?.invoke(RestoreFaultPoint.AFTER_STAGE_IMAGES)

            withContext(Dispatchers.IO) {
                if (!recoveryDir.exists() && !recoveryDir.mkdirs()) {
                    throw BackupIoException("Unable to prepare durable recovery directory.")
                }
                writeAtomicBytes(snapFile, recoveryJson.encodeToString(preSnapshot).toByteArray(Charsets.UTF_8))
                val hadOriginalVision = visionDir.exists()
                val initialState = RestoreJournalState(
                    recoveryId = recoveryId,
                    phase = PHASE_PREPARED,
                    visionBackupDirName = backupDirName,
                    visionStagingDirName = stagingDirName,
                    preSnapshotFileName = snapFileName,
                    hadOriginalVisionDir = hadOriginalVision,
                )
                persistJournalState(initialState)
                journalState = initialState
            }
            onRestoreFaultPoint?.invoke(RestoreFaultPoint.AFTER_PREPARE_JOURNAL)
            onRestoreFaultPoint?.invoke(RestoreFaultPoint.BEFORE_BACKUP_RENAME)

            withContext(NonCancellable) {
                val activeState = journalState ?: error("Recovery journal not initialized")

                withContext(Dispatchers.IO) {
                    if (visionDir.exists()) {
                        if (!renameOrMoveDirectory(visionDir, backupDir)) {
                            throw BackupIoException("Unable to stage existing Vision Board photos for rollback.")
                        }
                        val backupMovedState = activeState.copy(phase = PHASE_BACKUP_MOVED)
                        persistJournalState(backupMovedState)
                        journalState = backupMovedState
                        onRestoreFaultPoint?.invoke(RestoreFaultPoint.AFTER_BACKUP_RENAME)
                    }

                    if (!renameOrMoveDirectory(stagingDir, visionDir)) {
                        throw BackupIoException("Unable to move restored Vision Board photos into storage.")
                    }
                    val swappedState = (journalState ?: activeState).copy(phase = PHASE_FILES_SWAPPED)
                    persistJournalState(swappedState)
                    journalState = swappedState
                }
                onRestoreFaultPoint?.invoke(RestoreFaultPoint.AFTER_FILES_SWAPPED)
                onRestoreFaultPoint?.invoke(RestoreFaultPoint.BEFORE_ROOM_COMMIT)

                db.withTransaction {
                    clearTables()
                    insertAllTables(plan.copy(visionItems = remappedVisionItems))
                }
                val dbCommittedState = (journalState ?: activeState).copy(phase = PHASE_DB_COMMITTED)
                withContext(Dispatchers.IO) {
                    persistJournalState(dbCommittedState)
                    journalState = dbCommittedState
                }
                onRestoreFaultPoint?.invoke(RestoreFaultPoint.AFTER_ROOM_COMMIT)

                onRestoreFaultPoint?.invoke(RestoreFaultPoint.BEFORE_TIMER_CANCEL)
                val customCancel = timerCancelOverride
                if (customCancel != null) {
                    customCancel.invoke()
                } else {
                    ReminderScheduler.cancelFocusCompletion(appContext)
                }
                onRestoreFaultPoint?.invoke(RestoreFaultPoint.AFTER_TIMER_CANCEL)

                onRestoreFaultPoint?.invoke(RestoreFaultPoint.BEFORE_PREFS_COMMIT)
                prefsRepo.restoreSnapshotAndTimer(plan.preferences, FocusTimerPersistedState())
                val prefsCommittedState = (journalState ?: activeState).copy(phase = PHASE_PREFS_COMMITTED)
                withContext(Dispatchers.IO) {
                    persistJournalState(prefsCommittedState)
                    journalState = prefsCommittedState
                }
                onRestoreFaultPoint?.invoke(RestoreFaultPoint.AFTER_PREFS_COMMIT)

                onRestoreFaultPoint?.invoke(RestoreFaultPoint.BEFORE_CLEANUP)
                withContext(Dispatchers.IO) {
                    finishForwardCleanupLocked(prefsCommittedState)
                }
            }
        } catch (t: Throwable) {
            if (t is SimulatedCrashException) {
                throw t
            }
            withContext(NonCancellable) {
                val activeState = journalState
                if (activeState != null) {
                    if (activeState.phase == PHASE_PREFS_COMMITTED) {
                        runCatching { finishForwardCleanupLocked(activeState) }
                    } else {
                        rollbackFromJournalLocked(activeState, preSnapshot, clearTables)
                    }
                } else {
                    withContext(Dispatchers.IO) {
                        if (stagingDir.exists()) stagingDir.deleteRecursively()
                    }
                }
            }
            if (t is CancellationException) {
                throw t
            }
            throw t
        }
    }

    private suspend fun rollbackFromJournalLocked(
        state: RestoreJournalState,
        preSnap: PreRestoreSnapshot,
        clearTables: suspend () -> Unit,
    ) {
        withContext(Dispatchers.IO + NonCancellable) {
            db.withTransaction {
                clearTables()
                insertAllTablesFromBundle(preSnap.bundle)
            }
            prefsRepo.restoreSnapshotAndTimer(preSnap.bundle.preferences, preSnap.focusTimer)

            val visionDir = File(appContext.filesDir, "vision")
            val backupDir = File(appContext.filesDir, state.visionBackupDirName)
            val stagingDir = File(appContext.filesDir, state.visionStagingDirName)
            val discardDir = File(appContext.filesDir, "vision_discard_${state.recoveryId}")

            onRestoreFaultPoint?.invoke(RestoreFaultPoint.BEFORE_ROLLBACK_VISION_SWAP)

            if (state.phase != PHASE_PREPARED) {
                val movedBrokenVisionOut = if (visionDir.exists()) {
                    renameOrMoveDirectory(visionDir, discardDir)
                } else {
                    true
                }
                if (!movedBrokenVisionOut) {
                    throw BackupIoException("Rollback failed before moving staged Vision Board folder; backup copy preserved.")
                }

                if (state.hadOriginalVisionDir) {
                    if (!backupDir.exists() || !renameOrMoveDirectory(backupDir, visionDir) || !visionDir.exists()) {
                        throw BackupIoException("Rollback failed restoring Vision Board backup copy; preserving recovery snapshot.")
                    }
                }
            }

            if (discardDir.exists()) discardDir.deleteRecursively()
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            File(recoveryDir, state.preSnapshotFileName).delete()
            journalFile.delete()
            cleanupOrphanedTempDirs()
        }
    }

    private fun finishForwardCleanupLocked(state: RestoreJournalState) {
        val backupDir = File(appContext.filesDir, state.visionBackupDirName)
        val stagingDir = File(appContext.filesDir, state.visionStagingDirName)
        val snapFile = File(recoveryDir, state.preSnapshotFileName)
        if (backupDir.exists() && !backupDir.deleteRecursively()) {
            throw BackupIoException("Unable to delete superseded Vision Board backup folder.")
        }
        if (stagingDir.exists()) {
            stagingDir.deleteRecursively()
        }
        if (snapFile.exists()) {
            snapFile.delete()
        }
        if (journalFile.exists() && !journalFile.delete()) {
            throw BackupIoException("Unable to finalize recovery journal cleanup.")
        }
        cleanupOrphanedTempDirs()
    }

    private fun cleanupOrphanedTempDirs() {
        val filesDir = appContext.filesDir
        filesDir.listFiles()?.forEach { child ->
            if (child.isDirectory &&
                (child.name.startsWith("vision_staging_") || child.name.startsWith("vision_discard_"))
            ) {
                child.deleteRecursively()
            }
        }
        if (recoveryDir.exists() && recoveryDir.listFiles().isNullOrEmpty()) {
            recoveryDir.delete()
        }
    }

    private fun persistJournalState(state: RestoreJournalState) {
        writeAtomicBytes(journalFile, recoveryJson.encodeToString(state).toByteArray(Charsets.UTF_8))
    }

    private fun writeAtomicBytes(target: File, bytes: ByteArray) {
        target.parentFile?.let { parent ->
            if (!parent.exists() && !parent.mkdirs()) {
                throw BackupIoException("Unable to create folder ${parent.name}")
            }
        }
        val tmp = File(target.parentFile, "${target.name}.tmp_${UUID.randomUUID()}")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                runCatching { out.fd.sync() }
            }
            if (target.exists() && !target.delete()) {
                throw BackupIoException("Unable to replace ${target.name}")
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            tmp.delete()
            if (t is BackupIoException) throw t
            throw BackupIoException("Storage write failed for ${target.name}: ${t.localizedMessage}", t)
        }
    }

    private fun renameOrMoveDirectory(source: File, dest: File): Boolean {
        if (!source.exists()) return true
        if (dest.exists()) {
            if (!dest.deleteRecursively()) return false
        }
        if (source.renameTo(dest)) return true
        return runCatching {
            source.copyRecursively(dest, overwrite = true)
            // Verify every file exists with matching length before deleting source
            source.walkTopDown().forEach { srcFile ->
                if (srcFile.isFile) {
                    val rel = srcFile.relativeTo(source).path
                    val copied = File(dest, rel)
                    if (!copied.exists() || copied.length() != srcFile.length()) {
                        throw BackupIoException("Verification mismatch copying ${srcFile.name}")
                    }
                }
            }
            source.deleteRecursively()
            true
        }.getOrElse {
            false
        }
    }

    private suspend fun insertAllTables(plan: ValidatedBackupPlan) {
        plan.goals.forEach { dao.insertGoal(it) }
        plan.milestones.forEach { dao.insertMilestone(it) }
        plan.habits.forEach { dao.insertHabit(it) }
        plan.habitLogs.forEach { dao.insertHabitLog(it) }
        plan.dailyTasks.forEach { dao.insertTask(it) }
        plan.taskLogs.forEach { dao.insertTaskLog(it) }
        plan.focusSessions.forEach { dao.insertFocusSession(it) }
        plan.journalEntries.forEach { dao.insertJournalEntry(it) }
        plan.visionItems.forEach { dao.insertVisionItem(it) }
        plan.lifeBalanceEntries.forEach { dao.insertLifeBalance(it) }
        plan.futureCapsules.forEach { dao.insertCapsule(it) }
        plan.quarterlyResets.forEach { dao.insertQuarterlyReset(it) }
        plan.dayNotes.forEach { dao.upsertDayNote(it) }
    }

    private suspend fun insertAllTablesFromBundle(bundle: YearOsBackupBundle) {
        bundle.goals.forEach { dao.insertGoal(it) }
        bundle.milestones.forEach { dao.insertMilestone(it) }
        bundle.habits.forEach { dao.insertHabit(it) }
        bundle.habitLogs.forEach { dao.insertHabitLog(it) }
        bundle.dailyTasks.forEach { dao.insertTask(it) }
        bundle.taskLogs.forEach { dao.insertTaskLog(it) }
        bundle.focusSessions.forEach { dao.insertFocusSession(it) }
        bundle.journalEntries.forEach { dao.insertJournalEntry(it) }
        bundle.visionItems.forEach { dao.insertVisionItem(it) }
        bundle.lifeBalanceEntries.forEach { dao.insertLifeBalance(it) }
        bundle.futureCapsules.forEach { dao.insertCapsule(it) }
        bundle.quarterlyResets.forEach { dao.insertQuarterlyReset(it) }
        bundle.dayNotes.forEach { dao.upsertDayNote(it) }
    }

    companion object {
        private const val RECOVERY_DIR_NAME = "restore_recovery"
        private const val JOURNAL_FILE_NAME = "recovery_state.json"

        const val PHASE_PREPARED = "PREPARED"
        const val PHASE_BACKUP_MOVED = "BACKUP_MOVED"
        const val PHASE_FILES_SWAPPED = "FILES_SWAPPED"
        const val PHASE_DB_COMMITTED = "DB_COMMITTED"
        const val PHASE_PREFS_COMMITTED = "PREFS_COMMITTED"

        fun validateEmbeddedImagesForBundle(
            embeddedVisionImages: Map<String, String>,
        ): Map<String, Pair<ByteArray, SupportedImageFormat>> {
            var totalDecodedBytes = 0
            val out = LinkedHashMap<String, Pair<ByteArray, SupportedImageFormat>>(embeddedVisionImages.size)
            embeddedVisionImages.forEach { (key, b64) ->
                if (key.isBlank() || b64.isBlank()) {
                    throw BackupValidationException("Backup contains malformed embedded image entry.")
                }
                if (b64.length > YearOsBackupBundle.MAX_SINGLE_VISION_IMAGE_BYTES * 2) {
                    throw BackupSizeExceededException("An embedded vision board photo exceeds allowed backup size.")
                }
                val (decoded, format) = try {
                    YearOsImageValidator.decodeAndValidateBase64(
                        encoded = b64,
                        maxDecodedBytes = YearOsBackupBundle.MAX_SINGLE_VISION_IMAGE_BYTES,
                    )!!
                } catch (e: ImageSizeValidationException) {
                    throw BackupSizeExceededException(e.message ?: "Embedded image exceeds single-image limit.")
                } catch (e: ImageValidationException) {
                    throw BackupValidationException(e.message ?: "Embedded image failed validation.")
                }
                totalDecodedBytes += decoded.size
                if (totalDecodedBytes > YearOsBackupBundle.MAX_TOTAL_VISION_IMAGE_BYTES) {
                    throw BackupSizeExceededException("Total embedded vision board images exceed 12 MB limit.")
                }
                out[key] = decoded to format
            }
            return out
        }
    }
}
