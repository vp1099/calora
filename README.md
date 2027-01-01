# Calora

**Calora** is a personal Android health and nutrition tracker built with Kotlin, Jetpack Compose, and Material Design 3. It helps you log daily meals, workouts, and body weight, scan packaged food labels or meal plates using the camera, sync workouts automatically from a Pixel Watch via Health Connect, calculate region-aware BMI guidance, and receive random daily weight check-in notifications.

---

## Features

### 1. Daily Calorie & Macro Tracking (`Today`)
- Tracks **intake**, **workout burn**, **net calories**, and remaining budget against your daily goal.
- Macro breakdown strip for **protein**, **carbs**, and **fat** grams.
- Interactive 7-day quick date strip and day-shift navigation to view or backfill any day.
- Meals are grouped by **Breakfast**, **Lunch**, **Dinner**, and **Snack** with full add, edit, and delete support.
- AI-assisted food and workout calculation from plain-language descriptions via **Firebase AI Logic** (no client-side API key required).

### 2. Camera Food & Label Scanner (`FoodScannerSheet`)
- **Packet / Label Mode**: Capture or pick a photo of a nutrition facts panel and ingredients list. Calora extracts per-100g nutrition values (calories, protein, carbs, fat, fiber, sugar, sodium) plus an ingredients summary, then asks how many grams you ate to scale calories and macros accurately.
- **Plate / Meal Mode**: Capture or pick a photo of a food plate or bowl. Calora identifies visible items, estimates portion sizes and calories, and lets you adjust each item's quantity multiplier before saving.
- Uses the Android **Photo Picker** for gallery selection (no broad storage permissions required) and a `FileProvider` with EXIF rotation handling for camera captures.

### 3. Regional BMI Assessment & Guidance
- Captures **age**, **height** (`cm` or `ft / in`), **weight** (`kg`), and **country**.
- Automatically applies regional cutoffs:
  - **WHO Asian / Indian Guideline** (healthy range: `18.5–22.9`) for South/East/Southeast Asian countries.
  - **WHO Global Standard** (healthy range: `18.5–24.9`) for other regions.
- Shows BMI score, health category (`Underweight`, `Healthy`, `Overweight`, `Obese`), healthy weight range in `kg`, age-specific notes, and actionable calorie/activity suggestions.
- Prompts first-time users automatically until body metrics are complete, and updates live whenever a newer weight is logged.

### 4. Pixel Watch & Health Connect Sync
- Reads exercise sessions, active calories burned, and total calories burned from **Health Connect** (`androidx.health.connect:connect-client:1.1.0`), including workouts synced from Pixel Watch and Fitbit.
- Includes `PermissionsRationaleActivity` and the Android 14+ `ViewPermissionUsageActivity` alias so Health Connect permissions work properly on Pixel 7 and newer Android devices.
- **Automatic Sync**: Automatically checks for new watch workouts on app launch and resume (`ON_RESUME`) with a 2-minute cooldown, in-session deduplication, and an `auto_sync_enabled` toggle (defaults to `true`) inside the Watch Sync sheet.
- **Manual Sync**: Browse recent workouts (configurable lookback window), preview which ones are already imported, and batch-import selected sessions.

### 5. Daily Weight Tracking, Random Nudges & Trend Graphs
- **Weight Check-In Sheet (`LogWeightSheet`)**: Available from the **Today**, **History**, and **Goals** tabs. Includes a numeric `kg` input, `−0.5 / −0.1 / +0.1 / +0.5` steppers, date selector for backfilling, optional notes, live delta vs. the previous log, and recent entry history with delete support.
- Logging a weight for today (or the latest logged date) automatically updates `users/{userId}.weightKg` so BMI and workout burn calculations stay current.
- **Random Daily Notification Nudges (`WeightReminderScheduler` / `WeightReminderReceiver`)**:
  - Schedules one reminder per day at a random minute inside your chosen waking window:
    - **Morning** (`7–11 AM`)
    - **Daytime** (`8 AM–8 PM`)
    - **Evening** (`5–9 PM`)
    - **All Day** (`7 AM–10 PM`)
  - Uses battery-friendly `AlarmManager.setAndAllowWhileIdle` (no exact-alarm permissions needed).
  - Reschedules automatically across reboots, time changes, and timezone changes.
  - Logging today's weight pushes any remaining nudge for today to a random time tomorrow.
  - Tapping a nudge opens Calora directly to the **Weight Check-In** sheet (`EXTRA_OPEN_WEIGHT_LOG`).
  - Includes a **Send test nudge** button in the sheet to verify notifications immediately.
- **Interactive Weight Trend Graph (`WeightTrendCard`)**:
  - Switch between **Daily**, **Weekly**, **Monthly**, and **Yearly** aggregations.
  - Displays KPI tiles for **Latest**, **Change**, and **Min–Max** range.
  - Tap any point on the Compose `Canvas` line/area chart to inspect exact date/period details and entry counts.
  - Overlays a shaded **Healthy BMI range band** when height and country metrics are configured.

