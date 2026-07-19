# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project overview

"Catatan Ide" (Ideaku) is an Android app (Kotlin + Jetpack Compose) for jotting down sudden ideas with categories, search, and local reminders/alarms. All UI text and user-facing strings are in Indonesian. It was scaffolded via Google AI Studio (see `metadata.json`, `assets/.aistudio/`) and declares a server-side Gemini AI capability, though no source code currently calls the Gemini/Firebase AI SDK — the `firebase-ai` dependency and `GEMINI_API_KEY` secret are wired up but unused by app logic today.

Single Gradle module: `app` (`namespace = "com.example"`, `applicationId = "com.aistudio.catatanide.pqtjky"`).

## Commands

All commands run from the repo root using the Gradle wrapper (generate one with `gradle wrapper` if `gradlew`/`gradlew.bat` is missing).

- Build debug APK: `./gradlew assembleDebug`
- Run local unit tests (JVM/Robolectric): `./gradlew testDebugUnitTest`
- Run a single unit test class: `./gradlew testDebugUnitTest --tests "com.example.ExampleRobolectricTest"`
- Run a single test method: `./gradlew testDebugUnitTest --tests "com.example.ExampleRobolectricTest.read string from context"`
- Run instrumented tests (needs emulator/device): `./gradlew connectedDebugAndroidTest`
- Update Roborazzi screenshot baselines: `./gradlew recordRoborazziDebug`
- Verify Roborazzi screenshots match baselines: `./gradlew verifyRoborazziDebug`
- Lint: `./gradlew lint`

## Local setup

- Create a `.env` file in the repo root with `GEMINI_API_KEY=<key>` (see `.env.example`). The Secrets Gradle Plugin (`app/build.gradle.kts`) injects it into `BuildConfig`.
- Release builds sign with `debug.keystore` via the `debugConfig` signing config assigned to the `debug` build type in `app/build.gradle.kts` — per the README this line should be removed before producing a real release build with a proper keystore (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` env vars).

## Architecture

Standard unidirectional-flow MVVM over Room, single Activity, no navigation library or DI framework:

- **`MainActivity`** — hosts Compose content, just calls `IdeaApp()` inside the app theme.
- **`ui/IdeaApp.kt`** — the entire UI: root scaffold, custom bottom nav (not `NavHost`, just a `currentScreen` string held in `remember`), search bar, category filter chips, idea list/cards, and the add/edit dialog (`AddEditIdeaDialog`). All screens live in this one file rather than being split into a navigation graph.
- **`ui/IdeaViewModel`** — owns all UI state as `StateFlow`s (`searchQuery`, `selectedCategory`, `filteredIdeas`, `categories`, dialog state) and combines them reactively with `combine`/`stateIn`. Categories are the default Indonesian list (`defaultCategories`) plus any distinct custom categories users have typed, derived live from `repository.allIdeas`. Constructed via `provideFactory(context)` (manual `ViewModelProvider.Factory`, no Hilt/Koin) which wires up `AppDatabase` → `IdeaRepository` → `IdeaViewModel`.
- **`data/model/Idea`** — Room `@Entity` (table `ideas`): title, content, category, timestamp, optional `reminderTime`, `isReminderActive`.
- **`data/dao/IdeaDao`** / **`data/database/AppDatabase`** — Room DAO and singleton DB (`catatan_ide_database`, `fallbackToDestructiveMigration()` — schema changes wipe local data, no migration path is maintained).
- **`data/repository/IdeaRepository`** — thin passthrough over the DAO exposing `allIdeas: Flow<List<Idea>>` plus suspend CRUD functions.
- **`reminder/ReminderManager`** — schedules/cancels exact alarms via `AlarmManager`, with fallbacks: `setExactAndAllowWhileIdle` when exact-alarm permission is available (Android 12+ checks `canScheduleExactAlarms()`), degrading to inexact `setAndAllowWhileIdle` otherwise, and catching `SecurityException` as a last resort.
- **`reminder/AlarmReceiver`** — `BroadcastReceiver` fired by the alarm; builds/shows the notification (creates the `catatan_ide_reminders` channel on Android O+) and deep-links back into `MainActivity` with `open_idea_id`.

Reminder lifecycle is coordinated from `IdeaViewModel`: every save cancels any existing alarm for that idea's id before optionally scheduling a new one, and `toggleReminderActive` schedules/cancels without touching the stored `reminderTime`.

## Testing conventions

- Plain JVM unit tests (`app/src/test`) use Robolectric (`@RunWith(RobolectricTestRunner::class)`, `@Config(sdk = [36])`) rather than requiring a device/emulator, including for Compose UI.
- `GreetingScreenshotTest` uses Roborazzi for Compose screenshot testing; baseline images live in `app/src/test/screenshots/`. Regenerate with `recordRoborazziDebug` after intentional UI changes, and run `verifyRoborazziDebug` to catch regressions.
- `app/src/androidTest` (`ExampleInstrumentedTest`) is the real on-device/emulator test source set — keep this distinct from the Robolectric tests in `src/test`.
- Interactive Compose elements use `Modifier.testTag(...)` (e.g. `add_idea_fab`, `search_input`, `idea_card_${id}`, `dialog_save_button`) for UI test targeting — reuse this convention for any new interactive elements.
