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

package de.lemke.sudoku.domain

import android.app.Application
import android.net.Uri
import de.lemke.sudoku.data.FakeSudokuDocuments
import de.lemke.sudoku.data.SudokuDocuments
import de.lemke.sudoku.data.codec.SudokuFileCodec
import de.lemke.sudoku.testSudoku
import io.kotest.matchers.shouldBe
import java.io.IOException
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class IsBackupFileUseCaseTest {
    private val documents = FakeSudokuDocuments()
    private val uri = Uri.parse("content://files/document/42")

    private fun useCase(sudokuDocuments: SudokuDocuments = documents) = IsBackupFileUseCase(sudokuDocuments, UnconfinedTestDispatcher())

    @Test
    fun `a zip is a backup`() =
        runTest {
            documents.addDocument(uri, byteArrayOf(0x50, 0x4B, 0x03, 0x04))

            useCase()(uri) shouldBe true
        }

    @Test
    fun `a sudoku file is no backup`() =
        runTest {
            documents.addDocument(uri, SudokuFileCodec.encode(testSudoku(), ZoneOffset.UTC))

            useCase()(uri) shouldBe false
        }

    @Test
    fun `a file that cannot be read is no backup`() =
        runTest {
            useCase()(uri) shouldBe false
        }

    @Test
    fun `a CancellationException that does not cancel the caller is no backup`() =
        runTest {
            val timedOut =
                object : SudokuDocuments by documents {
                    override fun isZip(uri: Uri): Boolean = throw CancellationException("timed out")
                }

            useCase(timedOut)(uri) shouldBe false
        }

    @Test
    fun `cancelling the caller while the file is read cancels it instead of answering`() =
        runTest {
            lateinit var caller: Job
            val cancelledOnRead =
                object : SudokuDocuments by documents {
                    override fun isZip(uri: Uri): Boolean {
                        caller.cancel()
                        throw IOException("gone")
                    }
                }
            var answered = false
            caller =
                launch {
                    useCase(cancelledOnRead)(uri)
                    answered = true
                }

            caller.join()

            answered shouldBe false
            caller.isCancelled shouldBe true
        }
}
