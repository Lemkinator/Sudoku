# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Test Commands

```bash
./gradlew assembleDebug          # Build debug APK
./gradlew assembleRelease        # Release APK, debug-signed; a real release needs -PreleaseSigning or RELEASE_STORE_FILE
./gradlew lint                   # Run Android Lint
./gradlew test                   # Run unit tests
./gradlew :engine:test :engine:koverVerify   # Engine tests and coverage floor
./gradlew :engine:test --tests '*.LongRunTest' -Pengine.longRun=<count>   # Recheck puzzles of new seeds and solve them by hints, from -Pengine.firstSeed=<seed> on; -Pengine.puzzleFile=<absolute path> a list
./gradlew :engine:test --tests '*SharedPuzzlesLongRunTest' -Pengine.longRun=<count>   # Recheck the shared levels and dailies
./gradlew connectedAndroidTest   # Instrumented tests on every connected device, or on ANDROID_SERIAL
./gradlew spotlessCheck detektMain detektTest   # Static analysis (formatting + code smells)
./gradlew buildHealth            # Dependency analysis (unused and misconfigured dependencies)
```

Without `ANDROID_SERIAL`, a connected-device task runs on every connected device. It uninstalls the app afterwards, data
included. Set `ANDROID_SERIAL` to a test phone.

Debug builds append `.debug` to the app ID — can be installed alongside release.

One-time per clone, opt into the pre-commit hook (runs Spotless + plain Detekt before each commit):

```bash
git config core.autocrlf input    # Windows only
git config core.hooksPath .githooks
```

Missing this opt-in is a top build-failure cause for new contributors — CI also runs `detektMain detektTest`, which the hook does not.

With `PRECOMMIT_GRADLE` set to the build-queue wrapper, exit 75 (wait limit ran out) or 76 (queue error) means the check did not run
and the hook exits with that same code: 75 prints a retry message, 76 prints that the queue reported an error and that the
`[build-queue]` line above names the cause. Any other failure exits 1 with a `./gradlew spotlessApply` reminder.

## README

If a change makes a statement in `README.md` wrong or adds a main feature, update the README in the same branch.

## Release Notes

`release-notes/<versionName>/whatsnew-<language>` (`en-US`, `de-DE`, `es-ES`; UTF-8, up to 500 characters) is the Play "What's new"
text of that version. A missing or blank `en-US` or `de-DE` file gets the default "Automated Upload" text.

## Private Dependencies (Required for Build)

Two private GitHub Maven repos are used:

- `https://maven.pkg.github.com/tribalfs/oneui-design`
- `https://maven.pkg.github.com/lemkinator/common-utils`

The access token needs the `read:packages` scope. Create it at https://github.com/settings/tokens/new. Provide the
credentials via **one** of these (checked in order):

1. `~/.gradle/gradle.properties`: `ghUsername=...` / `ghAccessToken=...`
2. Env vars: `GH_USERNAME` / `GH_ACCESS_TOKEN`

### Shared Build Configuration

The shared build configuration is the common-utils build plugin (`io.github.lemkinator.android-root`, `android-app`,
`android-benchmarks` and `code-quality`), at the `common-utils` version of the catalog. The module scripts hold what
differs per app: identity, locales, test runner, the export signing key, the lint baseline, extra source folders, the
schema setup, the coverage floor and dependencies. They can override plugin values. `:engine` takes `code-quality` and holds its own
Kotlin, test and coverage setup. The GMD device (`pixel9Api35`: Pixel 9 / API 35 / aosp / x86_64) comes from the plugin
and is shared by `:app` instrumented tests and `:benchmarks` baseline profile generation.

### Baseline Profile & Benchmarks

The baseline profile is generated automatically as part of every `assembleRelease` — no manual step
and nothing committed to git (the `android-app` plugin turns on automatic generation for the `release` variant).
PR CI passes `-Pandroidx.baselineprofile.skipgeneration` so a PR's `assembleRelease` never boots the
GMD; the release workflow and a weekly smoke test (`baseline-profile.yml`) don't, so they always
generate fresh. `./gradlew :app:generateBaselineProfile` still works standalone as a local diagnostic
(same GMD device — image already cached if you ran instrumented tests) — run it in the background,
not a foreground shell with a short timeout; it takes ~9-10 minutes:

```bash
./gradlew :app:generateBaselineProfile -Pandroid.testoptions.manageddevices.emulator.gpu=swangle
```

