package com.yearos.android

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.JournalEntryEntity
import com.yearos.android.data.local.MilestoneEntity
import com.yearos.android.data.local.VisionItemEntity
import com.yearos.android.data.local.YearOsDatabase
import com.yearos.android.data.preferences.FocusTimerPersistedState
import com.yearos.android.data.preferences.UserPreferencesRepository
import com.yearos.android.data.repository.BackupIoException
import com.yearos.android.data.repository.BackupRecoveryCoordinator
import com.yearos.android.data.repository.BackupSizeExceededException
import com.yearos.android.data.repository.BackupValidationException
import com.yearos.android.data.repository.RestoreFaultPoint
import com.yearos.android.data.repository.SimulatedCrashException
import com.yearos.android.data.repository.YearOsBackupBundle
import com.yearos.android.data.repository.YearOsRepository
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.ui.viewmodel.YearOsViewModel
import com.yearos.android.util.PickedVisionImageResult
import com.yearos.android.util.YearOsImageValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.CRC32

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YearOsRestoreAndImageFaultTest {

    private lateinit var context: Context
    private lateinit var db: YearOsDatabase
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var repo: YearOsRepository

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        cleanupDirectories()
        db = Room.inMemoryDatabaseBuilder(context, YearOsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runCatching {
            if (!WorkManager.isInitialized()) {
                WorkManager.initialize(context, Configuration.Builder().build())
            }
        }
        prefsRepo = UserPreferencesRepository(context)
        repo = YearOsRepository(db, prefsRepo, context)
        runBlocking {
            repo.deleteAllLocalData()
        }
    }

    @After
    fun tearDown() {
        repo.setRestoreFaultPointHook(null)
        repo.setTimerCancelOverride(null)
        prefsRepo.onBeforeRestorePreferencesWrite = null
        db.close()
        cleanupDirectories()
    }

    private fun cleanupDirectories() {
        context.filesDir.listFiles()?.forEach { child ->
            if (child.name == "vision" ||
                child.name == "restore_recovery" ||
                child.name.startsWith("vision_staging_") ||
                child.name.startsWith("vision_prev_") ||
                child.name.startsWith("vision_discard_")
            ) {
                child.deleteRecursively()
            }
        }
        File(context.cacheDir, "backup_preview").deleteRecursively()
        File(context.cacheDir, "vision_pick_tmp").deleteRecursively()
    }

    private fun createValidPngBytes(width: Int = 12, height: Int = 12, color: Int = 0xFF336699.toInt()): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun createValidJpegBytes(width: Int = 12, height: Int = 12, color: Int = 0xFFCC4422.toInt()): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun craftPngDimensionBomb(width: Int, height: Int): ByteArray {
        val out = ByteArrayOutputStream()
        // PNG magic header
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        fun writeChunk(type: String, data: ByteArray) {
            out.write(ByteBuffer.allocate(4).putInt(data.size).array())
            val typeBytes = type.toByteArray(Charsets.US_ASCII)
            out.write(typeBytes)
            out.write(data)
            val crc = CRC32().apply {
                update(typeBytes)
                update(data)
            }
            out.write(ByteBuffer.allocate(4).putInt(crc.value.toInt()).array())
        }
        val ihdr = ByteBuffer.allocate(13)
            .putInt(width)
            .putInt(height)
            .put(8.toByte())
            .put(6.toByte())
            .put(0.toByte())
            .put(0.toByte())
            .put(0.toByte())
            .array()
        writeChunk("IHDR", ihdr)
        writeChunk("IEND", ByteArray(0))
        return out.toByteArray()
    }

    private suspend fun seedOldAndBuildTargetBundles(): Triple<ByteArray, ByteArray, YearOsBackupBundle> {
        repo.deleteAllLocalData()
        repo.setTimerCancelOverride { }
        val visionDir = File(context.filesDir, "vision").apply { mkdirs() }

        val targetBytes = createValidPngBytes(16, 16, 0xFF11AA44.toInt())
        val targetFile = File(visionDir, "target_seed.png").apply { writeBytes(targetBytes) }
        prefsRepo.saveOnboarding("TargetUser", listOf("Career", "Health"))
        prefsRepo.saveFocusTimerState(FocusTimerPersistedState(modeLabel = "Pomodoro", remainingSeconds = 1500, isRunning = false))
        val tGoalId = db.dao().insertGoal(GoalEntity(id = 700L, title = "Target Goal", category = "Career", targetYear = 2027, dueDateIso = "2027-12-31"))
        db.dao().insertMilestone(MilestoneEntity(id = 701L, goalId = tGoalId, title = "Target Milestone", dueDateIso = "2027-06-30"))
        db.dao().insertVisionItem(
            VisionItemEntity(
                id = 702L,
                title = "Target Vision",
                imageUri = Uri.fromFile(targetFile).toString(),
                linkedGoalId = tGoalId,
                targetYear = 2027,
            ),
        )
        val targetBundle = repo.exportBackupBundle(recordTimestamp = false)

        repo.deleteAllLocalData()
        val oldDir = File(context.filesDir, "vision").apply { mkdirs() }
        val oldBytes = createValidJpegBytes(10, 10, 0xFFAA2211.toInt())
        val oldFile = File(oldDir, "old_live.jpg").apply { writeBytes(oldBytes) }
        prefsRepo.saveOnboarding("OldUser", listOf("Peace"))
        prefsRepo.saveFocusTimerState(
            FocusTimerPersistedState(
                modeLabel = "Deep",
                totalSeconds = 3000,
                remainingSeconds = 2400,
                isRunning = true,
                targetEndEpochMillis = System.currentTimeMillis() + 2_400_000L,
                activeTaskTitle = "Old Focus",
                sessionId = "old-session-id",
            ),
        )
        val oGoalId = db.dao().insertGoal(GoalEntity(id = 100L, title = "Old Live Goal", category = "Growth", targetYear = 2027, dueDateIso = "2027-11-30"))
        db.dao().insertMilestone(MilestoneEntity(id = 101L, goalId = oGoalId, title = "Old Milestone", dueDateIso = "2027-05-01"))
        db.dao().insertVisionItem(
            VisionItemEntity(
                id = 102L,
                title = "Old Vision",
                imageUri = Uri.fromFile(oldFile).toString(),
                linkedGoalId = oGoalId,
                targetYear = 2027,
            ),
        )
        return Triple(oldBytes, targetBytes, targetBundle)
    }

    private suspend fun assertMatchesOldState(expectedOldBytes: ByteArray) {
        assertEquals("OldUser", prefsRepo.getPreferencesOnce().userName)
        val timer = prefsRepo.focusTimerFlow.first()
        assertTrue(timer.isRunning)
        assertEquals("old-session-id", timer.sessionId)
        val goals = repo.allGoals.first()
        assertEquals(listOf(100L to "Old Live Goal"), goals.map { it.id to it.title })
        val milestones = repo.milestones.first()
        assertEquals(listOf(101L to 100L), milestones.map { it.id to it.goalId })
        val vision = repo.visionItems.first()
        assertEquals(1, vision.size)
        assertEquals(102L, vision.first().id)
        val diskFile = File(Uri.parse(vision.first().imageUri).path!!)
        assertTrue("Expected old vision image on disk", diskFile.exists())
        assertArrayEquals(expectedOldBytes, diskFile.readBytes())
    }

    private suspend fun assertMatchesRestoredState(expectedTargetBytes: ByteArray) {
        assertEquals("TargetUser", prefsRepo.getPreferencesOnce().userName)
        val timer = prefsRepo.focusTimerFlow.first()
        assertFalse(timer.isRunning)
        assertEquals("", timer.sessionId)
        val goals = repo.allGoals.first()
        assertEquals(listOf(700L to "Target Goal"), goals.map { it.id to it.title })
        val milestones = repo.milestones.first()
        assertEquals(listOf(701L to 700L), milestones.map { it.id to it.goalId })
        val vision = repo.visionItems.first()
        assertEquals(1, vision.size)
        assertEquals(702L, vision.first().id)
        val diskFile = File(Uri.parse(vision.first().imageUri).path!!)
        assertTrue("Expected target vision image on disk", diskFile.exists())
        assertArrayEquals(expectedTargetBytes, diskFile.readBytes())
    }

    @Test
    fun reg01RestoreRollsBackCompletelyAtEveryPreCommitFaultAndCompletesAtPostPrefsFault() = runBlocking<Unit> {
        val preCommitPoints = listOf(
            RestoreFaultPoint.AFTER_STAGE_IMAGES,
            RestoreFaultPoint.AFTER_PREPARE_JOURNAL,
            RestoreFaultPoint.BEFORE_BACKUP_RENAME,
            RestoreFaultPoint.AFTER_BACKUP_RENAME,
            RestoreFaultPoint.AFTER_FILES_SWAPPED,
            RestoreFaultPoint.BEFORE_ROOM_COMMIT,
            RestoreFaultPoint.AFTER_ROOM_COMMIT,
            RestoreFaultPoint.BEFORE_TIMER_CANCEL,
            RestoreFaultPoint.AFTER_TIMER_CANCEL,
            RestoreFaultPoint.BEFORE_PREFS_COMMIT,
        )

        val (oldBytes, targetBytes, targetBundle) = seedOldAndBuildTargetBundles()

        for (faultPoint in preCommitPoints) {
            repo.setRestoreFaultPointHook { fp ->
                if (fp == faultPoint) throw IOException("Injected fault at $fp")
            }
            var failed = false
            try {
                repo.restoreFromBackup(targetBundle)
            } catch (_: IOException) {
                failed = true
            }
            assertTrue("Expected failure at $faultPoint", failed)
            assertMatchesOldState(oldBytes)
            assertFalse(
                "Journal should be cleaned after rollback at $faultPoint",
                File(context.filesDir, "restore_recovery/recovery_state.json").exists(),
            )
        }

        // Also inject failure inside prefsRepo.restoreSnapshotAndTimer
        repo.setRestoreFaultPointHook(null)
        prefsRepo.onBeforeRestorePreferencesWrite = {
            prefsRepo.onBeforeRestorePreferencesWrite = null
            throw IOException("Injected DataStore failure")
        }
        var prefsFailed = false
        try {
            repo.restoreFromBackup(targetBundle)
        } catch (_: IOException) {
            prefsFailed = true
        }
        prefsRepo.onBeforeRestorePreferencesWrite = null
        assertTrue(prefsFailed)
        assertMatchesOldState(oldBytes)

        // Post-prefs faults (AFTER_PREFS_COMMIT, BEFORE_CLEANUP): restored state MUST commit forward cleanly
        repo.setRestoreFaultPointHook { fp ->
            if (fp == RestoreFaultPoint.BEFORE_CLEANUP) throw IOException("Injected post-commit cleanup fault")
        }
        var postCommitThrew = false
        try {
            repo.restoreFromBackup(targetBundle)
        } catch (_: IOException) {
            postCommitThrew = true
        }
        assertTrue(postCommitThrew)
        assertMatchesRestoredState(targetBytes)
        assertFalse(File(context.filesDir, "restore_recovery/recovery_state.json").exists())
    }

    @Test
    fun reg01SimulatedProcessCrashAtEachCheckpointReconcilesCleanlyOnStartup() = runBlocking<Unit> {
        val preCommitCrashPoints = listOf(
            RestoreFaultPoint.AFTER_PREPARE_JOURNAL,
            RestoreFaultPoint.AFTER_BACKUP_RENAME,
            RestoreFaultPoint.AFTER_FILES_SWAPPED,
            RestoreFaultPoint.AFTER_ROOM_COMMIT,
            RestoreFaultPoint.AFTER_TIMER_CANCEL,
        )
        for (crashPoint in preCommitCrashPoints) {
            val (oldBytes, _, targetBundle) = seedOldAndBuildTargetBundles()
            repo.setRestoreFaultPointHook { fp ->
                if (fp == crashPoint) throw SimulatedCrashException("Crash at $fp")
            }
            var crashed = false
            try {
                repo.restoreFromBackup(targetBundle)
            } catch (_: SimulatedCrashException) {
                crashed = true
            }
            assertTrue(crashed)
            assertTrue(
                "Journal must remain on disk after process kill at $crashPoint",
                File(context.filesDir, "restore_recovery/recovery_state.json").exists(),
            )

            // Simulate app restart with fresh repository instance
            val restartedRepo = YearOsRepository(db, prefsRepo, context)
            restartedRepo.reconcilePendingRestoreIfNeeded()
            assertMatchesOldState(oldBytes)
            assertFalse(File(context.filesDir, "restore_recovery/recovery_state.json").exists())
            repo.setRestoreFaultPointHook(null)
        }

        // Crash AFTER_PREFS_COMMIT -> restart must roll FORWARD cleanly
        val (_, targetBytes, targetBundle) = seedOldAndBuildTargetBundles()
        repo.setRestoreFaultPointHook { fp ->
            if (fp == RestoreFaultPoint.AFTER_PREFS_COMMIT) throw SimulatedCrashException("Crash after prefs commit")
        }
        var crashedPostPrefs = false
        try {
            repo.restoreFromBackup(targetBundle)
        } catch (_: SimulatedCrashException) {
            crashedPostPrefs = true
        }
        assertTrue(crashedPostPrefs)
        assertTrue(File(context.filesDir, "restore_recovery/recovery_state.json").exists())

        val restartedRepo = YearOsRepository(db, prefsRepo, context)
        restartedRepo.reconcilePendingRestoreIfNeeded()
        assertMatchesRestoredState(targetBytes)
        assertFalse(File(context.filesDir, "restore_recovery/recovery_state.json").exists())
    }

    @Test
    fun reg01FailedRollbackPreservesBackupCopyAndRecoversOnNextReconcileAndHandlesCancellationAndRepeats() = runBlocking<Unit> {
        val (oldBytes, targetBytes, targetBundle) = seedOldAndBuildTargetBundles()

        // Fail forward at BEFORE_PREFS_COMMIT AND fail rollback once at BEFORE_ROLLBACK_VISION_SWAP
        repo.setRestoreFaultPointHook { fp ->
            when (fp) {
                RestoreFaultPoint.BEFORE_PREFS_COMMIT -> throw IOException("Primary failure")
                RestoreFaultPoint.BEFORE_ROLLBACK_VISION_SWAP -> throw IOException("Rollback IO failure")
                else -> Unit
            }
        }
        var doubleFailed = false
        try {
            repo.restoreFromBackup(targetBundle)
        } catch (_: IOException) {
            doubleFailed = true
        }
        assertTrue(doubleFailed)
        // Durable journal + recovery backup MUST still exist so next startup heals!
        assertTrue(File(context.filesDir, "restore_recovery/recovery_state.json").exists())

        // Retry reconcile after transient IO condition clears
        repo.setRestoreFaultPointHook(null)
        repo.reconcilePendingRestoreIfNeeded()
        assertMatchesOldState(oldBytes)
        assertFalse(File(context.filesDir, "restore_recovery/recovery_state.json").exists())

        // CancellationException triggers rollback and preserves CancellationException
        repo.setRestoreFaultPointHook { fp ->
            if (fp == RestoreFaultPoint.AFTER_ROOM_COMMIT) throw CancellationException("User/job cancelled")
        }
        var cancelled = false
        try {
            repo.restoreFromBackup(targetBundle)
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertMatchesOldState(oldBytes)

        // Repeated consecutive full restores succeed cleanly
        repo.setRestoreFaultPointHook(null)
        repo.restoreFromBackup(targetBundle)
        assertMatchesRestoredState(targetBytes)
        repo.restoreFromBackup(targetBundle)
        assertMatchesRestoredState(targetBytes)
    }

    @Test
    fun reg01ConcurrentWorkerAndRestoreAndPostCommitReminderFailureBehaveSafely() = runBlocking<Unit> {
        val (_, targetBytes, targetBundle) = seedOldAndBuildTargetBundles()

        // Concurrent restore + worker coordination lock + goal mutation serialized via globalMutationMutex
        coroutineScope {
            val a = async { repo.restoreFromBackup(targetBundle) }
            val b = async {
                repo.withWorkerCoordinationLock {
                    val snap = prefsRepo.getPreferencesOnce()
                    val goals = db.dao().getAllGoalsOnce()
                    // Must NEVER observe a torn state (either old OR restored!)
                    assertTrue(
                        (snap.userName == "OldUser" && goals.none { it.title == "Target Goal" }) ||
                            (snap.userName == "TargetUser" && goals.any { it.title == "Target Goal" }),
                    )
                    true
                }
            }
            val c = async {
                repo.saveGoal(GoalEntity(title = "Concurrent Extra Goal", category = "Growth", targetYear = 2027, dueDateIso = "2027-12-31"))
            }
            val results = awaitAll(a, b, c)
            assertEquals(true, results[1])
        }
        assertEquals("TargetUser", prefsRepo.getPreferencesOnce().userName)

        // ViewModel reminder sync failure AFTER restore commit keeps restored data intact and surfaces warning
        val app = context as YearOsApplication
        val vm = YearOsViewModel(app, repo, prefsRepo)
        val latest = AtomicReference(vm.uiState.value)
        val collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        collectorScope.launch { vm.uiState.collect { latest.set(it) } }
        try {
            awaitMainCondition { !latest.get().isLoading }
            val stagedFile = File(context.cacheDir, "valid_restore.json").apply {
                writeText(json.encodeToString(targetBundle))
            }
            vm.syncRemindersOverride = { throw IllegalStateException("WorkManager unavailable") }
            vm.inspectBackupFromUri(Uri.fromFile(stagedFile))
            awaitMainCondition { !latest.get().isLoading && latest.get().pendingBackupPreview != null }
            val token = latest.get().pendingBackupPreview!!.previewToken

            vm.confirmRestoreBackup(token)
            awaitMainCondition { !latest.get().isRestoringBackup && latest.get().statusBannerMessage?.contains("reminder", ignoreCase = true) == true }
            assertTrue(latest.get().statusBannerIsError)
            assertMatchesRestoredState(targetBytes)
            stagedFile.delete()
        } finally {
            collectorScope.cancel()
        }
    }

    @Test
    fun reg02RejectsInvalidTruncatedUnsupportedAndOversizedImagesBeforeMutation() = runBlocking<Unit> {
        val (oldBytes, _, targetBundle) = seedOldAndBuildTargetBundles()

        val truncatedJpg = createValidJpegBytes().let { it.copyOf(it.size - 4) }
        val truncatedPng = createValidPngBytes().let { it.copyOf(it.size - 10) }
        val gifHeader = "GIF89a\u0001\u0000\u0001\u0000\u0000\u0000\u0000;".toByteArray(Charsets.US_ASCII)
        val dimBombPng = craftPngDimensionBomb(9000, 100)
        val pixelBombPng = craftPngDimensionBomb(5000, 5000) // 25 MP > 16 MP

        val badPayloads = listOf(
            "not_base64%%%",
            "",
            Base64.encodeToString("random invalid payload bytes".toByteArray(), Base64.NO_WRAP),
            Base64.encodeToString(truncatedJpg, Base64.NO_WRAP),
            Base64.encodeToString(truncatedPng, Base64.NO_WRAP),
            Base64.encodeToString(gifHeader, Base64.NO_WRAP),
            Base64.encodeToString(dimBombPng, Base64.NO_WRAP),
            Base64.encodeToString(pixelBombPng, Base64.NO_WRAP),
        )

        badPayloads.forEachIndexed { idx, badB64 ->
            val badBundle = targetBundle.copy(
                embeddedVisionImages = mapOf("file:///vision/bad_$idx.png" to badB64),
            )
            var rejected = false
            try {
                repo.restoreFromBackup(badBundle)
            } catch (_: BackupValidationException) {
                rejected = true
            }
            assertTrue("Expected rejection for bad payload #$idx", rejected)
            // Previous live vision image & DB MUST remain completely intact
            assertMatchesOldState(oldBytes)
        }

        // Aggregate > 12 MB image payload cap rejection
        val maxSingle = createValidPngBytes(200, 200)
        val singleB64 = Base64.encodeToString(maxSingle, Base64.NO_WRAP)
        // Verify validator directly with tight total limit via BackupRecoveryCoordinator & large individual limit
        val overSingleLimitBytes = ByteArray(YearOsBackupBundle.MAX_SINGLE_VISION_IMAGE_BYTES + 32)
        val oversizedResult = YearOsImageValidator.validateImageBytes(overSingleLimitBytes, YearOsBackupBundle.MAX_SINGLE_VISION_IMAGE_BYTES.toLong())
        assertTrue(oversizedResult is com.yearos.android.util.ImageValidationResult.Invalid)
        assertTrue((oversizedResult as com.yearos.android.util.ImageValidationResult.Invalid).isSizeExceeded)

        // Total >12 MB check using valid 650 KB buffers? Craft multiple 650KB+ valid PNGs (padded comment chunk) would work cleanly
        val paddedPng = run {
            val base = createValidPngBytes(4, 4)
            // Insert valid PNG tEXt chunk (700 KB) right before IEND (last 12 bytes)
            val prefix = base.copyOf(base.size - 12)
            val suffix = base.copyOfRange(base.size - 12, base.size)
            val textData = ByteArray(700_000) { 'A'.code.toByte() }
            textData[0] = 'k'.code.toByte()
            textData[1] = 0
            val bos = ByteArrayOutputStream()
            bos.write(prefix)
            bos.write(ByteBuffer.allocate(4).putInt(textData.size).array())
            val type = "tEXt".toByteArray(Charsets.US_ASCII)
            bos.write(type)
            bos.write(textData)
            val crc = CRC32().apply {
                update(type)
                update(textData)
            }
            bos.write(ByteBuffer.allocate(4).putInt(crc.value.toInt()).array())
            bos.write(suffix)
            bos.toByteArray()
        }
        val bigPngB64 = Base64.encodeToString(paddedPng, Base64.NO_WRAP)
        val aggregateImages = (1..19).associate { i -> "file:///vision/img_$i.png" to bigPngB64 } // 19 * 700KB > 12 MB
        var aggRejected = false
        try {
            repo.validateBackupBundle(targetBundle.copy(embeddedVisionImages = aggregateImages))
        } catch (_: BackupSizeExceededException) {
            aggRejected = true
        }
        assertTrue("Expected aggregate 12 MB cap rejection", aggRejected)
        assertTrue(singleB64.isNotEmpty())

        // Vision picker helper rejects truncated/corrupt URI and accepts valid PNG
        val badPickFile = File(context.cacheDir, "corrupt_pick.gif").apply { writeBytes(gifHeader) }
        val goodPickFile = File(context.cacheDir, "valid_pick.png").apply { writeBytes(createValidPngBytes()) }
        val badRes = YearOsImageValidator.validateAndCopyPickedImage(context, Uri.fromFile(badPickFile))
        assertTrue(badRes is PickedVisionImageResult.Error)
        val goodRes = YearOsImageValidator.validateAndCopyPickedImage(context, Uri.fromFile(goodPickFile))
        assertTrue(goodRes is PickedVisionImageResult.Success)
        badPickFile.delete()
        goodPickFile.delete()
    }

    @Test
    fun reg06BindsRestoreConfirmationStrictlyToImmutableStagedPayloadAndToken() = runBlocking<Unit> {
        val (_, targetBytes, bundle1) = seedOldAndBuildTargetBundles()
        val bundle2 = bundle1.copy(
            preferences = bundle1.preferences.copy(userName = "SecondPayloadUser"),
            goals = listOf(GoalEntity(id = 800L, title = "Second Payload Goal", category = "Health", targetYear = 2027, dueDateIso = "2027-12-31")),
            milestones = emptyList(),
            visionItems = emptyList(),
            embeddedVisionImages = emptyMap(),
        )

        val sourceFile = File(context.cacheDir, "mutable_provider_backup.json").apply {
            writeText(json.encodeToString(bundle1))
        }
        val app = context as YearOsApplication
        val vm = YearOsViewModel(app, repo, prefsRepo)
        val latest = AtomicReference(vm.uiState.value)
        val collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        collectorScope.launch { vm.uiState.collect { latest.set(it) } }
        try {
            awaitMainCondition { !latest.get().isLoading }

            // Inspect backup #1 -> token1
            vm.inspectBackupFromUri(Uri.fromFile(sourceFile))
            awaitMainCondition { latest.get().pendingBackupPreview != null }
            val preview1 = latest.get().pendingBackupPreview!!
            val token1 = preview1.previewToken
            val stagedFile1 = File(context.cacheDir, "backup_preview/preview_$token1.json")
            assertTrue("Staged immutable file must exist during preview", stagedFile1.exists())

            // Mutate source file to completely different payload AFTER preview AND delete it later
            sourceFile.writeText(json.encodeToString(bundle2))
            assertTrue(sourceFile.delete())

            // Confirming token1 restores ORIGINAL bundle1 ("TargetUser") even though source file was modified and deleted!
            vm.confirmRestoreBackup(token1)
            awaitMainCondition { !latest.get().isRestoringBackup && latest.get().statusBannerMessage == "Backup restored locally" }
            assertMatchesRestoredState(targetBytes)
            assertFalse("Staged file must be cleaned up after confirm", stagedFile1.exists())

            // Confirming twice with already-consumed token1 MUST be rejected
            vm.confirmRestoreBackup(token1)
            awaitMainCondition { latest.get().statusBannerMessage == "No validated backup preview matches this confirmation." }
            assertTrue(latest.get().statusBannerIsError)

            // Inspect backup A then replace with backup B -> tokenA invalidated and stagedA deleted
            val fileA = File(context.cacheDir, "backup_a.json").apply { writeText(json.encodeToString(bundle1)) }
            val fileB = File(context.cacheDir, "backup_b.json").apply { writeText(json.encodeToString(bundle2)) }
            vm.inspectBackupFromUri(Uri.fromFile(fileA))
            awaitMainCondition { latest.get().pendingBackupPreview?.goalsCount == 1 && latest.get().pendingBackupPreview?.visionItemsCount == 1 }
            val tokenA = latest.get().pendingBackupPreview!!.previewToken
            val stagedA = File(context.cacheDir, "backup_preview/preview_$tokenA.json")
            assertTrue(stagedA.exists())

            vm.inspectBackupFromUri(Uri.fromFile(fileB))
            awaitMainCondition { latest.get().pendingBackupPreview != null && latest.get().pendingBackupPreview!!.previewToken != tokenA }
            val tokenB = latest.get().pendingBackupPreview!!.previewToken
            assertNotEquals(tokenA, tokenB)
            assertFalse("Previous staged preview must be deleted when selecting another backup", stagedA.exists())

            // Confirming stale tokenA is rejected; dismissing cleans up stagedB
            vm.confirmRestoreBackup(tokenA)
            awaitMainCondition { latest.get().statusBannerMessage == "No validated backup preview matches this confirmation." }
            vm.dismissBackupPreview()
            awaitMainCondition { latest.get().pendingBackupPreview == null && !File(context.cacheDir, "backup_preview/preview_$tokenB.json").exists() }

            // Re-inspect fileB and confirm tokenB -> restores SecondPayloadUser
            vm.inspectBackupFromUri(Uri.fromFile(fileB))
            awaitMainCondition { latest.get().pendingBackupPreview != null }
            vm.confirmRestoreBackup(latest.get().pendingBackupPreview!!.previewToken)
            awaitMainCondition { !latest.get().isRestoringBackup && prefsRepo.getPreferencesOnce().userName == "SecondPayloadUser" }
            assertEquals("Second Payload Goal", repo.allGoals.first().first().title)

            fileA.delete()
            fileB.delete()
        } finally {
            collectorScope.cancel()
        }
    }

    @Test
    fun largeDatasetBackupRoundTripAndAnalyticsPerformanceSmokeTest() = runBlocking<Unit> {
        val goals = (1..250).map { i ->
            GoalEntity(id = i.toLong(), title = "Goal $i", category = "Career", targetYear = 2027, dueDateIso = "2027-12-31")
        }
        val tasks = (1..600).map { i ->
            DailyTaskEntity(id = i.toLong(), title = "Task $i", dateIso = "2027-06-${"%02d".format((i % 28) + 1)}")
        }
        val journals = (1..800).map { i ->
            JournalEntryEntity(id = i.toLong(), dateIso = "2027-05-${"%02d".format((i % 28) + 1)}", mood = "Focused", promptText = "P", content = "Entry $i", gratitudeNote = "G")
        }
        val largeBundle = YearOsBackupBundle(
            formatVersion = 2,
            exportedAtMillis = 1_700_000_000_000L,
            preferences = prefsRepo.getPreferencesOnce().copy(userName = "ScaleUser"),
            goals = goals,
            milestones = emptyList(),
            habits = emptyList(),
            habitLogs = emptyList(),
            dailyTasks = tasks,
            taskLogs = emptyList(),
            focusSessions = emptyList(),
            journalEntries = journals,
            visionItems = emptyList(),
            lifeBalanceEntries = emptyList(),
            futureCapsules = emptyList(),
            quarterlyResets = emptyList(),
            dayNotes = emptyList(),
        )
        val startMs = System.currentTimeMillis()
        repo.restoreFromBackup(largeBundle)
        val exported = repo.exportBackupBundle(recordTimestamp = false)
        val summary = AnalyticsEngine.calculateInsights(
            isMonthly = true,
            todayIso = "2027-07-01",
            habits = exported.habits,
            habitLogs = exported.habitLogs,
            focusSessions = exported.focusSessions,
            goals = exported.goals,
            milestones = exported.milestones,
            journalEntries = exported.journalEntries,
            dayNotes = exported.dayNotes,
        )
        val elapsedMs = System.currentTimeMillis() - startMs
        assertEquals(250, exported.goals.size)
        assertEquals(600, exported.dailyTasks.size)
        assertEquals(800, exported.journalEntries.size)
        assertEquals(250, summary.activeGoalsCount)
        assertTrue("Large dataset round-trip took too long: ${elapsedMs}ms", elapsedMs < 15_000L)
        assertNotNull(BackupRecoveryCoordinator.PHASE_PREFS_COMMITTED)
        assertNull(db.dao().getGoalOnce(999_999L))
    }

    private suspend fun awaitMainCondition(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            delay(15)
        }
        if (!predicate()) {
            ShadowLooper.idleMainLooper()
        }
    }
}
