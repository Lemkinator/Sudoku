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
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.ui.activity.CommonUtilsOOBEActivity
import de.lemke.commonutils.ui.utils.tappedFile
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class MainActivityOnboardingTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Test
    fun `onCreate redirects to onboarding and returns early on first launch`() {
        hiltRule.inject()
        // ActivityScenario refuses onActivity() once the activity finishes and is destroyed.
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        idleMainLooper()

        val started = shadowOf(activity).nextStartedActivity
        started.shouldNotBeNull()
        started.component?.className shouldBe CommonUtilsOOBEActivity::class.java.name
        activity.isFinishing.shouldBeTrue()
    }

    private fun startedOnFirstLaunch(intent: Intent): Intent {
        hiltRule.inject()
        val activity = Robolectric.buildActivity(MainActivity::class.java, intent).create().get()
        idleMainLooper()
        return shadowOf(activity).nextStartedActivity.shouldNotBeNull()
    }

    private fun mainIntent(action: String) = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java).setAction(action)

    @Test
    fun `a tapped file waits for the onboarding`() {
        val file = Uri.parse("content://files/document/42")

        val started = startedOnFirstLaunch(mainIntent(Intent.ACTION_VIEW).setDataAndType(file, "application/octet-stream"))

        started.component?.className shouldBe CommonUtilsOOBEActivity::class.java.name
        started.tappedFile shouldBe file
    }

    @Test
    fun `a shared file waits for the onboarding`() {
        val file = Uri.parse("content://files/document/42")
        val share = mainIntent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, file)

        val started = startedOnFirstLaunch(share)

        started.component?.className shouldBe CommonUtilsOOBEActivity::class.java.name
        started.tappedFile shouldBe file
    }
}