### 6. History & Goals
- **History (`HistoryScreen`)**: Summary KPIs (Avg Net, Avg Burn, Streak), `7D / 14D / 30D` net calorie vs. goal bar chart, the interactive **Weight Trend Graph**, and a chronological archive of tracked days (tap any day to jump to it).
- **Goals (`GoalsScreen`)**: Manage display name, daily net calorie target (with quick presets), age, weight, height, country, live BMI preview, quick access to weight logging/nudges and Pixel Watch sync, and Google sign-out.

---

## Tech Stack & Versions

| Area | Technology / Version |
| --- | --- |
| **Language** | Kotlin `2.4.21` |
| **UI Framework** | Jetpack Compose (`compose-bom:2026.06.01`), Material 3 |
| **Architecture** | MVVM with `ViewModel`, `StateFlow`, `collectAsStateWithLifecycle` |
| **Navigation** | Navigation Compose `2.8.9` (adaptive `NavigationBar` / `NavigationRail`) |
| **Build Toolchain** | AGP `9.1.1`, Gradle Kotlin DSL, KSP `2.3.14` |
| **SDK Levels** | `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36` |
| **Java Compatibility** | Java 11 |
| **Backend & Cloud** | Firebase BOM `35.1.0` — Auth, Cloud Firestore, AI Logic (`Firebase.ai`), App Check |
| **Authentication** | Google Sign-In via Jetpack Credential Manager `1.5.0` & `googleid:1.1.1` |
| **Wearables / Health** | Android Health Connect `1.1.0` |
| **Image Loading** | Coil Compose `2.7.0` |
| **Concurrency** | Kotlin Coroutines `1.10.2` |
| **Testing** | JUnit 4, Robolectric `4.16.1`, Compose UI Test, Firebase Firestore Emulator (`firestore.test.js`) |

---

## App Configuration

- **App Name**: `Calora`
- **Application ID**: `com.aistudio.calora.nvktqr`
- **Namespace**: `com.example`
- **Version**: `1.0` (`versionCode = 1`)
- **Secrets**: Managed via the Secrets Gradle Plugin (`.env` / `.env.example`, `BuildConfig`). AI features run through Firebase AI Logic and App Check rather than a hardcoded Gemini API key.
- **Firebase App Check**: Configured at startup in `AppCheckInit.kt` before UI/Firebase operations (debug provider for debug builds, reCAPTCHA Enterprise for release).

---

## Permissions

Declared in `app/src/main/AndroidManifest.xml`:

| Permission | Purpose |
| --- | --- |
| `INTERNET` | Firebase Auth, Firestore sync, and Firebase AI Logic requests |
| `CAMERA` | Optional runtime permission to capture photos of nutrition labels and meal plates |
| `health.READ_EXERCISE` | Read workout sessions from Health Connect / Pixel Watch |
| `health.READ_ACTIVE_CALORIES_BURNED` | Read active calorie burn data from Health Connect |
| `health.READ_TOTAL_CALORIES_BURNED` | Read total calorie burn data from Health Connect |
| `POST_NOTIFICATIONS` | Runtime permission (Android 13+) for daily random weight check-in nudges |
| `RECEIVE_BOOT_COMPLETED` | Reschedule daily random weight reminders after device reboot |

Privacy-by-design choices:
- Uses the zero-permission Android Photo Picker instead of `READ_EXTERNAL_STORAGE` or `READ_MEDIA_IMAGES`.
- Uses `AlarmManager.setAndAllowWhileIdle` instead of `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM`.

---

## Data Model & Security Rules

Cloud Firestore uses a named database ID stored in `R.string.firestore_database_id`, with all records scoped strictly under the authenticated user's UID (documented in `firebase-blueprint.json` and enforced by `firestore.rules`):

- **`/users/{userId}` (`UserProfile`)**
  - `userId`, `dailyCalorieGoal` (500–10,000), `weightKg` (20–350), optional `age` (5–120), `heightCm` (50–260), `country`, `displayName`, server `createdAt` / `updatedAt`.
- **`/users/{userId}/food_entries/{entryId}` (`FoodEntry`)**
  - `userId`, `dateKey` (`YYYY-MM-DD`), `name`, `servingDescription`, `mealType` (`BREAKFAST`, `LUNCH`, `DINNER`, `SNACK`), `calories`, `proteinGrams`, `carbsGrams`, `fatGrams`, `aiEstimated`, server timestamps.
- **`/users/{userId}/workouts/{workoutId}` (`WorkoutEntry`)**
  - `userId`, `dateKey` (`YYYY-MM-DD`), `workoutType`, `durationMinutes` (1–720), `intensity` (`LOW`, `MODERATE`, `HIGH`), `caloriesBurned`, optional `notes`, `aiEstimated`, server timestamps.
