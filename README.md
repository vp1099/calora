# Calora

**Calora** is a personal Android health, nutrition, and fitness tracker built with Kotlin, Jetpack Compose, and Material Design 3. It helps you log daily meals, beverages, workouts, and body weight, scan packaged nutrition labels or meal plates with the camera, sync workouts, exact calories, workout steps, and extra non-workout steps automatically from a Pixel Watch via Health Connect, assess region-aware BMI, calculate BMR / daily base calorie burn (TDEE) with personalized weight-loss calorie targets, and receive random daily weight check-in notifications.

---

## Features

### 1. Daily Calorie, Macro & Beverage Tracking (`TodayScreen`)
- **Daily Calorie Summary**: Tracks **intake**, **workout burn**, **net calories** (`intake − burn`), and remaining budget against your daily calorie goal.
- **Macro Breakdown**: Shows daily **protein**, **carbs**, and **fat** totals in grams.
- **Date Navigation**: Interactive 7-day quick date strip plus day-shift arrows to browse or backfill any date.
- **Meal & Beverage Categories**: Entries are grouped across five categories with full add, edit, and delete support:
  - **Breakfast**, **Lunch**, **Dinner**, **Snack**, and **Beverage / Drink** (`MealType.DRINK`).
- **Beverage / Drink Support**:
  - Dedicated drink category with a distinct coffee/cup icon (`LocalCafe`) and amber badge tint on the Today dashboard.
  - Drink-tailored prompts and quick examples in `LogFoodSheet` (e.g., *"Iced oat latte"*, *"330ml orange juice"*) and manual entry fields labeled for beverage name and `ml` servings.
  - Scanner integration switches unit labels, prompts, and preset sizes to milliliters (`1 srv`, `200ml`, `250ml`, `330ml`, `500ml`) when scanning a drink.
- **AI-Assisted Logging (`CalorieAiRepository`)**: Describe foods, drinks, or workouts in plain language to calculate calories, macros, and burn via **Firebase AI Logic** (`Firebase.ai`)—no client-side API key required. Manual entry is also supported for both food/drinks and workouts.
- **Readable Synced Workout Notes**: Workout cards display up to two lines of notes so synced step counts and extra non-workout step breakdowns are visible right on the dashboard.

### 2. Camera Food & Label Scanner (`FoodScannerSheet` / `FoodScannerResults`)
- **Packet / Label Mode**: Capture or select a photo of a nutrition facts panel and ingredients list. Calora extracts per-100g nutrition values (calories, protein, carbs, fat, fiber, sugar, sodium) plus an ingredients summary, then asks how many **grams** (food) or **ml** (beverage/drink) you consumed to scale calories and macros accurately.
- **Plate / Meal Mode**: Capture or select a photo of a plate or bowl. Calora identifies visible items, estimates portion sizes and calories, and lets you adjust each item's quantity multiplier before saving.
- **Camera & Gallery Safety**: Uses `FileProvider` (`${applicationId}.fileprovider`) for camera captures, `ImageUtils` for safe two-pass downscaled bitmap decoding and EXIF orientation correction, and the zero-permission Android **Photo Picker** (`PickVisualMedia`) for gallery selection.

### 3. Regional BMI Assessment (`BmiCalculator` / `BmiComponents`)
- Captures **age**, **height** (`cm` or `ft / in`), **weight** (`kg`), and **country**.
- Automatically applies regional WHO guidelines:
  - **WHO Asian / Indian Guideline** (healthy range: `18.5–22.9`, overweight up to `24.9`) for South, East, and Southeast Asian countries.
  - **WHO Global Standard** (healthy range: `18.5–24.9`, overweight up to `29.9`) for other regions.
- Displays BMI score, category (`Underweight`, `Healthy`, `Overweight`, `Obese`), healthy weight range in `kg`, distance from the healthy range, age-specific notes (under 20 / 65+), and actionable calorie and activity guidance.
- Automatically prompts new users (or existing users missing required metrics including biological sex) via `BodyMetricsSheet` to complete their profile.

### 4. BMR, Daily Base Calorie Burn (TDEE) & Weight-Loss Target (`BmrCalculator` / `BmrComponents`)
- **Mifflin-St Jeor BMR Formula**:
  - **Male**: `(10 × weightKg) + (6.25 × heightCm) − (5 × age) + 5`
  - **Female**: `(10 × weightKg) + (6.25 × heightCm) − (5 × age) − 161`
