<div align="center">

<img src="img/Sudoku_squircle.png" width="120" alt="">

# Sudoku

Sudoku in One UI style, from 4×4 to 16×16.

<a href="https://play.google.com/store/apps/details?id=de.lemke.sudoku"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" height="80" alt="Get it on Google Play"></a>

[Download the APK](https://github.com/Lemkinator/Sudoku/releases/latest/download/app-release.apk) · [Website](https://www.leonard-lemke.com/apps/sudoku) · [Privacy policy](https://www.leonard-lemke.com/apps/sudoku/privacy-policy)

[![Release](https://img.shields.io/github/v/release/Lemkinator/Sudoku?label=release)](https://github.com/Lemkinator/Sudoku/releases) [![CI](https://img.shields.io/github/actions/workflow/status/Lemkinator/Sudoku/ci.yml?branch=main&label=CI)](https://github.com/Lemkinator/Sudoku/actions/workflows/ci.yml) [![Coverage](https://img.shields.io/codecov/c/github/Lemkinator/Sudoku?label=coverage)](https://codecov.io/gh/Lemkinator/Sudoku) [![CodeFactor](https://www.codefactor.io/repository/github/lemkinator/sudoku/badge)](https://www.codefactor.io/repository/github/lemkinator/sudoku)

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/main_default_dark.png">
  <img src="app/src/test/screenshots/main_default.png" width="150" alt="Start page">
</picture>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/sudoku_default_dark.png">
  <img src="app/src/test/screenshots/sudoku_default.png" width="150" alt="A game">
</picture>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/sudoku_level_default_dark.png">
  <img src="app/src/test/screenshots/sudoku_level_default.png" width="150" alt="Levels">
</picture>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/daily_sudoku_default_dark.png">
  <img src="app/src/test/screenshots/daily_sudoku_default.png" width="150" alt="Daily Sudoku">
</picture>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/settings_default_dark.png">
  <img src="app/src/test/screenshots/settings_default.png" width="150" alt="Settings">
</picture>

</div>

## What it does

- **Play** on 4×4, 9×9 and 16×16 boards, from very easy to expert.
- **Come back** for the daily Sudoku, or climb the levels.
- **Get hints that explain**, in normal games: where to look, which step is next, and why it is right.
- **Learn** the rules on a small board, and the strategies with examples.
- **Look back** at your history and statistics.
- **Compare** yourself with others through Play Games achievements and leaderboards.
- **Take your games along** to another phone with export and import.

English, German and Spanish, for phone and tablet.

## Report a problem

[Bug](https://github.com/Lemkinator/Sudoku/issues/new?template=bug_report.yml) · [Idea](https://github.com/Lemkinator/Sudoku/issues/new?template=feature_request.yml) · [Question](https://github.com/Lemkinator/Sudoku/discussions/new?category=q-a)

## Under the hood

| Part | Made with |
| --- | --- |
| Screens | Kotlin and Android Views with the [One UI design library](https://github.com/tribalfs/oneui-design), shared screens from [common-utils](https://github.com/Lemkinator/common-utils) |
| Board | One view that draws the whole board on a Canvas, with an entry for each cell in TalkBack |
| Puzzles | Own engine in plain Kotlin, the module [`engine`](engine) |
| Structure | `ui`, `domain` and `data` layers, ViewModels with StateFlow, Hilt, Room for the games |
| Tests | Kotest, Robolectric, screenshot tests with Roborazzi, architecture rules with Konsist |

<details>
<summary><b>How the engine makes a puzzle</b></summary>
<br>

1. It fills a board from a start number, the seed. The same seed gives the same puzzle on every phone, so the daily Sudoku and the levels are the same for everyone.
2. It takes numbers away until the number of givens for the difficulty is reached. A number only goes if the puzzle keeps exactly one solution.
3. It solves the puzzle like a person, step by step. The hardest step and the effort of all steps together decide the difficulty. If it is not the wanted one, the engine tries further puzzles until one fits, up to a fixed number of tries.

The same steps explain the hints.

</details>

<details>
<summary><b>Build it yourself</b></summary>
<br>

1. Install [Android Studio](https://developer.android.com/studio), which brings the Android SDK and a JDK. For builds in a terminal, set `ANDROID_HOME` to the SDK and `JAVA_HOME` to the JDK.
2. Create a GitHub [token](https://github.com/settings/tokens/new) with the scope `read:packages`, because the One UI design library and common-utils are on GitHub Packages.
3. Set your username and the token as `GH_USERNAME` and `GH_ACCESS_TOKEN` in the environment, or as `ghUsername` and `ghAccessToken` in `~/.gradle/gradle.properties`.
4. Connect a phone and run `./gradlew installDebug`. The debug app stands beside the released one.

The rules of the code are in [CLAUDE.md](CLAUDE.md).

</details>

## Stats

[![Last commit](https://img.shields.io/github/last-commit/Lemkinator/Sudoku)](https://github.com/Lemkinator/Sudoku/commits/) [![Open issues](https://img.shields.io/github/issues-raw/Lemkinator/Sudoku?label=open%20issues)](https://github.com/Lemkinator/Sudoku/issues) [![Open pull requests](https://img.shields.io/github/issues-pr-raw/Lemkinator/Sudoku?label=open%20pull%20requests)](https://github.com/Lemkinator/Sudoku/pulls) [![Contributors](https://img.shields.io/github/contributors/Lemkinator/Sudoku)](https://github.com/Lemkinator/Sudoku/graphs/contributors) [![Repository size](https://img.shields.io/github/repo-size/Lemkinator/Sudoku)](https://github.com/Lemkinator/Sudoku) [![Lines of code](https://sloc.xyz/github/Lemkinator/Sudoku)](https://github.com/Lemkinator/Sudoku) [![Website](https://img.shields.io/website?down_color=red&down_message=offline&up_color=blue&up_message=online&url=https%3A%2F%2Fwww.leonard-lemke.com)](https://www.leonard-lemke.com/rr)

![Activity of the last 30 days](https://repobeats.axiom.co/api/embed/ace7ee90c7918c86461166d4cff24dee1212a7ca.svg)

<a href="https://codecov.io/gh/Lemkinator/Sudoku"><img src="https://codecov.io/gh/Lemkinator/Sudoku/graphs/sunburst.svg" width="260" alt="Coverage per file"></a>&nbsp;
<a href="https://www.star-history.com/?repos=Lemkinator%2FSudoku&type=date&legend=top-left">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=Lemkinator/Sudoku&type=date&theme=dark&legend=top-left">
    <img src="https://api.star-history.com/chart?repos=Lemkinator/Sudoku&type=date&legend=top-left" width="480" alt="Star history">
  </picture>
</a>

## Credits and license

Thanks to tribalfs for the design library.

[Apache License 2.0](LICENSE)
