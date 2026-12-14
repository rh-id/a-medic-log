# a-medic-log

![Languages](https://img.shields.io/github/languages/top/rh-id/a-medic-log)
![Downloads](https://img.shields.io/github/downloads/rh-id/a-medic-log/total)
![GitHub release (by tag)](https://img.shields.io/github/downloads/rh-id/a-medic-log/latest/total)
![Release](https://img.shields.io/github/v/release/rh-id/a-medic-log)
![Android CI](https://github.com/rh-id/a-medic-log/actions/workflows/gradlew-build.yml/badge.svg)
![Release Build](https://github.com/rh-id/a-medic-log/actions/workflows/android-release.yml/badge.svg)
![Emulator Test](https://github.com/rh-id/a-medic-log/actions/workflows/android-emulator-test.yml/badge.svg)

A simple and easy to use personal medical notes app.

This project is intended as a demo app for [a-navigator](https://github.com/rh-id/a-navigator) and [a-provider](https://github.com/rh-id/a-provider) library usage.
The app works as a production app even though it is a demo app.

## Features

- **Medical Notes** - Easily add and manage your medical notes with date tracking
- **Multiple Profiles** - Keep track of elderly and family members' medical history
- **Medicine Tracking** - Add medicine information with detailed descriptions
- **Medicines page** - Per-profile overview of all medicines reachable from the drawer as "Medicines": medicines sharing a name are grouped with reminder on/off counts, last intake and a 7-day adherence stat per row; each row opens the medicine detail, its intake history, and the note it belongs to; medicines are still created from medical notes (v1 is view and manage only)
- **Medicine Reminders** - Set up notifications to remind you to take medicine, with a snooze action available directly on reminders; on Android 13+ the notification permission is requested in-app (rationale dialog first) and can be reviewed or recovered any time from Settings
- **Medicine Intake History** - Log and review past medicine intakes
- **Adherence Report** - 7/30-day adherence report with missed-dose tracking: a dose counts as taken when an intake is logged within ±3 hours of its scheduled time (matching works across midnight), and as-needed intakes are reported separately as extra doses
- **App Lock** - Optionally require fingerprint, face, or your screen lock (PIN, pattern or password) to open the app
- **Note Attachments** - Attach files and images to your notes
- **Export & Import** - Export all or selected profiles to a ZIP archive (JSON + attachment images), import profiles from an export file, export a profile to an Excel spreadsheet (XLSX, Android 8+) or a ZIP of CSV files on older versions
- **In-app License Viewer** - Open-source licenses page generated at build time from actual app dependencies
- **Note Tags** - Tag your notes for better organization
- **Search** - Search through your notes and profiles
- **Dark/Light Mode** - Support for both dark mode and light mode themes
- **Multi-language** - Available in English, German, French, Italian, Indonesian, Estonian, Icelandic, Norwegian (Bokmål & Nynorsk), and Romansh

## Data Privacy and Transfer

All app data — including the health database and note attachments — is excluded from Android Auto Backup (Google Drive) and from Android 12+ device-to-device transfers. Your data stays on the device unless you explicitly share or export it.

To move data between devices, use the app's **Export & Import** feature (see Features above): export profiles to a ZIP archive and import them on the other device.

In-app settings (e.g., theme, app lock) are not carried over between devices either, since they are also excluded from backup.

The home screen may show a dismissible card suggesting the companion app Personal Stuff: the check whether it is installed runs on-device only (the app has no INTERNET permission), and a dismissed card re-appears at most every 14 days.

## Tech Stack

| Component | Detail |
|---|---|
| Language | Java 17 |
| Min SDK | 21 (Android 5.0) |
| Target SDK | 37 (Android 17) |
| Compile SDK | 37 |
| Build System | Gradle 9.4.1 (AGP 9.2.1) |
| Architecture | Single-Activity + StatefulView |
| Navigation | [a-navigator](https://github.com/rh-id/a-navigator) |
| Dependency Injection | [a-provider](https://github.com/rh-id/a-provider) |
| Database | Room 2.7.2 (SQLite) |
| Reactive | RxJava 3.1.12 / RxAndroid 3.0.2 |
| Background Work | WorkManager 2.10.5 |
| Biometric | androidx.biometric 1.1.0 |
| UI | Material Components 1.13.0, PhotoView |
| Desugaring | coreLibraryDesugaring (desugar_jdk_libs 2.1.5) |
| Spreadsheets | [a-poi-spreadsheet](https://github.com/rh-id/a-poi-spreadsheet) |

## Project Structure

The app uses a-navigator framework as navigator and StatefulView as base structure,
combined with a-provider library for service locator,
and finally RxAndroid to handle UI use cases.

The project is divided into two main modules:
*   `app`: Contains the UI logic, navigation, dependency injection wiring, and business logic implementation.
*   `base`: Contains the Data Layer (Room Entities, DAOs), Repositories, and basic domain models.

### Key Components & Technical Detail

#### 1. Dependency Injection (`a-provider`)
The app utilizes a hierarchical provider structure to manage dependency scopes effectively:
*   **Global Scope (`AppProviderModule`):**
    *   Lifecycle: Bound to `MainApplication`.
    *   Components: `AppDatabase`, `WorkManager`, `Notifiers` (Singleton), `ScheduledExecutorService`.
*   **Activity Scope (`ActivityProvider`):**
    *   Lifecycle: Bound to `MainActivity`. Created via `Provider.createNestedProvider`.
    *   Components: `AppNotificationHandler` (UI-specific logic), `INavigator` (Context-aware).
*   **View Scope (`StatefulViewProvider`):**
    *   Lifecycle: Transient/Pooled.
    *   Usage: Provides dependencies needed strictly for View rendering or local logic.

#### 2. Navigation (`a-navigator`)
*   **Single Activity:** `MainActivity` acts as the container.
*   **StatefulView:** All pages (e.g., `HomePage`, `NotesPage`) extend `StatefulView`.
*   **Configuration:** `NavConfiguration` maps String routes (e.g., `/home`) to `StatefulViewFactory` implementations.
*   **Back Stack:** `Navigator` manages the stack of views. `onBackPressed` is intercepted and delegated to the Navigator.

#### 3. Reactive Lifecycle Management
*   **RxJava3 / RxAndroid:** Used for all asynchronous operations and event handling.
*   **RxDisposer:** A custom helper class that manages `Disposable` objects.
    *   It is provided via DI and linked to the lifecycle of the Provider/Component.
    *   When a `StatefulView` is disposed, its associated Provider (and thus `RxDisposer`) cleans up all active subscriptions, preventing memory leaks.

#### 4. Reminder Notifications
*   **AndroidNotification:** Room table that tracks posted reminder notifications so they can be cancelled/updated.

#### 5. Notification Permission (Android 13+)
*   **NotificationPermissionGate:** Pure, unit-tested decision logic for when to ask, plus asked-flag persistence (persist-on-fire) and the contextual-ask helpers used by reminder pages.
*   **NotificationPermissionController:** Per-activity launch-flow orchestration — defers the ask until the navigator settles on the home route (app-lock safe), shows the rationale dialog, and fires the system request on confirm.

### Architecture Diagram

```mermaid
graph TD
    subgraph "Base Module"
        DB[(Room Database)]
        DAO[DAOs]
        Entity[Entities]
    end

    subgraph "App Module"
        subgraph "DI Layer"
            AppProv[AppProvider]
            ActProv[ActivityProvider]
            CmdProv[CommandProvider]
        end

        subgraph "UI Layer"
            Act[MainActivity]
            Nav[Navigator]
            View["StatefulView (Page)"]
        end

        subgraph "Logic Layer"
            Cmd["Command (Business Logic)"]
            Notif["Notifier (Event Bus)"]
        end
    end

    AppProv --> ActProv
    Act --> ActProv
    ActProv --> Nav
    Nav --> View
    View -->|Injects| CmdProv
    CmdProv -->|Creates| Cmd
    Cmd -->|Updates| DAO
    DAO -->|Persists| DB
    Cmd -->|Triggers| Notif
    Notif -->|Emits to| View
```

## Workflow & Logic Flow

### 1. Command Execution Pattern (Business Logic)
The app strictly separates UI from Data Logic using the **Command Pattern**.

1.  **UI Action:** User performs an action (e.g., "Save Note").
2.  **Command Creation:** View requests a Command instance (e.g., `UpdateNoteCmd`) from `CommandProvider`.
3.  **Execution:** Command runs on a background thread (`ExecutorService`).
4.  **Persistence:** Command calls `NoteDao` to write to SQLite.
5.  **Notification:** Upon success, Command calls `NoteChangeNotifier`.
6.  **Reaction:** The Notifier emits an event. Active Views listening to this notifier (via `RxDisposer`) update their state.

#### Sequence Diagram

```mermaid
sequenceDiagram
    participant User
    participant View as StatefulView
    participant Cmd as Command
    participant DB as AppDatabase
    participant Bus as Notifier

    User->>View: Click Save
    View->>Cmd: Execute(Data)
    activate Cmd
    Cmd->>DB: Insert/Update
    DB-->>Cmd: Success
    Cmd->>Bus: notifyChanged(Data)
    deactivate Cmd
    Bus-->>View: onNext(Data)
    View->>View: updateUI()
```

### 2. Domain Model Relationships
The domain follows a strict hierarchy rooted in the **Profile**.

*   **Profile:** Top-level entity. Represents a person.
*   **Note:** Medical entry. **Belongs to** a Profile.
*   **Medicine:** Medication details. **Belongs to** a Note.
*   **MedicineReminder:** Schedule config. **Belongs to** a Medicine.
*   **MedicineDoseOccurrence:** Expected-dose snapshot. Generated from a MedicineReminder; occurrences in the past are immutable.
*   **MedicineIntake:** History log. **Belongs to** a Medicine.

#### Entity Relationship Diagram

```mermaid
erDiagram
    PROFILE ||--o{ NOTE : has
    NOTE ||--o{ MEDICINE : contains
    NOTE ||--o{ NOTE_ATTACHMENT : has
    MEDICINE ||--o{ MEDICINE_REMINDER : schedules
    MEDICINE ||--o{ MEDICINE_INTAKE : history
    MEDICINE ||--o{ MEDICINE_DOSE_OCCURRENCE : expects
    MEDICINE_REMINDER ||--o{ MEDICINE_DOSE_OCCURRENCE : generates
    NOTE ||--o{ NOTE_TAG : "tagged-with"
```

Deleting a **Profile** or a **Note** permanently deletes all records owned by it — every foreign key uses `ON DELETE CASCADE` (a profile takes its notes, medicines, reminders, intake records, attachments and tags with it; a note takes its medicines, reminders, intake records, attachments and tags). Deleting a **Medicine** likewise destroys its reminders, its dose-occurrence history and its entire intake history. Because these deletions are destructive and irreversible, the delete confirmation dialog communicates the affected record counts before deletion (e.g. "Delete note? This will also delete: 2 medicines · 3 reminders · 8 attachments · 84 intake records").

## How Reminders Work

For each enabled reminder, the app schedules one exact Android alarm via `MedicineReminderAlarmScheduler` (an `AlarmManager.setAlarmClock` ladder per API level — no fallback to inexact APIs). `MedicineReminderEventHandler` re-schedules alarms whenever a reminder changes, after a reboot, and after permission changes; legacy WorkManager-based reminders are migrated to exact alarms once, automatically. From the notification the user can log a medicine intake or disable the reminder directly.

### Dose occurrence tracking (adherence history)

Expected doses are snapshotted: `MedicineRepository` records every scheduled dose in the `medicine_dose_occurrence` table as reminders are created or changed — incrementally, idempotently, up to end of today. Disabling, editing, or deleting a reminder only truncates *future* occurrences — past ones are immutable, so the adherence report never rewrites history, and a reminder's disabled period produces no expected doses.

### How adherence is calculated

The report pairs each expected dose with the intakes logged for the same medicine: an intake within ±3 hours of the scheduled time counts the dose as **taken** (matching runs over the whole range, so a 23:00 dose taken at 01:00 still counts), otherwise the dose is **missed**. Intakes that match no expected dose — as-needed/PRN use — are shown as **extra** and never change the percentage. The ±3-hour window is a fixed, documented constant.

**Adherence is logged adherence, not confirmation of ingestion.** Taken/missed/extra are derived from the dose diary the user records in the app; there is no independent verification that a medicine was actually swallowed. The month grid and year heatmap make the same distinction: a day whose due dose is still inside its ±3-hour window with no intake yet is shown as *in progress* (neutral), not as confirmed taken or missed.

### Adherence calendar

The Adherence page also offers a month grid (tap a day for the per-medicine expected-vs-taken breakdown with scheduled and logged times). A day is **partial** when it has both a taken and a missed dose; extra (as-needed) intakes are a separate annotation and never drive the day's colour. Month navigation supports previous/next, a month picker and a Today shortcut, backed by a year of per-day data so navigating months is instant. The calendar and the day detail are computed from one full-range calculation, so cross-midnight matches and boundary extras are explained identically in both views.

### Notification permission (Android 13+)

From Android 13, posting reminders requires the `POST_NOTIFICATIONS` runtime permission. The app handles it without ever blocking a save: an in-app rationale dialog explains the request before the system dialog appears (offered once per app start until confirmed; the system dialog itself fires at most once per install). Saving a new reminder or re-enabling one asks contextually while Android still allows it. A **Settings → Notifications** row shows the current grant status and offers recovery (in-place re-request or a shortcut to the system notification settings). Internally, `NotificationPermissionGate` holds the pure, unit-tested decision logic and persists the asked-flag when the system dialog fires, while `NotificationPermissionController` owns the launch-time flow from `MainActivity`'s unlocked resume, deferring the dialog until navigation has settled on the home route.

## Building

### Prerequisites
- JDK 17
- Android SDK with Compile SDK 37
- An internet connection on first build (Gradle fetches dependency POMs to generate the licenses page)
- JitPack repository is required (already configured in settings.gradle)

### Build commands
```bash
./gradlew build              # Build debug and release APKs
./gradlew assembleDebug      # Build debug APK only
./gradlew assembleRelease    # Build release APK only
./gradlew test               # Run unit tests
./gradlew connectedCheck     # Run instrumented tests (requires device/emulator)
```

### Licenses page
The `generateLicenseHtml` Gradle task (from `gradle/license-html-generator.gradle`) resolves all external dependencies' POMs and generates `app/src/main/assets/licenses.html`, which is shown in the in-app licenses page. It runs automatically before every build (`preBuild`). Per-artifact overrides live in `app/licenses.yml`. The generated file is committed to the repo.

### Release signing
Release signing is configured via environment variables: `SIGNING_KEY` (base64 keystore), `KEY_STORE_PASSWORD`, `ALIAS`, and `KEY_PASSWORD`. When `SIGNING_KEY` is not set, the release build is unsigned (this is how CI signs release APKs).

## CI/CD

The project uses GitHub Actions for continuous integration and deployment:

| Workflow | Trigger | Description |
|---|---|---|
| **Android CI** | Push/PR to `master` | Builds the project with Gradle |
| **Android Emulator Test** | Push/PR to `master` | Runs instrumented tests on API 23, 26, 29, 31 & 36 emulators |
| **Android Release APKs** | Tag push (`v*`) | Builds signed debug and release APKs and creates a GitHub Release with the changelog from `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` |

The release body is produced automatically: a Gradle hook copies the fastlane changelog file for the current versionCode to `app/build/changelog.txt`, which the release workflow uses as the GitHub Release body.

## Screenshots
<img src="https://raw.githubusercontent.com/rh-id/a-medic-log/master/fastlane/metadata/android/en-US/images/featureGraphic.png" width="1024"/>

<img src="https://raw.githubusercontent.com/rh-id/a-medic-log/master/fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" height="512"/>
<img src="https://raw.githubusercontent.com/rh-id/a-medic-log/master/fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" height="512"/>
<img src="https://raw.githubusercontent.com/rh-id/a-medic-log/master/fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" height="512"/>
<img src="https://raw.githubusercontent.com/rh-id/a-medic-log/master/fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" height="512"/>
<img src="https://raw.githubusercontent.com/rh-id/a-medic-log/master/fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" height="512"/>
<img src="https://raw.githubusercontent.com/rh-id/a-medic-log/master/fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" height="512"/>

## Support this project
Consider donation to support this project
<table>
  <tr>
    <td><a href="https://trakteer.id/rh-id">https://trakteer.id/rh-id</a></td>
  </tr>
</table>

## License

This project is licensed under the [GNU General Public License v3.0](LICENSE).