- **Activity Level Multipliers (Daily Base Calorie Burn / TDEE = `BMR × multiplier`)**:
  | Activity Level | Description | Multiplier |
  | --- | --- | --- |
  | `Sedentary` | Desk job, little exercise | `1.2×` |
  | `Light` | Light activity 1–3 days/wk | `1.375×` |
  | `Moderate` | Exercise 3–5 days/wk | `1.55×` |
  | `Active` | Hard training 6–7 days/wk | `1.725×` |
- **Weight-Loss Goal & Pace Planner**:
  - Asks **how much weight to lose** (`0` to maintain up to `150 kg`, bounded so target weight stays `≥ 20 kg`), with quick presets: **Maintain (`0`)**, **`−2 kg`**, **`−5 kg`**, and **`−10 kg`**.
  - Asks preferred **weekly loss pace** (`0.1–1.5 kg/wk` allowed by schema), with quick chips: **`0.25`**, **`0.5`**, **`0.75`**, and **`1.0 kg/wk`** (calculated at `1 kg ≈ 7,700 kcal`).
  - Applies safe minimum daily calorie intake floors (**`1,500 kcal/day`** male, **`1,200 kcal/day`** female) with a clear notice when the floor activates and recalculates the actual daily deficit and **estimated timeline in weeks**.
- **Seamless Integration**:
  - **TodayScreen**: Displays `BmrStatusCard` (recommended daily target, resting BMR, base burn/TDEE, daily deficit, timeline, and safety-floor note) or `BmrSetupPromptCard` if setup is incomplete.
  - **GoalsScreen**: Lets you edit sex, activity level, weight to lose, and weekly pace with a live `BmrStatusCard` preview and a one-tap **"Use X kcal/day"** button that fills the daily calorie goal.
  - **BodyMetricsSheet**: Includes live BMR preview and an **"Apply as daily calorie goal"** switch (enabled by default).

### 5. Pixel Watch & Health Connect Sync (`HealthConnectSyncManager` / `WatchSyncSheet`)
- Reads **exercise sessions**, **active calories burned**, **total calories burned**, and **step counts** from Android **Health Connect** (`androidx.health.connect:connect-client:1.1.0`), covering workouts synced from Pixel Watch and Fitbit.
- **Accurate Origin-Filtered Calorie Resolution**:
  - Filters calorie reads strictly to the workout session's own `dataOrigin` first so other apps (e.g., Google Fit) cannot double-count or pollute totals.
  - Reads raw calorie intervals using a timeline sweep that prefers the most granular overlapping slices (even when a coarse hourly/daily summary shares the same start/end boundaries) and linearly prorates partial overlaps, falling back to origin-filtered `AggregateRequest` only when raw records are unavailable.
  - **Calorie Mode Toggle**: Persisted preference (`calora_watch_prefs` → `calorie_mode`) letting you choose **Watch total** (default—matches the Pixel Watch / Fitbit workout summary) or **Active only** (uses `ActiveCaloriesBurnedRecord`, or derives `Total − session BMR` when Fitbit omits active records). Both raw totals are shown on each workout row when available.
  - **In-Place Calorie & Step Updates**: Previously synced workouts whose calories or step counts changed show an update indicator (`Update old → new kcal` / `Add X steps`) and update the existing Firestore entry in place without duplicating it (exact token-boundary matching prevents substring collisions).
- **Workout Steps & Extra Non-Workout Steps**:
  - Attaches deduplicated, prorated step counts to each synced workout (`"X steps · Synced from ..."`).
  - Isolates **extra steps** taken *strictly outside* all merged workout windows for each day (`totalSteps − workoutSteps`, merging overlapping workouts so no step is double-counted or subtracted twice).
  - Calculates **net active walking calories only for those extra steps** (`0.72 kcal/kg/km`, stride length `0.414 × heightCm` or `0.76 m` default; minimum `100` extra steps and `1 kcal` threshold; duration estimated at `~100 steps/min`, clamped `1–720 min`) and logs/updates a single **`Extra Daily Steps`** entry per day in your workout log with its full breakdown (`"X extra steps · Y total − Z workout"`).
