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

package de.lemke.sudoku.data

import android.net.Uri
import java.io.DataInputStream
import java.io.FileNotFoundException

/** Serves the documents added for a [Uri]. */
class FakeSudokuDocuments : SudokuDocuments {
    private val documents = mutableMapOf<Uri, ByteArray?>()

    fun addDocument(
        uri: Uri,
        content: ByteArray?,
    ) {
        documents[uri] = content
    }

    override fun readBytes(uri: Uri): ByteArray = documents[uri] ?: throw FileNotFoundException("No content for $uri")

    override fun isZip(uri: Uri): Boolean = DataInputStream(readBytes(uri).inputStream()).use { it.readInt() == 0x504B0304 }
}