Run macrobenchmarks manually on a **connected physical device**, never the GMD (the library flags an
emulator as an `EMULATOR` error condition) — never in CI, only after touching the startup path or a
benchmarked journey. Set `ANDROID_SERIAL` to a test phone: the run uses the application ID of the installed release app.

```bash
./gradlew :benchmarks:connectedBenchmarkReleaseAndroidTest
```

Read the delta between `startupBaselineProfile` and `startupNoCompilation` (same device, so noise
cancels) — that delta is what the profile is worth. Don't chase absolute ms, don't gate on them,
don't store history.

## Architecture

Clean Architecture with three layers. Activities/Fragments obtain a `@HiltViewModel`-annotated ViewModel via `by viewModels()`, which owns
the use-case injections; screens expose state, including one-off results, via `StateFlow`.

```text
de.lemke.sudoku/
├── ui/           # Activities, Fragments, custom views, RecyclerView adapters, ViewModels
├── domain/       # Use cases + domain models (Sudoku, GameInfo, Board, Position, Difficulty)
└── data/         # Room DB + SharedPreferences-backed settings, mappers, repositories
```

**Data flow:** UI → ViewModel → UseCase → Repository → Room/SharedPreferences. Reactive updates via `Flow<>`. Background work via
`withContext(dispatcher)`, where `dispatcher` is a Hilt-injected `CoroutineDispatcher` (see `di/AppCoroutinesModule.kt` below) — never call
`Dispatchers.IO`/`.Default`/`.Main` directly in use cases.

**Engine:** `:engine` is a Kotlin/JVM module with the standard library as its only runtime dependency and no `java.*` import in
`src/main`. `Rules` describes a board shape as data: the number of digits, the number of cells and the units whose digits differ.
`SudokuEngine.solve` tells whether a puzzle has no, one or several solutions. `SudokuEngine.generate` makes a full board from a seed
and clears clues in one pass while the solution stays the only one, so a puzzle can keep more clues than wanted. Its work limits count
search states (nodes), never time, and its random numbers come from its own `SplitMix64`, so a seed gives the same puzzle on every
device. A puzzle is rated by the hardest `Technique` it needs and by an effort, the summed cost of its steps.
`SudokuEngine.hint` finds the next `HintStep` of a `PlayedBoard`, a digit before a removal. The notes of the player never prove a step,
they only tell which removals are done. `SudokuEngine.steps` lists the steps of one technique. Both give each step its `Pattern`.
`Levels.kt` holds one row per board size and difficulty: givens, steps and effort. The engine tries seeded puzzles until one fits
its row, and else returns the hardest one with the level it really has. A stored game is never rated again. The app reaches it through `PuzzleGenerator`, which `di/PuzzleGeneratorModule.kt` binds to `EnginePuzzleGenerator`.
`SharedPuzzles` derives the fixed seeds of dailies and levels and the difficulty of a day; web and Windows versions use the same rule.
`EnginePuzzleGenerator` picks the seed by `GameMode`: shared for a daily or a level, random for a normal game.

**Main screen:** `MainActivity` shows one page (`MainTab`: home, history, statistics) and hides the other fragments. A phone has the floating
`BottomTabLayout` with the other entries behind More; a tablet (`setupAdaptiveNavigation`) has pages and entries in the drawer and no tab bar.
A hidden page stays resumed, so the pages do not bind the floating bars themselves: the activity binds the `ScrollingTab.scrollingView` of the
page that shows.

**Play Games:** the achievements and leaderboards entries run `preparePlayGamesScreen` in `singleLaunchSuspending`,
because sign-in needs the Activity. It signs in through `GamesSignIn` and fetches the screen intent through
`PlayGamesIntentProvider`. The silent authentication check and the intent fetch give up after 10 s and end silently.
`PlayGamesSyncApplier` submits a calculated `PlayGamesSync`.

**Domain models:** `Sudoku` (4×4/9×9/16×16) is an immutable `GameInfo` (id, size, difficulty, `GameMode`, counters, stamps) plus a
`Board`. A `Board` holds immutable `Cell`s (solution, value, `CellOrigin`, `NoteMask`); `Position` (row/col/block), `Difficulty`
(VERY_EASY…EXPERT, stored by `code`). Moves are pure: `Board.apply(BoardMove)` returns a `MoveResult`, and `Sudoku.play(move)` adds the
counters and returns a new `Sudoku`. `withNotesFilled` changes many cells at once and so is no `BoardMove`: it writes the possible
digits into the empty cells without notes, in normal games only, and counts each note. `withNotesRuledOut` carries out a removal of a
hint the same way. The domain holds no timer and no listener; `SudokuViewModel` owns the ticker and every move.