- **Graceful Steps Permission Upgrade**: Declares `PermissionsRationaleActivity` (updated to disclose read-only step access) and the Android 14+ `ViewPermissionUsageActivity` alias. Existing users who granted workout permissions previously can keep syncing workouts immediately and see an inline **Enable steps sync / Allow** banner in `WatchSyncSheet` to grant `READ_STEPS`.
- **Automatic Sync**: Checks for new watch workouts and extra daily steps on launch and app resume (`ON_RESUME`) with a **2-minute cooldown**, waits up to 15 minutes for fresh workouts without watch calories yet (avoiding premature MET estimates), upgrades earlier MET-estimated watch entries automatically when real watch calories arrive, backfills missing workout step notes, keeps each day's **`Extra Daily Steps`** entry updated as you walk, and includes an `auto_sync_enabled` toggle (defaults to `true`).
- **Manual Sync**: Choose a lookback window (`Today`, `7 days`, `14 days`, `30 days`), preview workouts and extra non-workout steps with already-synced and update detection, and batch-import or update selected entries atomically.

### 6. Daily Weight Tracking, Random Nudges & Trend Graphs
- **Weight Check-In Sheet (`LogWeightSheet`)**: Accessible from **Today**, **History**, and **Goals**. Includes numeric `kg` input, `−0.5 / −0.1 / +0.1 / +0.5` steppers, date selector for backfilling, optional notes (≤ 160 chars), live delta vs. the previous entry, and recent log history with delete support.
- Logging a weight for today (or the latest recorded date) automatically syncs `users/{userId}.weightKg` so BMI, BMR, TDEE, and workout burn estimates stay up to date.
- **Random Daily Notification Nudges (`WeightReminderScheduler` / `WeightReminderReceiver`)**:
  - Schedules one notification per day at a random minute within your chosen waking window:
    - **Morning** (`7–11 AM`)
    - **Daytime** (`8 AM–8 PM`, default)
    - **Evening** (`5–9 PM`)
    - **All Day** (`7 AM–10 PM`)
  - Uses battery-friendly `AlarmManager.setAndAllowWhileIdle` (no exact-alarm permissions required).
  - Reschedules automatically on `BOOT_COMPLETED`, `TIME_SET`, and `TIMEZONE_CHANGED`.
  - Logging today's weight automatically pushes any remaining nudge for today to a random time tomorrow.
  - Tapping a notification opens Calora directly to the **Weight Check-In** sheet (`EXTRA_OPEN_WEIGHT_LOG`).
  - Includes a **Send test nudge** button inside the sheet for instant verification.
- **Interactive Weight Trend Graph (`WeightTrendCard`)**:
  - Switch between **Daily**, **Weekly**, **Monthly**, and **Yearly** trend aggregations.
  - Displays KPI tiles for **Latest**, **Change**, and **Min–Max** range.
  - Tap any data point on the Compose `Canvas` line/area chart to inspect exact date/period values and entry counts.
  - Overlays a shaded **Healthy BMI range band** once height and country are configured.

### 7. History, Goals & Authentication
- **History (`HistoryScreen`)**: Summary KPIs (Avg Net, Avg Burn, Streak), `7D / 14D / 30D` net calorie vs. goal bar chart, interactive **Weight Trend Graph**, and a chronological archive of tracked days (tap any day to jump to it).
- **Goals (`GoalsScreen`)**: Manage display name, daily net calorie target (with quick presets), age, weight, height, country, biological sex, activity level, weight-to-lose goal, weekly pace, live BMI & BMR previews, one-tap calorie target application, weight check-in / reminder controls, Pixel Watch sync, and Google sign-out.
- **Authentication (`AuthScreen` / `GoogleAuthHelper`)**: Google Sign-In via Jetpack **Credential Manager** paired with Firebase Auth. Anonymous and email/password auth are not used.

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
| **Testing** | JUnit `4.13.2`, Robolectric `4.16.1`, Compose UI Test, Firebase Firestore Emulator (`firestore.test.js`) |

---

## App Configuration

