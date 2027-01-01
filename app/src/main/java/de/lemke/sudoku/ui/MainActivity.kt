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

import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_MULTIPLE_TASK
import android.content.Intent.FLAG_ACTIVITY_NEW_DOCUMENT
import android.os.Bundle
import android.os.SystemClock
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.viewModels
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.annotation.VisibleForTesting.Companion.PRIVATE
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentTransaction
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Lifecycle.State.RESUMED
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayout.OnTabSelectedListener
import dagger.hilt.android.AndroidEntryPoint
import de.lemke.commonutils.ui.activity.CommonUtilsAboutActivity
import de.lemke.commonutils.ui.activity.CommonUtilsAboutMeActivity
import de.lemke.commonutils.ui.utils.collectState
import de.lemke.commonutils.ui.utils.onAppUpdateAvailable
import de.lemke.commonutils.ui.utils.onSingleLaunchItemSelected
import de.lemke.commonutils.ui.utils.onboardIfNeeded
import de.lemke.commonutils.ui.utils.popOverOrStartActivity
import de.lemke.commonutils.ui.utils.putTappedFile
import de.lemke.commonutils.ui.utils.registerForSingleLaunchResult
import de.lemke.commonutils.ui.utils.setupAdaptiveNavigation
import de.lemke.commonutils.ui.utils.setupHeaderAndNavRail
import de.lemke.commonutils.ui.utils.showOnce
import de.lemke.commonutils.ui.utils.singleLaunch
import de.lemke.commonutils.ui.utils.singleLaunchActivities
import de.lemke.commonutils.ui.utils.singleLaunchSuspending
import de.lemke.commonutils.ui.utils.tappedFile
import de.lemke.commonutils.ui.utils.toast
import de.lemke.sudoku.BuildConfig
import de.lemke.sudoku.R
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.databinding.ActivityMainBinding
import de.lemke.sudoku.openLeakCanary
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.fragments.ScrollingTab
import de.lemke.sudoku.ui.fragments.ScrollingTabHost
import de.lemke.sudoku.ui.fragments.TabHistory
import de.lemke.sudoku.ui.fragments.TabStatistics
import de.lemke.sudoku.ui.fragments.TabSudoku
import de.lemke.sudoku.ui.learn.StrategiesActivity
import de.lemke.sudoku.ui.utils.GamesSignIn
import de.lemke.sudoku.ui.utils.PlayGamesIntentProvider
import de.lemke.sudoku.ui.utils.PlayGamesScreen
import de.lemke.sudoku.ui.utils.PlayGamesScreenLaunch
import de.lemke.sudoku.ui.utils.PlayGamesSyncer
import de.lemke.sudoku.ui.utils.finishAndRemove
import de.lemke.sudoku.ui.utils.finishOtherTasks
import de.lemke.sudoku.ui.utils.ownTask
import de.lemke.sudoku.ui.utils.preparePlayGamesScreen
import de.lemke.sudoku.ui.utils.stackAboveMain
import dev.oneuiproject.oneui.app.AbsFloatingScrollActivity
import dev.oneuiproject.oneui.dialog.ProgressDialog
import dev.oneuiproject.oneui.dialog.ProgressDialog.ProgressStyle.CIRCLE
import dev.oneuiproject.oneui.layout.Badge
import dev.oneuiproject.oneui.layout.ToolbarLayout
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.launch
import dev.oneuiproject.oneui.design.R as designR