**Board UI:** `ui/board/` draws the whole board in one `SudokuBoardView` (a Canvas view): `BoardGeometry` holds the cell edges and
the 26 dp board arc, `NoteLayout` the adaptive note grid (2x2, 3x3, 4x4 by note count), `GlyphOutlines` the measured shape of each digit,
`BoardRender` the tone of each cell, `BoardColors` one solid color per board role (light and night values), and `BoardAccessibilityHelper` one TalkBack
entry per cell, in the words of `BoardDescriber`. A One UI color palette gives the accented roles (given digit, ring, peers, same number) its hue at their own tone, so
contrast stays. Hint digits have normal weight, given and player digits are bold, so a hint never differs in color only.
A digit stands in the middle of its cell, in a corner cell too. Only if its outline would touch the arc or the ring along it (16x16 on a
phone), it moves towards the middle of the board, as far as it must. The notes of a corner cell then move closer together and keep their size while it fits.
A ring marks the selected cell, whose fill is the plain board color; the ring of a wrong number has the text color.
`BoardMarks` explains a `HintStep` on top of the board (`marksOf`), and each meaning has its own shape: a line around the area, a disc below a
number or note that proves the step, a rounded square around a note of the second group, a red strike through a note that goes, and a ring
around the cell in question or each changed cell. Notes that the player lacks are pale. On 16x16 a marked cell shows only its marked notes, large.
All marks stay until the step ends. `SudokuBoardView.enterMarks` lets the new ones enter in the order of the text (`MarkTimeline`), then the newest
breathe (`MarkMotion`) until a tap on the board pauses them. They stand still while the board is not visible, without animations in the app
or in the system, and with touch exploration. Setting `render` alone never moves them: a recreated screen and a step back stand still.
The board and its stored notes never change for it. A board without a cell listener is passive: no click, no vibration and one TalkBack entry. These classes import no `android.*` except the view,
the helper, `BoardDescriber`, `PlacedBoard`, `MarkPainter`, `GlyphOutlines` and `BoardColors`. `BoardZoom` maps the board to the view: a 16x16 board zooms from 1x to 3x with two fingers and moves with
one, below a fixed frame. The zoom is not stored; a resume and a win show the full board again, and while touch exploration is on the
board stays at 1x. `GameLayout` (`ui/game/`) places the board
and the controls through the pure `arrangeGame`: below each other in `layout/`, side by side in `layout-land/`; the controls stick to the bottom or end edge and the board is the
largest square the controls leave, centered in the rest (`boardAtTop` starts a board beside the controls at the top). `ControlGrid` holds the labeled buttons (delete, hint, note, fill notes) in one line, or in
lines of two when a word or a button would not fit. The header of `SudokuActivity` never hides, so no scroll moves the board. `SudokuActivity`, `HowToPlayActivity` and `StrategyActivity` have no orientation lock, so a rotation recreates them.

**How to play:** `ui/learn/` teaches the rules on a 4x4 puzzle (first start and settings). `LessonState` is a value: each tap goes through
`reduceInput` and `Board.apply` like in a game and returns the next state with the `LessonTask` and the `LessonReply` to a refused tap.
The cell of a task has the ring (`LessonState.marks`); a task with several cells has no marks. `HowToPlayViewModel` keeps the state in the saved state; the activity only draws it and ends on a page with what else is good to know. On the first
start its last button asks `DailyReminderQuestion`, whose answer advances the onboarding. That page also opens the strategies.