- **App Name**: `Calora`
- **Application ID**: `com.aistudio.calora.nvktqr`
- **Namespace**: `com.example`
- **Version**: `1.0` (`versionCode = 1`)
- **Signing**: Debug builds use `debugConfig` (`debug.keystore`); release builds use `release` signing config driven by environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`).
- **Secrets**: Managed via the Secrets Gradle Plugin (`.env` / `.env.example`, `BuildConfig`). AI features run through Firebase AI Logic and App Check with no client-side Gemini API key.
- **Firebase App Check**: Initialized in `AppCheckInit.kt` before UI/Firebase operations (Debug provider for debug builds, reCAPTCHA Enterprise for release).

---

## Permissions

Declared in `app/src/main/AndroidManifest.xml`:

| Permission | Purpose |
| --- | --- |
| `INTERNET` | Firebase Auth, Cloud Firestore sync, and Firebase AI Logic requests |
| `CAMERA` | Optional runtime permission for capturing photos of nutrition labels and meal plates |
| `health.READ_EXERCISE` | Read workout sessions from Health Connect / Pixel Watch |
| `health.READ_ACTIVE_CALORIES_BURNED` | Read active calorie burn records from Health Connect |
| `health.READ_TOTAL_CALORIES_BURNED` | Read total calorie burn records from Health Connect |
| `health.READ_STEPS` | Read step counts to attach workout steps and calculate extra non-workout steps |
| `POST_NOTIFICATIONS` | Runtime permission (Android 13+) for daily random weight check-in nudges |
| `RECEIVE_BOOT_COMPLETED` | Reschedule daily random weight reminders after device reboot |

Privacy-by-design choices:
- Uses the zero-permission Android Photo Picker instead of `READ_EXTERNAL_STORAGE` or `READ_MEDIA_IMAGES`.
- Uses `AlarmManager.setAndAllowWhileIdle` instead of `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM`.

---

## Data Model & Security Rules

Cloud Firestore uses a named database ID stored in `R.string.firestore_database_id`, with all records strictly scoped under the authenticated user's UID (schema in `firebase-blueprint.json`, rules in `firestore.rules`):

- **`/users/{userId}` (`UserProfile`)**
  - Required: `userId`, `dailyCalorieGoal` (`500–10,000` int), `weightKg` (`20–350`), server `createdAt` / `updatedAt`.
  - Optional: `age` (`5–120` int), `heightCm` (`50–260`), `country` (`1–80` chars), `sex` (`MALE` | `FEMALE`), `activityLevel` (`SEDENTARY` | `LIGHT` | `MODERATE` | `ACTIVE`), `weightToLoseKg` (`0–150`), `weeklyLossPaceKg` (`0.1–1.5`), `displayName` (`≤ 100` chars).
- **`/users/{userId}/food_entries/{entryId}` (`FoodEntry`)**
  - `userId`, `dateKey` (`YYYY-MM-DD`), `name` (`1–140` chars), `servingDescription` (`≤ 120` chars), `mealType` (`BREAKFAST` | `LUNCH` | `DINNER` | `SNACK` | `DRINK`), `calories` (`0–15,000`), `proteinGrams` (`0–1,000`), `carbsGrams` (`0–2,000`), `fatGrams` (`0–1,000`), `aiEstimated` (bool), server timestamps.
- **`/users/{userId}/workouts/{workoutId}` (`WorkoutEntry`)**
  - `userId`, `dateKey` (`YYYY-MM-DD`), `workoutType` (`1–100` chars), `durationMinutes` (`1–720` int), `intensity` (`LOW` | `MODERATE` | `HIGH`), `caloriesBurned` (`0–10,000`), optional `notes` (`≤ 240` chars), `aiEstimated` (bool), server timestamps.
- **`/users/{userId}/weight_entries/{entryId}` (`WeightEntry`)**
  - `userId`, `dateKey` (`YYYY-MM-DD`), `weightKg` (`20–350`), optional `note` (`≤ 160` chars), server timestamps.

Security rules enforce:
- Global default deny across all unmatched paths.
- Authenticated owner-only access (`request.auth.uid == userId`) with no user listing (`allow list: if false` on `/users`) and no profile deletion.
- Strict field allowlists (`hasOnly` / `affectedKeys().hasOnly`), numeric/string bounds, `YYYY-MM-DD` date key regex, server timestamp validation (`ts <= request.time`), and immutable `userId` / `createdAt` fields.

---

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts                         # Module config, SDK levels, dependencies, signing
│   └── src/main/
│       ├── AndroidManifest.xml                  # Permissions, Health Connect rationale, FileProvider, receiver
│       └── java/com/example/
│           ├── AppCheckInit.kt                  # Firebase App Check initialization
│           ├── MainActivity.kt                  # Entry point, Auth state, weight nudge deep link
│           ├── PermissionsRationaleActivity.kt  # Health Connect privacy/permissions rationale
│           ├── auth/
│           │   └── GoogleAuthHelper.kt          # Credential Manager Google Sign-In & sign-out
│           ├── data/
│           │   ├── BmiCalculator.kt             # WHO Global & Asian-Pacific BMI calculations
│           │   ├── BmrCalculator.kt             # Mifflin-St Jeor BMR, TDEE & weight-loss target planner
│           │   ├── CaloraRepository.kt          # Firestore CRUD & snapshot Flow streams
│           │   ├── CalorieAiRepository.kt       # Firebase AI Logic prompts & JSON schemas
│           │   ├── FirestoreErrorHandler.kt     # Structured Firestore error reporting
│           │   ├── HealthConnectSyncManager.kt  # Health Connect workouts, exact calories & extra steps
│           │   ├── ImageUtils.kt                # Safe bitmap downscaling & EXIF orientation fix
│           │   └── Models.kt                    # Firestore data classes, scan/sync DTOs, DateKeys
│           ├── notifications/
│           │   ├── WeightReminderReceiver.kt    # Alarm/boot/time/timezone broadcast receiver
│           │   └── WeightReminderScheduler.kt   # Random daily scheduling & notifications
│           ├── ui/
│           │   ├── components/
│           │   │   ├── BmiComponents.kt
│           │   │   ├── BmrComponents.kt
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
│           │   │   └── CaloraApp.kt             # Adaptive NavHost, sheets, auto-sync & reminder wiring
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
│               └── CaloraViewModel.kt           # Combined UI state, BMI/BMR assessment & async actions
│       └── test/java/com/example/
│           └── HealthConnectCalorieTest.kt      # Unit tests for calorie/step proration & extra steps
├── gradle/
│   └── libs.versions.toml                       # Version catalog
├── firebase-blueprint.json                      # Firestore schema blueprint
├── firebase.json                                # Firebase CLI emulator/rules config
├── firestore.rules                              # Zero-trust Firestore security rules
├── firestore.test.js                            # Firestore rules unit tests (5 test suites)
├── metadata.json                                # Platform app metadata
├── README.md                                    # Project documentation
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

Run just the Health Connect calorie and step calculation suite (10 unit tests covering exact duplicate preference, partial-overlap linear proration, finer-slice priority over coarse blocks, Total/Active/BMR-subtracted modes, MET fallback, legacy workout matching, overlapping workout merging, extra non-workout step isolation, and stride-scaled net calories):
```bash
./gradlew :app:testDebugUnitTest --tests "com.example.HealthConnectCalorieTest"
```

### Test Firestore Security Rules Locally
Start the Firestore emulator on port `8085` and run the Node test suite covering unauthenticated denial, `UserProfile` bounds (including BMI & BMR fields) and immutability, food/drink entry CRUD, workout entry validation, weight entry bounds, and cross-user isolation:
```bash
firebase emulators:start --only firestore --project test-project --config firebase.json
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

### On-Device Notes (Pixel 7 / Android 14+)
- Built with stable `compileSdk = 36`, `targetSdk = 36`, and `minSdk = 26`.
- Open **Health Connect** (built into Android 14+) and ensure your Pixel Watch / Fitbit app writes **Exercise**, **Total/Active calories**, and **Steps** to Health Connect to enable full automatic syncing.
- If upgrading from an earlier build, open the **Watch Sync** sheet and tap **Allow** on the **Enable steps sync** banner to grant `READ_STEPS` for workout and extra non-workout steps.
- Grant **Notifications** when enabling daily random weight check-ins, and optionally tap **Send test nudge** inside the Weight Check-In sheet to confirm delivery.
- Existing users upgrading to the BMR release will be prompted once via the **Body Profile** sheet to add biological sex (and optional activity level / weight-loss goal) so BMR and daily calorie target guidance activate automatically.
