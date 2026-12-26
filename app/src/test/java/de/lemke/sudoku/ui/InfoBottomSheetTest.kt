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

import android.app.Application
import android.os.Looper
import android.view.Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK
import android.view.Gravity.START
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import de.lemke.sudoku.DestroyActivitiesRule
import de.lemke.sudoku.R
import de.lemke.sudoku.track
import de.lemke.sudoku.ui.InfoBottomSheet.Companion.showInfoBottomSheet
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import de.lemke.commonutils.android.R as commonutilsAndroidR

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class InfoBottomSheetTest {
    @get:Rule
    val destroyActivities = DestroyActivitiesRule()

    private fun activity(): AppCompatActivity =
        Robolectric
            .buildActivity(AppCompatActivity::class.java)
            .setup()
            .track(destroyActivities)
            .get()

    private fun AppCompatActivity.shownSheet(): InfoBottomSheet {
        shadowOf(Looper.getMainLooper()).idle()
        return supportFragmentManager.findFragmentByTag("InfoBottomSheet") as InfoBottomSheet
    }

    private fun InfoBottomSheet.text(id: Int): TextView = view!!.findViewById(id)

    private fun InfoBottomSheet.shownTexts(): Pair<String, String> =
        text(R.id.infoTitle).text.toString() to text(R.id.infoMessage).text.toString()

    private fun AppCompatActivity.showOk(): Boolean =
        showInfoBottomSheet(commonutilsAndroidR.string.commonutils_ok, R.string.commonutils_tos)

    @Test
    fun `showInfoBottomSheet resolves string resources`() {
        val a = activity()

        a.showOk()

        val sheet = a.shownSheet()
        sheet.shownTexts() shouldBe ("Ok" to "Terms of Service")
        sheet.text(R.id.infoTitle).gravity and RELATIVE_HORIZONTAL_GRAVITY_MASK shouldBe START
        sheet.text(R.id.infoMessage).gravity and RELATIVE_HORIZONTAL_GRAVITY_MASK shouldBe START
    }

    @Test
    fun `showInfoBottomSheet twice shows one sheet`() {
        val a = activity()

        a.showOk() shouldBe true
        a.showOk() shouldBe false
        shadowOf(Looper.getMainLooper()).idle()

        a.supportFragmentManager.fragments
            .filterIsInstance<InfoBottomSheet>()
            .size shouldBe 1
    }

    @Test
    fun `a dismissed sheet leaves the fragment manager`() {
        val a = activity()
        a.showOk()
        val sheet = a.shownSheet()

        sheet.dismiss()
        a.supportFragmentManager.executePendingTransactions()
        shadowOf(Looper.getMainLooper()).idle()

        a.supportFragmentManager.findFragmentByTag("InfoBottomSheet") shouldBe null
    }
}