**Strategies:** `StrategiesActivity` lists the pages by `StrategyGroup`, `StrategyActivity` shows one. A `StrategyPage` is data: its texts, its
`Technique`s (`StrategyPage.of` finds the page of one) and its `Example`, mostly a `StepExample`: a 9x9 position with the changes its step makes. The step
itself comes from `SudokuEngine.steps` and its marks from `marksOf`, so a page shows what a hint shows. `StrategyPagesTest` proves that each
example has one solution and that the engine finds its step. Each `StepScene` shows one `SceneStage`; the last one shows the board after the step. The page about strong and weak links
explains no technique: its `HandMarkedExample` names the marks of each scene by hand.
A page walks through steps (`StrategyState`): the first tells what to look for and shows the marks of a later scene
(`Example.searchSceneIndex`), each of the others tells one scene, and the last one adds the tip. The first step leads back to the strategy before, the last one on to the
next. Both change the page in place, so Back always returns to the list. `StrategyBoardView` draws the pattern of a page (`Example.pattern`) for its row.
`StrategiesViewModel` finds the patterns and `StrategyViewModel.board` the board of a step off the main thread, because both run the engine; until then
the boards are empty.
The board is passive, so its one TalkBack text names the
cells of the scene (`Example.cellsOf`). A new step scrolls its text into view, with the board where both fit. A recreated page
keeps its distance to the text of its step until the reader scrolls or goes on. Only if neither the text nor a note below it showed, it scrolls to the text.
A rotation from landscape to upright shows the board with the text where both fit.
Every `Technique` has exactly one page. A page of the group `ONE_SOLUTION` says that its strategy proves nothing on a puzzle with several solutions.
The last row of the list opens `StrategyNamesActivity`: other names of the explained strategies (`StrategyName`), each with the way to its page, and
the names of strategies that the engine does not know (`strategy_names_only_list`), without one.

**Hints:** normal games only, without a limit. `FindHintUseCase` reports a wrong number first, for free, else the easiest `HintStep`. An imported
puzzle can have several solutions, so the engine leaves out the techniques that assume a single one there. `SudokuViewModel.hint` (`HintPanel`, `ui/game/`) holds the
stage of the open hint: it survives a rotation, not the process. While it is open, taps, keys and moves do nothing; the board keeps its
listeners, so TalkBack still reads each cell. `hintsUsed` counts opened hints: a hint on the board that the last one left is the same hint.
A search of more than 300 ms shows on the hint button (`hintSearching`); a second tap, Back or a move ends it.
`HintPanelView` lies over the controls as the third child of `GameLayout` and never moves the board. `HintReason` and `HintText` hold one
reason per `Technique`; a text calls the two groups of notes filled and outlined, as TalkBack does.
No code moves the TalkBack focus: the panel has a pane title, its text is a live region, and after it closes the hint button tells the changed
cell as its state until the board changes. During a search that shows, the state says so. The keyboard focus stays on the last button of the panel and returns to the hint button.
The reason takes its title from the `StrategyPage` of its technique and links to it. Leaving for that page pauses the game, and the way back goes on with the open hint at once.

**Statistics:** `List<GameSummary>.statistics` (`domain/`) counts every game once into `Statistics`; a solved puzzle imported from a file
stays out of everything that rates the player. `ObserveStatisticsUseCase` recomputes on each change of a game or the error limit.
`Statistics.cards` (`ui/statistics/`) turns the value and the switches (`StatisticsSelection`, in the saved state) into one
`StatisticsCard` per card without texts; `StatisticsPage` keeps the cards in one or two fixed columns and renders only the cards
whose values changed. It builds the cards that fill the page height at once and the rest one at a time, and `ui/statistics/chart/`
holds the chart views.

**Sudoku modes:** `GameMode`: `Normal`, `Daily(date)`, `Level(number)`. A daily game keeps the day it was made for as `date`, stored in
the `dailyDate` column, whatever zone the device is in later. Everyone gets the same new daily for a date and the same new level for a size
and number; a stored game keeps its board. The tests over `SharedPuzzlePin.kt` fail when an engine or level table change alters these puzzles.

## Key Patterns

**Hilt DI:** `@HiltAndroidApp` on `App`, `@AndroidEntryPoint` on Activities/Fragments. All modules live in `di/`: `PersistenceModule`
provides singleton `AppDatabase`; `AppCoroutinesModule` includes common-utils' `CommonUtilsCoroutinesModule`, which provides
the `@IoDispatcher`/`@DefaultDispatcher`/`@MainDispatcher`-qualified `CoroutineDispatcher`s and the `@ApplicationScope`
`CoroutineScope` (qualifiers from `common-utils`) for injection into use cases instead of hardcoding `Dispatchers.*`.
`TestCoroutinesModule` (testFixtures) replaces it in every Hilt test with unconfined test dispatchers; a test redirects the
`@DefaultDispatcher` or `@IoDispatcher` work through the injected `TestDispatchers` and resets it in `@After`.

**Clocks:** `ClockModule` provides a `Clock` that follows the time zone of the device; it tells the day and drives the light behind the home
page. Making, loading, saving, sharing, importing, ticking and backing up a game take the `@StampClock Clock`, whose zone stays the same
while the app runs: a loaded game holds local times.

