/*
 * Copyright 2022-2026 Leonard Lemke
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package de.lemke.sudoku.ui

import android.app.ActivityManager
import android.app.ActivityManager.AppTask
import android.app.ActivityManager.RecentTaskInfo
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.reflect.DeviceInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.games.PlayGamesSdk
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.PausableDispatcher
import de.lemke.commonutils.RecordingDocumentsProvider
import de.lemke.commonutils.WhileResumed
import de.lemke.commonutils.awaitMainLooperUntil
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.read
import de.lemke.commonutils.returnFromLaunchedScreen
import de.lemke.commonutils.shouldBePlainStartTo
import de.lemke.commonutils.shouldBePopOverTo
import de.lemke.commonutils.ui.activity.CommonUtilsAboutActivity
import de.lemke.commonutils.ui.activity.CommonUtilsAboutMeActivity
import de.lemke.commonutils.ui.utils.singleLaunchActivity
import de.lemke.commonutils.ui.utils.tappedFile
import de.lemke.sudoku.R
import de.lemke.sudoku.TestDispatchers
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.codec.SudokuFileCodec
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.learn.StrategiesActivity
import dev.oneuiproject.oneui.dialog.ProgressDialog
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.time.ZoneId
import java.util.concurrent.Executors
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import leakcanary.AppWatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenuItem
import org.robolectric.shadows.ShadowActivity.IntentForResult
import org.robolectric.shadows.ShadowAppTask
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

@OptIn(ExperimentalCoroutinesApi::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class MainActivityMenuTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    private val workerThreads = Executors.newCachedThreadPool().asCoroutineDispatcher()
    private val pausableIoDispatcher = PausableDispatcher(workerThreads, WhileResumed.RunInPlace)

    @Inject
    lateinit var testDispatchers: TestDispatchers

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var userSettings: UserSettings

    @Before
    fun setup() {
        hiltRule.inject()
        testDispatchers.io.redirectTo(pausableIoDispatcher)
        settings.bypassOobe()
        // Robolectric skips the Play Games SDK's auto-init ContentProvider under HiltTestApplication.
        PlayGamesSdk.initialize(ApplicationProvider.getApplicationContext())
    }

    @After
    fun resetDispatchers() {
        testDispatchers.reset()
        workerThreads.close()
    }

    @After
    fun unmockDeviceInfo() {
        unmockkStatic(DeviceInfo::class)
    }

    private fun launch(
        intent: Intent? = null,
        block: (MainActivity) -> Unit,
    ) {
        val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
        val launchIntent = intent ?: Intent(context, MainActivity::class.java)
        ActivityScenario.launch<MainActivity>(launchIntent).use { scenario ->
            idleMainLooper()
            scenario.onActivity { activity -> block(activity) }
        }
    }

    // region launch

    @Test
    @Config(application = HiltTestApplication::class, sdk = [33])
    fun `onCreate skips the activity transition override below UPSIDE_DOWN_CAKE`() =
        launch { activity -> activity.isFinishing.shouldBeFalse() }

    // endregion

    // region menu entries

    @Test
    fun `about_app_dest opens the about activity`() =
        launch { activity ->
            activity.tapEntry(R.id.about_app_dest)
            val started = shadowOf(activity).nextStartedActivity
            started.shouldNotBeNull()
            started.component?.className shouldBe CommonUtilsAboutActivity::class.java.name
        }

    @Test
    fun `about_me_dest opens the about-me activity`() =
        launch { activity ->
            activity.tapEntry(R.id.about_me_dest)
            val started = shadowOf(activity).nextStartedActivity
            started.shouldNotBeNull()
            started.component?.className shouldBe CommonUtilsAboutMeActivity::class.java.name
        }

    @Test
    fun `settings_dest opens the settings activity`() =
        launch { activity ->
            activity.tapEntry(R.id.settings_dest)
            val started = shadowOf(activity).nextStartedActivity
            started.shouldNotBeNull()
            started.component?.className shouldBe SettingsActivity::class.java.name
        }

    @Test
    fun `strategies_dest opens the strategies activity`() =
        launch { activity ->
            activity.tapEntry(R.id.strategies_dest)
            val started = shadowOf(activity).nextStartedActivity
            started.shouldNotBeNull()
            started.component?.className shouldBe StrategiesActivity::class.java.name
        }

    private fun openEntry(
        itemId: Int,
        isOneUi: Boolean,
    ): IntentForResult {
        mockkStatic(DeviceInfo::class)
        every { DeviceInfo.isOneUI() } returns isOneUi
        var started: IntentForResult? = null
        launch { activity ->
            activity.tapEntry(itemId)
            started = shadowOf(activity).nextStartedActivityForResult
        }
        return started.shouldNotBeNull()
    }

    private fun IntentForResult.shouldBePopOver(cls: Class<*>) = intent.shouldBePopOverTo(cls, options)

    private fun IntentForResult.shouldBePlainStart(cls: Class<*>) = intent.shouldBePlainStartTo(cls, options)

    @Test
    @Config(qualifiers = "sw600dp")
    fun `about_app_dest pops over on a One UI tablet`() {
        openEntry(R.id.about_app_dest, isOneUi = true).shouldBePopOver(CommonUtilsAboutActivity::class.java)
    }

    @Test
    @Config(qualifiers = "sw600dp")
    fun `about_me_dest pops over on a One UI tablet`() {
        openEntry(R.id.about_me_dest, isOneUi = true).shouldBePopOver(CommonUtilsAboutMeActivity::class.java)
    }

    @Test
    @Config(qualifiers = "sw600dp")
    fun `settings_dest pops over on a One UI tablet`() {
        openEntry(R.id.settings_dest, isOneUi = true).shouldBePopOver(SettingsActivity::class.java)
    }

    @Test
    @Config(qualifiers = "sw600dp")
    fun `strategies_dest pops over on a One UI tablet`() {
        openEntry(R.id.strategies_dest, isOneUi = true).shouldBePopOver(StrategiesActivity::class.java)
    }

    @Test
    @Config(qualifiers = "sw600dp")
    fun `settings_dest starts plainly on a non-One UI tablet`() {
        openEntry(R.id.settings_dest, isOneUi = false).shouldBePlainStart(SettingsActivity::class.java)
    }

    @Test
    @Config(qualifiers = "sw599dp")
    fun `about_app_dest starts plainly on a One UI phone`() {
        openEntry(R.id.about_app_dest, isOneUi = true).shouldBePlainStart(CommonUtilsAboutActivity::class.java)
    }

    @Test
    @Config(qualifiers = "sw599dp")
    fun `about_me_dest starts plainly on a One UI phone`() {
        openEntry(R.id.about_me_dest, isOneUi = true).shouldBePlainStart(CommonUtilsAboutMeActivity::class.java)
    }

    @Test
    @Config(qualifiers = "sw599dp")
    fun `settings_dest starts plainly on a One UI phone`() {
        openEntry(R.id.settings_dest, isOneUi = true).shouldBePlainStart(SettingsActivity::class.java)
    }

    @Test
    @Config(qualifiers = "sw600dp")
    fun `tapping settings_dest twice on a One UI tablet pops over once`() {
        mockkStatic(DeviceInfo::class)
        every { DeviceInfo.isOneUI() } returns true
        launch { activity ->
            activity.tapEntry(R.id.settings_dest, times = 2)
            val first = shadowOf(activity).nextStartedActivityForResult.shouldNotBeNull()
            first.shouldBePopOver(SettingsActivity::class.java)
            shadowOf(activity).nextStartedActivityForResult shouldBe null
        }
    }

    @Test
    fun `tapping settings_dest twice opens one settings activity`() =
        launch { activity ->
            activity.tapEntry(R.id.settings_dest, times = 2)
            shadowOf(activity).nextStartedActivity?.component?.className shouldBe SettingsActivity::class.java.name
            shadowOf(activity).nextStartedActivity shouldBe null
        }

    @Test
    fun `leaks_dest opens the memory leak screen`() {
        // Robolectric skips LeakCanary's auto-install ContentProvider under HiltTestApplication.
        if (!AppWatcher.isInstalled) AppWatcher.manualInstall(ApplicationProvider.getApplicationContext<HiltTestApplication>())
        launch { activity ->
            activity.tapEntry(R.id.leaks_dest)
            shadowOf(activity).nextStartedActivity?.component?.className shouldBe "leakcanary.internal.activity.LeakActivity"
        }
    }

    @Test
    fun `an unrecognized navigation item is ignored`() =
        launch { activity ->
            activity.onNavigationItemSelected(RoboMenuItem(-54321)).shouldBeFalse()
            shadowOf(activity).nextStartedActivity shouldBe null
        }

    // endregion

    // region opened file import

    private val provider by lazy { RecordingDocumentsProvider.create(ApplicationProvider.getApplicationContext()) }

    private fun tappedFileIntent(file: Uri = provider.uri): Intent =
        Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setDataAndType(file, "application/octet-stream")

    private fun sharedFileIntent(): Intent =
        Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("application/octet-stream")
            .putExtra(Intent.EXTRA_STREAM, provider.uri)

    private fun addOtherTask(): AppTask = addTask(taskId = 7)

    /** The only task of the app; Robolectric answers 0 for the task id of an activity. */
    @Suppress("DEPRECATION")
    private fun addTask(taskId: Int): AppTask {
        val task = ShadowAppTask.newInstance()
        shadowOf(task).setTaskInfo(RecentTaskInfo().apply { id = taskId })
        val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
        shadowOf(context.getSystemService(ActivityManager::class.java)).setAppTasks(listOf(task))
        return task
    }

    private fun serveSudoku(): Sudoku {
        val sudoku = testSudoku(size = SudokuSize.FOUR, difficulty = Difficulty.VERY_EASY, completed = true)
        provider.file.writeBytes(SudokuFileCodec.encode(sudoku, ZoneId.systemDefault()))
        return sudoku
    }

    private fun serveBackupStart() = provider.file.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))

    private fun serveForeignFile() = provider.file.writeBytes("JPEG".encodeToByteArray())

    /** Runs without a scenario, which refuses `onActivity` once the activity finishes. */
    private fun openFile(
        intent: Intent,
        isTaskRoot: Boolean = true,
        block: (MainActivity) -> Unit,
    ) {
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent)
        shadowOf(controller.get()).setIsTaskRoot(isTaskRoot)
        controller.setup()
        try {
            idleMainLooper()
            block(controller.get())
        } finally {
            controller.destroy()
        }
    }

    /** The screen on top of the new task; the shadow hands out the last start first. */
    private fun MainActivity.startedAboveMain(): Intent {
        val target = shadowOf(this).nextStartedActivity.shouldNotBeNull()
        val main = shadowOf(this).nextStartedActivity.shouldNotBeNull()
        main.component?.className shouldBe MainActivity::class.java.name
        shadowOf(this).nextStartedActivity shouldBe null
        return target
    }

    private fun Intent.shouldOpen(sudoku: Sudoku) {
        component?.className shouldBe SudokuActivity::class.java.name
        getStringExtra(KEY_SUDOKU_ID) shouldBe sudoku.info.id.value
    }

    private fun shouldShowOnce(text: String) {
        ShadowToast.getTextOfLatestToast() shouldBe text
        ShadowToast.shownToastCount() shouldBe 1
    }

    private fun ActivityScenario<MainActivity>.awaitImportFinished() =
        awaitMainLooperUntil { read { it.importedSudoku != ImportedSudoku.Importing } }

    @Test
    fun `a tapped sudoku file opens the imported sudoku above the main screen in a new task`() {
        val sudoku = serveSudoku()
        openFile(tappedFileIntent()) { activity ->
            activity.startedAboveMain().shouldOpen(sudoku)
            activity.isFinishing.shouldBeTrue()
        }
    }

    @Test
    fun `a tapped backup opens the settings with that file above the main screen in a new task`() {
        serveBackupStart()
        openFile(tappedFileIntent()) { activity ->
            val target = activity.startedAboveMain()
            target.component?.className shouldBe SettingsActivity::class.java.name
            target.tappedFile shouldBe provider.uri
        }
    }

    @Test
    fun `a shared backup closes the other tasks and opens the settings with that file`() {
        serveBackupStart()
        val otherTask = addOtherTask()
        openFile(sharedFileIntent()) { activity ->
            val target = activity.startedAboveMain()
            target.component?.className shouldBe SettingsActivity::class.java.name
            target.tappedFile shouldBe provider.uri
            shadowOf(otherTask).isFinishedAndRemoved.shouldBeTrue()
        }
    }

    @Test
    fun `a file tapped above an open game closes that game's task`() {
        val sudoku = serveSudoku()
        val ownTask = addTask(taskId = 0)
        openFile(tappedFileIntent(), isTaskRoot = false) { activity ->
            activity.startedAboveMain().shouldOpen(sudoku)
            shadowOf(ownTask).isFinishedAndRemoved.shouldBeTrue()
        }
    }

    @Test
    fun `a file tapped above an open game whose task closed meanwhile closes the main screen`() {
        val sudoku = serveSudoku()
        val goneTask =
            mockk<AppTask> {
                every { taskInfo } returns RecentTaskInfo().apply { id = 0 }
                every { finishAndRemoveTask() } throws IllegalArgumentException("Unable to find task ID 0")
            }
        val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
        shadowOf(context.getSystemService(ActivityManager::class.java)).setAppTasks(listOf(goneTask))

        openFile(tappedFileIntent(), isTaskRoot = false) { activity ->
            activity.startedAboveMain().shouldOpen(sudoku)
            activity.isFinishing.shouldBeTrue()
        }
    }

    @Test
    fun `a file tapped in another app's task closes only the main screen there`() {
        val sudoku = serveSudoku()
        openFile(tappedFileIntent(), isTaskRoot = false) { activity ->
            activity.startedAboveMain().shouldOpen(sudoku)
            activity.isFinishing.shouldBeTrue()
        }
    }

    @Test
    fun `the other tasks close before the import screen starts`() {
        serveBackupStart()
        val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
        val startedWhenClosing = mutableListOf<Intent?>()
        val otherTask =
            mockk<AppTask> {
                every { taskInfo } returns null
                every { finishAndRemoveTask() } answers { startedWhenClosing += shadowOf(context).peekNextStartedActivity() }
            }
        shadowOf(context.getSystemService(ActivityManager::class.java)).setAppTasks(listOf(otherTask))

        openFile(sharedFileIntent()) { activity ->
            startedWhenClosing shouldBe listOf(null)
            activity.startedAboveMain().component?.className shouldBe SettingsActivity::class.java.name
        }
    }

    @Test
    fun `a shared sudoku file opens the imported sudoku above the main screen`() {
        val sudoku = serveSudoku()
        openFile(sharedFileIntent()) { activity -> activity.startedAboveMain().shouldOpen(sudoku) }
    }

    @Test
    fun `a foreign file shared into a task of its own shows the toast, closes that task and keeps the others`() {
        serveForeignFile()
        val otherTask = addOtherTask()
        openFile(sharedFileIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)) { activity ->
            shouldShowOnce("This file is not a Sudoku.")
            shadowOf(activity).nextStartedActivity shouldBe null
            activity.isFinishing.shouldBeTrue()
            shadowOf(otherTask).isFinishedAndRemoved.shouldBeFalse()
        }
    }

    @Test
    fun `a foreign file shared without a task of its own keeps the main screen`() {
        serveForeignFile()
        openFile(sharedFileIntent()) { activity ->
            shouldShowOnce("This file is not a Sudoku.")
            activity.isFinishing.shouldBeFalse()
        }
    }

    @Test
    fun `an unreadable tapped file shows the import-failed toast and starts nothing`() =
        openFile(tappedFileIntent(Uri.parse("content://de.lemke.sudoku.nonexistent.provider/import"))) { activity ->
            shouldShowOnce("Failed to import Sudoku")
            shadowOf(activity).nextStartedActivity shouldBe null
        }

    @Test
    fun `a foreign file tapped above another screen shows the toast and closes the main screen again`() {
        serveForeignFile()
        openFile(tappedFileIntent(), isTaskRoot = false) { activity ->
            shouldShowOnce("This file is not a Sudoku.")
            shadowOf(activity).nextStartedActivity shouldBe null
            activity.isFinishing.shouldBeTrue()
        }
    }

    @Test
    fun `a foreign file that opened the app keeps the main screen and is reported once`() {
        serveForeignFile()
        ActivityScenario.launch<MainActivity>(tappedFileIntent()).use { scenario ->
            idleMainLooper()
            shouldShowOnce("This file is not a Sudoku.")
            scenario.onActivity { activity -> activity.isFinishing.shouldBeFalse() }

            scenario.recreate()
            idleMainLooper()

            shouldShowOnce("This file is not a Sudoku.")
            scenario.onActivity { activity -> shadowOf(activity).nextStartedActivity shouldBe null }
        }
    }

    @Test
    fun `a file address is ignored`() {
        serveSudoku()
        openFile(tappedFileIntent(Uri.fromFile(provider.file))) { activity ->
            shadowOf(activity).nextStartedActivity shouldBe null
            ShadowToast.shownToastCount() shouldBe 0
        }
    }

    @Test
    fun `a relaunch from recents does not import the opened file again`() {
        serveSudoku()
        openFile(tappedFileIntent().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)) { activity ->
            shadowOf(activity).nextStartedActivity shouldBe null
            ShadowToast.shownToastCount() shouldBe 0
        }
    }

    @Test
    fun `an import result while paused opens the sudoku on resume`() {
        val sudoku = serveSudoku()
        pausableIoDispatcher.pause()
        ActivityScenario.launch<MainActivity>(tappedFileIntent()).use { scenario ->
            lateinit var activity: MainActivity
            scenario.onActivity {
                activity = it
                it.singleLaunchActivity(Intent(it, SettingsActivity::class.java))
            }
            pausableIoDispatcher.resume()
            scenario.awaitImportFinished()
            shadowOf(activity).nextStartedActivity?.component?.className shouldBe SettingsActivity::class.java.name
            shadowOf(activity).nextStartedActivity shouldBe null
            activity.importedSudoku shouldBe ImportedSudoku.Imported(sudoku.info.id)

            scenario.returnFromLaunchedScreen()
            idleMainLooper()

            activity.startedAboveMain().shouldOpen(sudoku)
        }
    }

    @Test
    fun `leaving and returning to the app during an import keeps one progress dialog and dismisses it when the import ends`() {
        val sudoku = serveSudoku()
        pausableIoDispatcher.pause()
        ActivityScenario.launch<MainActivity>(tappedFileIntent()).use { scenario ->
            idleMainLooper()
            lateinit var activity: MainActivity
            scenario.onActivity { activity = it }
            activity.importedSudoku shouldBe ImportedSudoku.Importing

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()
            pausableIoDispatcher.resume()
            awaitMainLooperUntil { activity.importedSudoku != ImportedSudoku.Importing }
            idleMainLooper()

            val progressDialogs = ShadowDialog.getShownDialogs().filterIsInstance<ProgressDialog>()
            progressDialogs.size shouldBe 1
            progressDialogs.single().isShowing.shouldBeFalse()
            activity.startedAboveMain().shouldOpen(sudoku)
        }
    }

    // endregion
}

private val MainActivity.importedSudoku: ImportedSudoku
    get() = ViewModelProvider(this)[MainViewModel::class.java].importedSudoku.value
