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

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

/** The largest document [SudokuDocuments.readBytes] reads. A sudoku file is below 1 KiB. */
const val MAX_DOCUMENT_BYTES = 1024 * 1024

private const val READ_BUFFER_BYTES = 8 * 1024

/** The first four bytes of a zip with at least one entry. */
private const val ZIP_START = 0x504B0304

/** Reads picked documents. */
interface SudokuDocuments {
    /**
     * Reads the document at [uri]; throws [FileNotFoundException] when its provider has no content for it and [IOException] when
     * the document is larger than [MAX_DOCUMENT_BYTES].
     */
    fun readBytes(uri: Uri): ByteArray

    /** Whether the document at [uri] starts like a zip; throws an [IOException] when it cannot be read or is shorter than that start. */
    fun isZip(uri: Uri): Boolean
}

class DefaultSudokuDocuments @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : SudokuDocuments {
    override fun readBytes(uri: Uri): ByteArray = open(uri).use { it.readAtMost(MAX_DOCUMENT_BYTES) }

    override fun isZip(uri: Uri): Boolean = DataInputStream(open(uri)).use { it.readInt() == ZIP_START }

    private fun open(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("No content for $uri")
}

private fun InputStream.readAtMost(limit: Int): ByteArray {
    val content = ByteArrayOutputStream()
    val buffer = ByteArray(READ_BUFFER_BYTES)
    while (true) {
        val read = read(buffer, 0, minOf(buffer.size, limit + 1 - content.size()))
        if (read < 0) return content.toByteArray()
        content.write(buffer, 0, read)
        if (content.size() > limit) throw IOException("Document is larger than $limit bytes")
    }
}