**Use cases:** Single-responsibility, `@Inject` constructor. Return domain types or `Flow<>`. Named with action-verb field names (parent
CLAUDE.md convention).

**Room:** One entity, `GameEntity` (table `game`): a `GameHeader` of summary columns plus the `board` blob that `BoardCodec` writes
(protobuf wire format, unknown fields kept in `Board.preserved`). Unique indices on (size, level) and on the day make a save replace the
game it collides with. `MIGRATION_2_3` converts the per-cell tables and drops games it cannot read. Schema exported to `app/schemas/`.
Mappers in `data/database/GameEntityMapper.kt`. Lists, statistics, Play Games sync and the daily alarm read `GameSummary` values
(`GameInfo` plus `completed` and `progress`) from the header columns and never load a board; only `getSudokuById` does. Use cases depend on `interface SudokusRepository`; `DefaultSudokusRepository` holds the
DAO code (`di/SudokusRepositoryModule.kt`).

**Boundaries:** framework and Play Games calls sit behind interfaces with a `Default*` implementation bound in `di/`:
`SudokuDocuments` (opened documents, also tells a zip), `SudokuShareFiles` (shared sudoku files), `DailyNotifications`
(notification channel, alarm and permission state), `TodaysDailyIntent` (the content intent of the daily notification), `GamesSignIn`, `PlayGamesIntentProvider` and `PlayGamesSyncApplier`.
Use cases and ViewModels take no `Context`.

**common-utils:** the app declares `io.github.lemkinator:common-utils-app`, which brings `common-utils-android` and
`common-utils-backup` with it. Code imports `de.lemke.commonutils.R as commonutilsR` next to the app's own `R`, and
`de.lemke.commonutils.android.R as commonutilsAndroidR` for the texts and colors of `common-utils-android` (R classes are
non-transitive).

**Settings:** All user preferences stored via `UserSettings : SettingsRepository`, a SharedPreferences-backed implementation from the
`common-utils` library, constructor-injected into ViewModels. `di/SettingsModule.kt` provides it via Hilt.

**Daily reminder:** `UpdateDailyReminderUseCase` decides for each `ReminderEvent` (the alarm; a restart, app update or time zone
change; an app start; a settings change) whether to arm the next alarm and to post. It arms first, so a failing read keeps the
chain; `AlarmReceiver` only maps the broadcast to the event. `DefaultTodaysDailyIntent` builds the notification's back stack. Its
first intent is `Intent.makeMainActivity`, because the task keeps it as base intent and any other one lets the app icon stack a
second `MainActivity`. `InitDailySudokusUseCase` runs inside `QueueSudokuSaveUseCase.exclusive` and returns the id of the day's
daily sudoku, so two screens never create it twice; a tap on the reminder creates it through `SudokuViewModel`.