@AndroidEntryPoint
class MainActivity :
    AbsFloatingScrollActivity(),
    ScrollingTabHost {
    internal lateinit var binding: ActivityMainBinding
    private val fragments: Map<MainTab, Fragment> by lazy {
        MainTab.entries.associateWith { tab -> supportFragmentManager.findFragmentByTag(tab.name) ?: tab.create() }
    }
    private var selectedTab = MainTab.SUDOKU
    private var importProgressDialog: ProgressDialog? = null
    private val playGamesActivityResultLauncher: ActivityResultLauncher<Intent> = registerForSingleLaunchResult(StartActivityForResult()) {}
    private val viewModel: MainViewModel by viewModels()

    @Inject
    lateinit var userSettings: UserSettings

    @Inject
    lateinit var clock: Clock

    @Inject
    lateinit var gamesSignIn: GamesSignIn

    @Inject
    lateinit var playGamesIntentProvider: PlayGamesIntentProvider

    @Inject
    lateinit var playGamesSyncer: PlayGamesSyncer

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        onboardIfNeeded(
            BuildConfig.VERSION_CODE,
            BuildConfig.VERSION_NAME,
            userSettings,
            allowSkip = BuildConfig.FIRST_RUN_SKIPPABLE,
        ) ?: return
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        openMain(MainTab.valueOf(savedInstanceState?.getString(KEY_SELECTED_TAB) ?: MainTab.SUDOKU.name))
    }

    override fun onStart() {
        super.onStart()
        // The tabs have no view before the first start.
        rebindFloatingScrollView()
    }

    override fun getLayout(): ToolbarLayout = binding.drawerLayout

    override fun getScrollingView(): SeslScrollable? = (fragments.getValue(selectedTab) as ScrollingTab).scrollingView

    override fun autoApplyBottomPadding(): Boolean = true

    override fun onScrollingViewChanged() = rebindFloatingScrollView()

    override fun showTabBar(show: Boolean) {
        binding.bottomTab.isVisible = show && !binding.drawerLayout.isLargeScreenMode
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SELECTED_TAB, selectedTab.name)
    }

    override fun onDestroy() {
        super.onDestroy()
        dismissImportProgress()
    }

    private fun openMain(tab: MainTab) {
        initTabs()
        initNavigation()
        initFragments()
        binding.homeBackground.clock = clock
        showTab(tab)
        intent.tappedFile?.let(viewModel::onFileOpened)
        collectState(viewModel.importedSudoku) { renderImportProgress(it) }
        collectState(viewModel.importedSudoku, minActiveState = RESUMED) { if (it is ImportedSudoku.Result) onImportedSudokuResult(it) }
        lifecycleScope.launch {
            viewModel.onScreenReady()?.let { playGamesSyncer(this@MainActivity, it) }
        }
    }

    private fun renderImportProgress(importedSudoku: ImportedSudoku) {
        when (importedSudoku) {
            ImportedSudoku.Importing -> showImportProgress()
            ImportedSudoku.Idle, is ImportedSudoku.Result -> dismissImportProgress()
        }
    }

    private fun showImportProgress() {
        if (importProgressDialog != null) return
        importProgressDialog =
            ProgressDialog(this).apply {
                setProgressStyle(CIRCLE)
                setCancelable(false)
                showOnce(IMPORT_PROGRESS_DIALOG_TAG)
            }
    }

    private fun dismissImportProgress() {
        importProgressDialog?.dismiss()
        importProgressDialog = null
    }

    private fun onImportedSudokuResult(result: ImportedSudoku.Result) {
        val handled =
            when (result) {
                is ImportedSudoku.Imported -> {
                    openAboveMain(Intent(this, SudokuActivity::class.java).putExtra(KEY_SUDOKU_ID, result.sudokuId.value))
                }

                is ImportedSudoku.Backup -> {
                    openAboveMain(Intent(this, SettingsActivity::class.java).putTappedFile(this, result.file))
                }

                ImportedSudoku.NotASudoku -> {
                    reportUnopenedFile(R.string.error_not_a_sudoku)
                    true
                }

                ImportedSudoku.Failed -> {
                    reportUnopenedFile(R.string.error_import_failed)
                    true
                }
            }
        if (handled) viewModel.onImportedSudokuHandled(result)
    }

    private fun reportUnopenedFile(
        @StringRes message: Int,
    ) {
        toast(message)
        if (!isTaskRoot || intent.flags and FLAG_ACTIVITY_NEW_DOCUMENT != 0) finish()
    }

    /** Opens [target] in a new task: a game screen that stays open would save its old state over the imported data. */
    private fun openAboveMain(target: Intent): Boolean {
        // Before the start, which can land in one of the other tasks.
        finishOtherTasks()
        val ownTask = ownTask()
        val intents = stackAboveMain(target).intents
        // A reused task keeps the intent it was created with, here the shared file, and the app icon would stack a second MainActivity.
        intents.first().addFlags(FLAG_ACTIVITY_MULTIPLE_TASK)
        return singleLaunchActivities(intents).also { if (it) ownTask?.finishAndRemove() ?: finish() }
    }

    /** A tablet has the pages and the entries in its drawer, a phone has them in the tab bar. */
    private fun initNavigation() {
        binding.navigationView.onSingleLaunchItemSelected(::onNavigationItemSelected)
        binding.drawerLayout.setTitle(getString(R.string.app_name))
        binding.drawerLayout.setupHeaderAndNavRail(getString(R.string.about_app))
        binding.bottomTab.isVisible = !binding.drawerLayout.setupAdaptiveNavigation(binding.navigationView)
    }

    @VisibleForTesting(otherwise = PRIVATE)
    internal fun onNavigationItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.strategies_dest -> popOverOrStartActivity<StrategiesActivity>()
            R.id.achievements_dest -> openPlayGamesScreen(PlayGamesScreen.ACHIEVEMENTS)
            R.id.leaderboards_dest -> openPlayGamesScreen(PlayGamesScreen.LEADERBOARDS)
            R.id.about_app_dest -> popOverOrStartActivity<CommonUtilsAboutActivity>()
            R.id.about_me_dest -> popOverOrStartActivity<CommonUtilsAboutMeActivity>()
            R.id.settings_dest -> popOverOrStartActivity<SettingsActivity>()
            R.id.leaks_dest -> openLeakCanary()
            else -> selectTab(MainTab.of(item) ?: return false)
        }
        return true
    }

    private fun openPlayGamesScreen(screen: PlayGamesScreen) {
        singleLaunchSuspending(
            work = { preparePlayGamesScreen(gamesSignIn, playGamesIntentProvider, screen) },
            then = { launch ->
                when (launch) {
                    is PlayGamesScreenLaunch.Ready -> {
                        playGamesActivityResultLauncher.launch(launch.intent)
                    }

                    PlayGamesScreenLaunch.SignInFailed -> {
                        toast(R.string.error_sign_in_failed)
                    }

                    PlayGamesScreenLaunch.Unavailable -> {
                        Unit
                    }
                }
            },
        )
    }

    private fun initTabs() {
        binding.bottomTab.setOverflowTabLabel(getString(R.string.more))
        onAppUpdateAvailable { binding.bottomTab.setItemBadge(R.id.about_app_dest, Badge.DOT) }
        binding.bottomTab.setOnMenuItemClickListener { item ->
            // The tab bar has selected a tapped page already, so the page never waits for the launch latch.
            val tab = MainTab.of(item)
            if (tab == null) singleLaunch { onNavigationItemSelected(item) } else selectTab(tab)
            true
        }
        binding.bottomTab.addOnTabSelectedListener(
            object : OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) {
                    if (tab.id == designR.id.bottom_tab_menu_show_grid_dialog) openMore(tab.view)
                }

                override fun onTabUnselected(tab: TabLayout.Tab) { /* no-op */ }

                override fun onTabReselected(tab: TabLayout.Tab) {
                    // BottomTabLayout builds its tabs anew for each menu change and selects the current one again.
                    if (tab.view.isLaidOut) onSecondTap()
                }
            },
        )
    }

    /** Only a touch opens the entries behind More. A click, which TalkBack and a keyboard send, selects the tab instead. */
    private fun openMore(more: View) {
        binding.bottomTab.post {
            binding.bottomTab.setSelectedItem(selectedTab.menuId)
            val now = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val touch = MotionEvent.obtain(now, now, action, 0f, 0f, 0)
                more.dispatchTouchEvent(touch)
                touch.recycle()
            }
        }
    }

    private fun onSecondTap() {
        val toolbarLayout = binding.drawerLayout
        val historyList = findViewById<RecyclerView>(R.id.sudokuHistoryList)
        val statisticsPage = findViewById<NestedScrollView>(R.id.statisticsPage)
        when {
            selectedTab == MainTab.HISTORY && historyList.canScrollVertically(-1) -> {
                historyList.smoothScrollToPosition(0)
            }

            selectedTab == MainTab.STATISTICS && !toolbarLayout.isExpanded && statisticsPage.canScrollVertically(-1) -> {
                statisticsPage.smoothScrollTo(0, 0)
            }

            else -> {
                toolbarLayout.setExpanded(!toolbarLayout.isExpanded, true)
            }
        }
    }

    private fun initFragments() {
        val transaction: FragmentTransaction = supportFragmentManager.beginTransaction()
        fragments.forEach { (tab, fragment) ->
            if (!fragment.isAdded) transaction.add(R.id.fragmentContainer, fragment, tab.name)
        }
        transaction.commitNowAllowingStateLoss()
    }

    internal fun selectTab(tab: MainTab) {
        if (tab == selectedTab) return
        showTab(tab)
        showBars()
    }

    private fun showTab(tab: MainTab) {
        selectedTab = tab
        val transaction: FragmentTransaction = supportFragmentManager.beginTransaction()
        fragments.forEach { (owner, fragment) -> if (owner == tab) transaction.show(fragment) else transaction.hide(fragment) }
        // A hidden tab stays resumed, so its statistics would be calculated on every game write.
        val statisticsState = if (tab == MainTab.STATISTICS) Lifecycle.State.RESUMED else Lifecycle.State.STARTED
        transaction.setMaxLifecycle(fragments.getValue(MainTab.STATISTICS), statisticsState).commitNowAllowingStateLoss()
        binding.homeBackground.isVisible = tab == MainTab.SUDOKU
        binding.bottomTab.setSelectedItem(tab.menuId)
        val pages = MainTab.entries.map { binding.navigationView.findMenuItem(it.menuId) }.filterNotNull()
        pages.forEach { it.isChecked = it.itemId == tab.menuId }
        rebindFloatingScrollView()
    }

    /** Scrolling hides the app bar and the tab bar, and the new page has not scrolled. */
    private fun showBars() {
        val toolbarLayout = binding.drawerLayout
        toolbarLayout.setExpanded(toolbarLayout.isExpanded, animate = false)
        toolbarLayout.floatingBottomLayout.setLayoutVisibility(show = true, animation = false, force = true)
    }

    companion object {
        private const val IMPORT_PROGRESS_DIALOG_TAG = "importProgress"
        private const val KEY_SELECTED_TAB = "selectedTab"
    }
}

/** A page of [MainActivity], in tab order; its name is the tag of its fragment, also of a restored one. */
internal enum class MainTab(
    @param:IdRes val menuId: Int,
    val create: () -> Fragment,
) {
    SUDOKU(R.id.sudoku_dest, ::TabSudoku),
    HISTORY(R.id.history_dest, ::TabHistory),
    STATISTICS(R.id.statistics_dest, ::TabStatistics),
    ;

    companion object {
        /** The page behind the menu [item], or null for an entry that opens another screen. */
        fun of(item: MenuItem): MainTab? = entries.find { it.menuId == item.itemId }
    }
}
