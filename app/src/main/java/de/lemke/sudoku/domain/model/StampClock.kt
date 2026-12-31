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

package de.lemke.sudoku.domain.model

import javax.inject.Qualifier

/**
 * Hilt qualifier for the clock that dates the games. Its zone stays the same while the app runs, because a loaded game holds local
 * times: read in another zone, they would name another moment. The unqualified clock follows the zone of the device.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class StampClock