**ViewModels:** One `@HiltViewModel`-annotated ViewModel per Activity/Fragment. Room-derived list state is a `StateFlow<UiState>` built
with common-utils' `stateInViewModel(viewModelScope, initialValue)`. It shares via `SharingStarted.WhileSubscribed` with a 5 s stop
timeout, so Room queries run only while the screen collects. The upstream restarts on every return after that timeout. One-time init
steps (`initDailySudokus`, `initSudokuLevel`) therefore run first inside that upstream and a field remembers only a success: the level init
runs once per ViewModel, the daily init once per date read on each start, so a return after midnight, past the stop timeout, initializes the new day. A failed init runs again on the next return, with `Loading` shown first. A `catch` ahead of `stateInViewModel` sets the screen's
`loadFailed` state once per failed run and ends `Loading`. Such a `catch` rethrows only
its own cancellation (`currentCoroutineContext().ensureActive()`); a foreign `CancellationException`, such as a timeout, is a failure.
A refused next-level start (its level is already saved) also restarts the level list query.
`TabSudokuViewModel.startTab` is a `StartTabUiState` (`Loading`, then `Loaded` with the continuable game and the daily
completion, or `LoadFailed`). It combines the recent normal game, the daily completion of today's date, `errorLimitFlow` and whether a new game is on its way.
The fragment shows both button rows only once the state is `Loaded` or `LoadFailed`, and the rows change only with a data change: from a
"New game" tap (`NewGame` leaves `Idle`) until the tab stops (`onStartTabStopped`) or resumes after it paused behind the opened game (`onStartTabPaused` turns
`Opened` into `Left`, `onStartTabResumed` turns `Left` back to `Idle`; a rotation keeps both), the shown state
stays, even when the new game reaches the database first. A failed generation or save ends the hold: the new game becomes `NewGame.Failed`,
the tab shows the create-failed toast, and handling it returns to `Idle`. The state shares through `stateInViewModel` with replay expiration `Duration.ZERO`:
after 5 s without a collector it drops back to `Loading`, so a return never draws a stale `Loaded`. A first load that fails yields
`LoadFailed` (the layout defaults); a failure in a running collection keeps the state until the next restart. The ViewModel reads
today's date again from `GameTime` when the tab shows (`onStartTabShown`, from `onStart`, `onResume` and `onHiddenChanged(false)`); there is no ticker.
`SudokuViewModel` owns the played sudoku (`SudokuGame`), its moves (`onMove`), the player's input (`BoardInput`: selection and notes mode,
reduced from taps by `reduceInput`) and its one ticker job, and keeps its id and input in the
`SavedStateHandle`, so a restart, a rotation or a follow-up game survives recreation. Every write of the played sudoku goes through
`QueueSudokuSaveUseCase`: it queues the immutable value and runs the writes one after another in `@ApplicationScope`, so a closing screen
cannot cancel a save. A queued save that has not started takes the newer snapshot of its game, so a burst of moves writes once. Pause and move saves go through its `launch`, which nobody awaits, so it logs a failed save.
The winning move starts the wrap-up in the
ViewModel (save, follow-up lookup), so leaving or rotating during the win animation loses nothing; the activity only holds the finish
dialog back until the animation ends. The dialog's summary stays in the `SavedStateHandle` until the player dismisses it. The Play
Games sync derives from the completed sudokus stored (`CalculatePlayGamesSyncUseCase`): every score, unlock and achievement step is
absolute, so applying it twice changes nothing. A game that a `.sudoku` file brought in already solved carries `GameSource.IMPORTED` (the `imported` column and backup field); it counts in the win totals only, never in times, unlocks or 10/50 steps. `SudokuViewModel` sets it once the win save committed, and the activity requests the
in-app review with it; `MainViewModel.onScreenReady` offers it once per ViewModel. `PlayGamesSyncer` applies it only after the silent
sign-in check succeeds.

**Shared games:** a tapped or shared `.sudoku` file (`MainActivity`, `VIEW` and `SEND` filters) goes through `ImportSudokuUseCase`. A game that is already in the app opens as stored and nothing
is saved, so its progress stays; only a stored game with an unreadable board gets replaced by the file.

**Backup:** `di/BackupModule` binds `SudokuBackupSection` (the `sudokus` section, `.sudokubackup` files; `.sudoku` names a shared single game, a protobuf-wire message written by `SudokuFileCodec`) into common-utils' backup. The section is version 2 and reads no older one: an entry holds the Base64 of the stored board blob, which
export copies and import validates by decoding. A
restore runs inside `QueueSudokuSaveUseCase.exclusive`, so no queued game save interleaves with it. Backups are signed
(`di/ExportSigningModule`): the build reads Gradle property `exportSigningKey` or env var `EXPORT_SIGNING_KEY` (set in the owner's
`~/.gradle/gradle.properties`; the release workflow fills the env var from the GitHub secret `EXPORT_SIGNING_KEY`) into
`BuildConfig`. Without a key a build signs with the public local key, so such builds and release builds cannot read each other's
backups. The signature stops edits to a backup outside the app, not a determined attacker, because the key ships in the release APK.
Never commit or print the release key.
A tapped or shared file that starts like a zip opens the settings with its preview, every other one counts as a single game; name and type decide
nothing. Both open through `stackAboveMain` in a new task: a game screen left open would save its old state over the imported data. A share
starts `MainActivity` in a task of its own, so `finishOtherTasks` closes the other tasks of the app first. The `SEND` filter leaves
`application/sudoku` out, or the share sheet of a sudoku would offer the app itself.

## Notable Dependencies

- `dev.oneuiproject:oneui-design` — Samsung OneUI UI components (GitHub Maven repo)
- `com.google.dagger:hilt-android` — DI
- `androidx.room` — Persistence
- `com.google.android.gms:play-services-games-v2` — Play Games achievements/leaderboards
- `org.jetbrains.kotlinx:kotlinx-serialization-json` — the backup sections (`data/backup/`)