- **`/users/{userId}/weight_entries/{entryId}` (`WeightEntry`)**
  - `userId`, `dateKey` (`YYYY-MM-DD`), `weightKg` (20–350), optional `note` (≤160 chars), server timestamps.

Security rules enforce:
- Default deny across all paths.
- Authenticated owner-only access (`request.auth.uid == userId`).
- Strict field allowlists, numeric/string bounds, valid `YYYY-MM-DD` date keys, and immutable `userId` / `createdAt` fields.
- Google Sign-In via Credential Manager is required; anonymous authentication is not used.

---

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts                     # Module config, SDK levels, dependencies, signing
│   └── src/main/
│       ├── AndroidManifest.xml              # Permissions, Health Connect rationale, FileProvider, receiver
│       └── java/com/example/
│           ├── AppCheckInit.kt              # Firebase App Check initialization
│           ├── MainActivity.kt              # Entry point, Auth state, weight nudge deep link
│           ├── PermissionsRationaleActivity.kt  # Health Connect privacy/permissions rationale
│           ├── auth/
│           │   └── GoogleAuthHelper.kt      # Credential Manager Google Sign-In & sign-out
│           ├── data/
│           │   ├── BmiCalculator.kt         # WHO Global & Asian-Pacific BMI calculations
│           │   ├── CaloraRepository.kt      # Firestore CRUD & snapshot Flow streams
│           │   ├── CalorieAiRepository.kt   # Firebase AI Logic prompts & JSON schemas
│           │   ├── FirestoreErrorHandler.kt # Structured Firestore error reporting
│           │   ├── HealthConnectSyncManager.kt  # Pixel Watch / Health Connect workout reader
│           │   ├── ImageUtils.kt            # Safe bitmap downscaling & EXIF orientation fix
│           │   └── Models.kt                # Firestore data classes, scan/sync DTOs, DateKeys
│           ├── notifications/
│           │   ├── WeightReminderReceiver.kt    # Alarm/boot/time broadcast receiver
│           │   └── WeightReminderScheduler.kt   # Random daily scheduling & notifications
│           ├── ui/
│           │   ├── components/
│           │   │   ├── BmiComponents.kt
│           │   │   ├── BodyMetricsSheet.kt
│           │   │   ├── CaloraComponents.kt
│           │   │   ├── FoodScannerResults.kt
│           │   │   ├── FoodScannerSheet.kt
│           │   │   ├── LogFoodSheet.kt
│           │   │   ├── LogWeightSheet.kt
│           │   │   ├── LogWorkoutSheet.kt
│           │   │   ├── WatchSyncSheet.kt
│           │   │   └── WeightTrendCard.kt
│           │   ├── navigation/
│           │   │   └── CaloraApp.kt         # Adaptive NavHost, sheets, auto-sync & reminder wiring
│           │   ├── screens/
│           │   │   ├── AuthScreen.kt
│           │   │   ├── GoalsScreen.kt
│           │   │   ├── HistoryScreen.kt
│           │   │   └── TodayScreen.kt
│           │   └── theme/
│           │       ├── Color.kt
│           │       ├── Theme.kt
│           │       └── Type.kt
│           └── viewmodel/
│               └── CaloraViewModel.kt       # Combined UI state & async actions
├── gradle/
│   └── libs.versions.toml                   # Version catalog
├── firebase-blueprint.json                  # Firestore schema blueprint
├── firebase.json                            # Firebase CLI emulator/rules config
├── firestore.rules                          # Zero-trust Firestore security rules
├── firestore.test.js                        # Firestore rules unit tests
├── metadata.json                            # Platform app metadata
└── settings.gradle.kts
```

---

## Building & Testing

### Build Debug APK
```bash
./gradlew assembleDebug
```

### Run Android Unit Tests (JVM / Robolectric)
```bash
./gradlew :app:testDebugUnitTest
```

### Test Firestore Security Rules Locally
Start the Firestore emulator on port `8085` and run the Node test suite covering unauthenticated access, owner CRUD, bounds validation, and cross-user isolation for profiles, food entries, workouts, and weight entries:
```bash
firebase emulators:start --only firestore --project test-project --config firebase.json
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

### On-Device Notes (Pixel 7 / Android 14+)
- Built with stable `compileSdk = 36` / `targetSdk = 36` and `minSdk = 26`.
- Install **Health Connect** (built into Android 14+) and ensure your Pixel Watch / Fitbit app writes exercise and calorie data to Health Connect to enable automatic workout syncing.
- Grant **Notifications** when enabling daily random weight check-ins, and optionally tap **Send test nudge** inside the Weight Check-In sheet to confirm delivery.
