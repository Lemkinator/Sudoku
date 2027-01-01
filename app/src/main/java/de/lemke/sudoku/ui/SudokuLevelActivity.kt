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

import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import dagger.hilt.android.AndroidEntryPoint
import de.lemke.sudoku.databinding.ActivitySudokuLevelBinding
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.ui.fragments.SudokuLevelTab
import de.lemke.sudoku.ui.utils.takeFocusAsWhole
import dev.oneuiproject.oneui.app.AbsFloatingScrollActivity
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.utils.TabPagerMediator

@AndroidEntryPoint
class SudokuLevelActivity : AbsFloatingScrollActivity() {
    private lateinit var binding: ActivitySudokuLevelBinding
    private val viewModel: SudokuLevelViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySudokuLevelBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.viewPagerLevel.adapter = ViewPager2AdapterTabLevelSubtabs(this)
        binding.viewPagerLevel.offscreenPageLimit = 2
        binding.viewPagerLevel.setCurrentItem(viewModel.levelSize.ordinal, false)
        val tabPagerMediator =
            TabPagerMediator(this, binding.fragmentLevelSubTabs, binding.viewPagerLevel) { tab, position ->
                tab.text = SudokuSize.entries[position].getLocalString(resources)
                tab.view.takeFocusAsWhole()
            }
        tabPagerMediator.synchronizeAppBar(binding.root, supportFragmentManager, viewModel.savedStateHandle)
        tabPagerMediator.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    viewModel.levelSize = SudokuSize.entries[position]
                }
            },
        )
    }

    override fun getLayout(): ToolbarLayout = binding.root

    /** Null, because each page of the pager binds its own list. */
    override fun getScrollingView(): SeslScrollable? = null
}

class ViewPager2AdapterTabLevelSubtabs(activity: AppCompatActivity) : FragmentStateAdapter(activity) {
    override fun getItemCount(): Int = SudokuSize.entries.size

    override fun createFragment(position: Int): Fragment = SudokuLevelTab.newInstance(SudokuSize.entries[position])
}