`app/src/main/res/values/games-ids.xml` is the verbatim Play Console export; never edit it.

## Static Analysis

Four tools run as part of `./gradlew build`, and dependency analysis runs separately through `buildHealth`:

- **Spotless** — enforces formatting via ktlint (sole ktlint driver;
  Detekt has no ktlint wrapper). Fix violations with
  `./gradlew spotlessApply`.
- **Detekt** — static analysis; config at `config/detekt/detekt.yml`.
  `autoCorrect = false` — fixes are manual. Run `./gradlew detektMain detektTest`: together they analyze every source set
  once with type resolution. `detekt { ignoredBuildTypes }` drops the variants that only repeat `release`, and the `release`
  tasks skip the source sets `debug` already analyzes. The plugin adds each component's compiled classes to the task's
  `libraries`, so generated view binding, `BuildConfig` and Hilt classes resolve. `check` depends on, and CI runs,
  `detektMain` and `detektTest`, not the plain `detekt` task, which has no type resolution, so rules that need it
  stay silent. The pre-commit hook runs plain `detekt` only, so type-aware rules run in
  `check`/CI. The hook does not replace `./gradlew detektMain detektTest`; run it before you push.
  The androidTest task skips `src/testShared`, which the unit-test task analyzes.
- **Lint** — `app/lint.xml` lists the approved Overdraw files; `app/lint-baseline.xml` holds the other known findings.
- **Kover** — the `android-app` plugin holds the excluded classes and verifies the `debug` variant;
  `app/build.gradle.kts` sets the floor (`androidApp { coverageFloor = 100 }`). `engine/build.gradle.kts` holds its own
  `kover { reports { total { ... } } }` rule.
  Verify: `./gradlew koverVerifyDebug :engine:koverVerify`. CI strips zero-instruction `<line>` entries from the
  Kover XML (`.github/scripts/strip-zero-instruction-lines.py`) before the Codecov upload.
- **Konsist** — the rules come from the common-utils testFixtures; the app tests only call them:
  - `ArchitectureTest.kt` runs `assertArchitecture("de.lemke.sudoku")`: `data/domain/ui` layering, `*UseCase` classes
    with `operator fun invoke`, `@HiltViewModel` classes with an `@Inject` constructor, and state-only ViewModels (a
    file that declares a ViewModel uses no `Channel` or `SharedFlow`).
  - `CodingConventionsTest.kt` runs `assertLaunchLatchConventions()`, `assertClassBodyOrder()`,
    `assertNoCommonUtilsTypeExtensions()`, `assertNoMockedOwnTypes()`,
    `assertStorageCalls()` (a new storage call fails until it is listed, after a decision about the backup) and
    `assertHiltTestRuleConventions(requireCloseRuleOnPlainHiltApplicationTests = true)`.
  - The launch latch rule bans raw activity launches and result registration by name, and a `show`/`showNow` call
    whose receiver is not `Snackbar`, `Toast`, `PopupMenu`, `TipPopup` or a `FragmentTransaction` named
    `*transaction`. Launch through `singleLaunchActivity`, `popOverOrStartActivity` or
    `registerForSingleLaunchResult`;
    wrap taps in the input helpers (`onSingleLaunchClick`, `singleLaunchMenuItem`, `onSingleLaunchItemSelected`,
    `singleLaunchSuspending`); show dialogs with `showOnce(tag)`.
    `popOverOrStartActivity` opens a One UI pop-over on a One UI device whose launching activity has a smallest
    width of at least 600dp, and a plain start otherwise.
  - Every `@HiltAndroidTest` declares exactly one `@get:Rule(order = 0) val hiltRule = HiltTestRule(this)`, ordered
    before every other rule, and no raw `HiltAndroidRule`. `HiltTestRule` (common-utils testFixtures) runs
    `HiltAndroidRule`, exposes `inject()` and closes every resource registered with `HiltTestRule.closeAfterTest`, such
    as the in-memory `AppDatabase` that `TestPersistenceModule` builds. A class whose `@Config` sets
    `application = HiltTestApplication::class` without `@HiltAndroidTest`, such as an early-entry-point test, declares
    `@get:Rule val closeTestResources = HiltTestRule.closeResourcesRule()` instead.
  - Runs as part of `./gradlew test`.
