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
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.fragment.app.FragmentActivity
import com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
import com.google.android.material.bottomsheet.BottomSheetDialog
import de.lemke.commonutils.ui.utils.showOnce
import de.lemke.sudoku.databinding.WidgetInfoBottomsheetBinding
import dev.oneuiproject.oneui.app.SemBottomSheetDialogFragment

class InfoBottomSheet : SemBottomSheetDialogFragment() {
    private lateinit var binding: WidgetInfoBottomsheetBinding

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = WidgetInfoBottomsheetBinding.inflate(inflater, container, false).also { binding = it }.root

    override fun onCreateDialog(savedInstanceState: Bundle?): BottomSheetDialog =
        (super.onCreateDialog(savedInstanceState) as BottomSheetDialog).apply {
            behavior.skipCollapsed = true
            setOnShowListener { behavior.state = STATE_EXPANDED }
        }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        binding.infoTitle.text = requireArguments().getString(KEY_TITLE)
        binding.infoMessage.text = requireArguments().getString(KEY_MESSAGE)
    }

    companion object {
        private const val KEY_TITLE = "key_title"
        private const val KEY_MESSAGE = "key_message"

        fun FragmentActivity.showInfoBottomSheet(
            @StringRes titleResId: Int,
            @StringRes messageResId: Int,
        ): Boolean {
            val sheet = InfoBottomSheet()
            sheet.arguments =
                Bundle().apply {
                    putString(KEY_TITLE, getString(titleResId))
                    putString(KEY_MESSAGE, getString(messageResId))
                }
            return sheet.showOnce(supportFragmentManager, InfoBottomSheet::class.java.simpleName)
        }
    }
}
