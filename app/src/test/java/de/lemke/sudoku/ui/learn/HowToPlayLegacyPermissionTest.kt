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

package de.lemke.sudoku.ui.learn

import android.app.AlarmManager
import android.content.DialogInterface.BUTTON_POSITIVE
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.ui.utils.setupOnboarding
import de.lemke.sudoku.ui.NotificationChoice
import de.lemke.sudoku.ui.finishAnimationsAtFirstFrame
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** API 32 has no runtime notification permission, so it counts as granted. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [32])
class HowToPlayLegacyPermissionTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    private val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()

    @Before
    fun setup() {
        hiltRule.inject()
        finishAnimationsAtFirstFrame()
        setupOnboarding(listOf(HowToPlayActivity::class.java))
    }

    @After
    fun tearDown() = setupOnboarding()

    @Test
    fun `accepting notifications below API 33 saves them as granted and advances without a permission request`() {
        val controller = Robolectric.buildActivity(HowToPlayActivity::class.java, onboardingLessonIntent(context)).setup()
        try {
            val activity = controller.get()
            activity.viewModel.onSkipped()
            idleMainLooper()
            activity.binding.end.playButton
                .performClick()
            val dialog = ShadowDialog.getLatestDialog() as AlertDialog
            dialog.getButton(BUTTON_POSITIVE).performClick()
            idleMainLooper()

            shadowOf(activity).lastRequestedPermission.shouldBeNull()
            shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms shouldHaveSize 1
            shadowOf(activity)
                .nextStartedActivity
                .shouldNotBeNull()
                .component
                ?.className shouldBe "de.lemke.sudoku.ui.MainActivity"
            activity.isFinishing.shouldBeTrue()
            activity.reminderViewModel.notificationChoice.value shouldBe NotificationChoice.Pending
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
