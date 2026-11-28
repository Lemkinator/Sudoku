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

package de.lemke.sudoku.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RewriteQueriesToDropUnusedColumns
import de.lemke.sudoku.domain.model.GameMode
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    /** Replaces the rows this game collides with: the same id, the same size and level, or the same day. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(game: GameEntity)

    @Query("SELECT * FROM game WHERE id = :id")
    suspend fun getById(id: String): GameEntity?

    @Query("SELECT * FROM game WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<GameEntity>

    @Query("SELECT * FROM game ORDER BY updatedAt DESC")
    suspend fun getAll(): List<GameEntity>

    @Query("SELECT * FROM game WHERE mode = ${GameMode.CODE_DAILY} ORDER BY createdAt DESC")
    suspend fun getDaily(): List<GameEntity>

    @Query("SELECT * FROM game WHERE mode = ${GameMode.CODE_LEVEL} AND size = :size ORDER BY level DESC")
    suspend fun getLevels(size: Int): List<GameEntity>

    @RewriteQueriesToDropUnusedColumns
    @Query("SELECT * FROM game ORDER BY updatedAt DESC")
    fun observeAllHeaders(): Flow<List<GameHeader>>

    @RewriteQueriesToDropUnusedColumns
    @Query("SELECT * FROM game WHERE mode = ${GameMode.CODE_NORMAL} ORDER BY updatedAt DESC")
    fun observeNormalHeaders(): Flow<List<GameHeader>>

    @RewriteQueriesToDropUnusedColumns
    @Query("SELECT * FROM game WHERE mode = ${GameMode.CODE_DAILY} ORDER BY createdAt DESC")
    fun observeDailyHeaders(): Flow<List<GameHeader>>

    @RewriteQueriesToDropUnusedColumns
    @Query("SELECT * FROM game WHERE mode = ${GameMode.CODE_LEVEL} AND size = :size ORDER BY level DESC")
    fun observeLevelHeaders(size: Int): Flow<List<GameHeader>>

    @RewriteQueriesToDropUnusedColumns
    @Query("SELECT * FROM game WHERE id = :id")
    suspend fun getHeaderById(id: String): GameHeader?

    @RewriteQueriesToDropUnusedColumns
    @Query("SELECT * FROM game WHERE completed = 1")
    suspend fun getCompletedHeaders(): List<GameHeader>

    @RewriteQueriesToDropUnusedColumns
    @Query("SELECT * FROM game WHERE mode = ${GameMode.CODE_NORMAL} ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getRecentlyUpdatedNormalHeader(): GameHeader?

    @RewriteQueriesToDropUnusedColumns
    @Query("SELECT * FROM game WHERE mode = ${GameMode.CODE_NORMAL} ORDER BY updatedAt DESC LIMIT 1")
    fun observeRecentlyUpdatedNormalHeader(): Flow<GameHeader?>

    @Query("SELECT EXISTS(SELECT 1 FROM game WHERE dailyDate = :epochDay AND completed = 1)")
    fun observeDailyCompleted(epochDay: Long): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM game WHERE dailyDate = :epochDay)")
    suspend fun hasDaily(epochDay: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM game WHERE dailyDate = :epochDay AND completed = 1)")
    suspend fun isDailyCompleted(epochDay: Long): Boolean

    @Query("SELECT level FROM game WHERE size = :size AND level IS NOT NULL")
    suspend fun getLevelNumbers(size: Int): List<Int>

    @Query("SELECT MAX(level) FROM game WHERE size = :size")
    suspend fun maxLevel(size: Int): Int?

    @Query("DELETE FROM game WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM game")
    suspend fun deleteAll()
}