- **Dependency analysis** — `./gradlew buildHealth` runs in the `check-formatting` CI job. It fails on unused
  dependencies, incorrect configurations and unused annotation processors; other advice warns, except "used transitive
  dependencies" (ignored: a version-less declaration of a transitive artifact protects nothing, so the catalog has none).
  The `android-root` plugin configures one bundle, `leakcanary`: it names the primary and the two transitive internals
  the report lists, and it silences the "debugRuntimeOnly" advice for the `debugImplementation` leakcanary line.
  Report: `build/reports/dependency-analysis/build-health-report.txt`.

**ktlint rule overrides** — two rules disabled in `.editorconfig` to match
community practice (NowInAndroid, Pokedex both use the inline form):

- `ktlint_standard_annotation = disabled` — ktlint 1.7+ moves `@Inject`
  before `constructor` onto its own continuation line, doubly-indenting
  the class body (8 sp instead of 4 sp).
- `ktlint_standard_class-signature = disabled` — in ktlint 1.7+, both
  rules together enforce the split form; disabling only `annotation` is
  insufficient.

## Robolectric + JUnit 5

Tests are Kotest specs on the JUnit 5 platform (see `ArchitectureTest.kt`), except Robolectric tests
(`@RunWith(RobolectricTestRunner::class)`) and the repository contract tests, which are JUnit 4 classes run by
`junit-vintage-engine`.

Hung unit tests in CI: the `local-tests` step "Run local tests" has a 12-minute step timeout. Robolectric downloads the Android
framework jars it needs into `~/.m2` on the first run on a machine, and on every CI run because CI has no `~/.m2` cache.
If a download stalls, the step fails at 12 minutes and a rerun retries it. The failure uploads still run; a job-level cancel skips them.

## Test Doubles

Tests run real use cases over fakes in `src/test`: `FakeSudokusRepository` (in-memory rows with the DAO orderings, recorded
saves and deletions, suspend hooks to gate reads and writes), `FakeSudokuDocuments`, `FakeSudokuShareFiles`,
`FakeDailyNotifications`, `FakeGamesSignIn`, `FakePlayGamesIntentProvider` and `FakePlayGamesSyncApplier`; the in-app review is common-utils' `InAppReview`, bound by the `CommonUtilsInAppReviewModule` that
`di/InAppReviewModule.kt` includes, and replaced by its `FakeInAppReview`.
`SudokusRepositoryContract` runs the same behavior tests over Room and the fake. Each `Default*` boundary has its own
Robolectric or `mockkStatic(PlayGames::class)` test. MockK stays for `Uri` values, the Play Games statics and the `mockkStatic(DeviceInfo::class)` One UI check.

## Settings in Tests

Tests never mock settings: every test uses the real `UserSettings` over an isolated, empty
store, so defaults come from `UserSettings`'s own production delegates — no duplicated default
values, no manual reset helpers, no per-field mock stubs.

The only canonical way to get a fresh store in a test is `freshTestPreferences()` — published by
common-utils from `common-utils-app/src/testFixtures` (`testImplementation(testFixtures(libs.common.utils.app))` /
`androidTestImplementation(testFixtures(libs.common.utils.app))`). It returns a UUID-named
`SharedPreferences` file, fresh by construction. Test code never calls
`getSharedPreferences(...)` or `PreferenceManager.getDefaultSharedPreferences(...)` directly.

- **`TestSettingsModule`** — `app/src/testFixtures/java/de/lemke/sudoku/TestSettingsModule.kt` —
  `@TestInstallIn`-replaces the production settings module with `UserSettings` over
  `freshTestPreferences(context)`, visible to both `src/test` and `src/androidTest` via AGP's
  testFixtures source set.
- **`TestCoroutinesModule`** — `app/src/testFixtures/java/de/lemke/sudoku/TestCoroutinesModule.kt` — replaces
  `AppCoroutinesModule` with an unconfined default dispatcher and application scope, for the early-entry-point graph too. `TestDispatchers` holds the redirectable `@DefaultDispatcher` and `@IoDispatcher`.
- **`TestPersistenceModule`** — `app/src/testFixtures/java/de/lemke/sudoku/TestPersistenceModule.kt`
  — replaces the production Room module with an in-memory database for the same reason.
- **`TestFixturesModuleInstallationTest`** exists on both sides
  (`app/src/test/java/de/lemke/sudoku/` and `app/src/androidTest/java/de/lemke/sudoku/`) as a
  permanent regression guard: each asserts an injected settings write never lands in production
  `SharedPreferences`, so if Hilt's KSP aggregation ever silently drops these modules for either
  consumer, that test turns red instead of failing silently.
