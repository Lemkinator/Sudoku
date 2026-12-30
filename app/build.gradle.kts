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

import java.util.Base64

plugins {
    alias(libs.plugins.common.utils.android.app)
    alias(libs.plugins.kotlin.serialization)
}

// Public on purpose: builds without the release key (CI test runs, forks) sign with it, so their backups only
// protect against hand edits.
val localExportSigningKey = "bG9jYWwtYmFja3VwLWtleS1ub3QtYS1zZWNyZXQtMDE="

fun signingKeySetting(
    property: String,
    variable: String,
) = listOf(providers.gradleProperty(property), providers.environmentVariable(variable))
    .firstNotNullOfOrNull { source -> source.orNull?.trim()?.takeIf { it.isNotEmpty() } }

val releaseExportSigningKey =
    signingKeySetting("exportSigningKey", "EXPORT_SIGNING_KEY")
        ?.also { key ->
            val keySize = runCatching { Base64.getDecoder().decode(key).size }.getOrNull()
            check(keySize == 32) { "exportSigningKey must be the Base64 of exactly 32 bytes" }
        }
if (releaseExportSigningKey == null) {
    check(signingKeySetting("backupSigningKey", "BACKUP_SIGNING_KEY") == null) {
        "backupSigningKey / BACKUP_SIGNING_KEY is renamed: set the Gradle property exportSigningKey or the environment " +
            "variable EXPORT_SIGNING_KEY."
    }
}

android {
    namespace = "de.lemke.sudoku"
    defaultConfig {
        applicationId = "de.lemke.sudoku"
        versionCode = 62
        versionName = "3.5.6"
        testInstrumentationRunner = "de.lemke.sudoku.HiltTestRunner"
        buildConfigField("String", "EXPORT_SIGNING_KEY", "\"${releaseExportSigningKey ?: localExportSigningKey}\"")
        buildConfigField("String", "EXPORT_KEY_ID", "\"${if (releaseExportSigningKey == null) "local" else "release"}\"")
    }
    @Suppress("UnstableApiUsage")
    androidResources.localeFilters += listOf("en", "de", "es", "es-rES")
    lint.baseline = file("lint-baseline.xml")
    // Plain Kotlin test-data builders shared between Robolectric (src/test) and instrumented (src/androidTest)
    // tests.
    sourceSets {
        getByName("test").kotlin.directories += "src/testShared/kotlin"
        getByName("androidTest").kotlin.directories += "src/testShared/kotlin"
        // Room's exported schemas, for Robolectric-based migration tests (MigrationTestHelper reads them via
        // Context.assets, which only sees the debug variant's merged assets for local unit tests, not a "test"
        // source set). Debug-only, so release APKs never bundle these.
        getByName("debug").assets.directories += "$projectDir/schemas"
        getByName("androidTest").assets.directories += "$projectDir/schemas"
    }
}

androidApp {
    coverageFloor = 99
}

dependencies {
    implementation(libs.oneui.design)
    implementation(libs.oneui.icons)
    implementation(libs.common.utils.app)
    implementation(libs.androidx.activity)
    implementation(libs.coroutines.core)
    runtimeOnly(libs.coroutines.android)
    implementation(project(":engine"))
    implementation(libs.play.services.games)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.room.common)
    implementation(libs.room.runtime)
    implementation(libs.hilt.android)
    ksp(libs.room.compiler)
    ksp(libs.hilt.compiler)

    runtimeOnly(libs.profileinstaller)
    baselineProfile(project(":benchmarks"))
    debugImplementation(libs.leakcanary)

    testImplementation(libs.konsist)
    testImplementation(libs.bundles.unit.test)
    testImplementation(libs.bundles.robolectric.test)
    testImplementation(libs.arch.core.testing)
    testImplementation(libs.hilt.android.testing)
    testImplementation(libs.junit4)
    testImplementation(libs.roborazzi.core)
    testImplementation(libs.room.testing)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.vintage.engine)
    testImplementation(testFixtures(libs.common.utils.app))

    testFixturesImplementation(libs.room.runtime)
    testFixturesImplementation(libs.hilt.android.testing)
    testFixturesImplementation(libs.coroutines.core)
    testFixturesImplementation(libs.coroutines.test)
    testFixturesImplementation(testFixtures(libs.common.utils.app))
    kspTestFixtures(libs.hilt.compiler)

    kspTest(libs.hilt.compiler)

    androidTestImplementation(testFixtures(libs.common.utils.app))
    androidTestImplementation(libs.bundles.android.test)
    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.turbine)
    androidTestImplementation(libs.kotest.assertions.core)
    androidTestImplementation(libs.coroutines.test)
    androidTestImplementation(libs.hilt.android.testing)
    androidTestImplementation(libs.uiautomator)
    kspAndroidTest(libs.hilt.compiler)
}
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}
