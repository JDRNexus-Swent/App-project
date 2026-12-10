<!-- Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com> -->

# 🎲 JDRNexus App

> A mobile-first hub for tabletop roleplaying campaigns: character sheets, lore, dice, maps and ambient sounds, all in one place.

## Overview

Running a tabletop RPG usually means juggling several tools: character sheets, lore notes, dice, a place to meet. **JDRNexus** brings them into one app, with a shared workspace for every campaign.

It is built for both **players and game masters (GMs)**. A user can belong to several campaigns; each campaign has its own shared workspace, and every user also has a private **personal space**.

## ✨ Features

- **Home**: your upcoming sessions, open adventures within 5 km, your recent groups, and quick access to the dice and the soundboard.
- **Personal space**: folders, character sheets, lore documents and images; sort, search, rename and delete them.
- **Campaigns**: create a group with a description, invite players with a 6-character code, see its members. The GM can edit the description, remove a player or delete the group; a player can leave it.
- **Shared campaign workspace**: share personal documents with a group, hide some from players ("secret GM" documents), and open them from the group workspace.
- **Game screens**: the GM runs the session (combat turns and initiative, NPCs, the group's documents); each player follows their character's health, stats and actions, and everyone sees the activity feed.
- **3D dice roller**: tap or shake the phone; a roll made from a game adds the character's stat modifier and is saved in the group's history.
- **Session planning and map**: the GM plans the next session at a place. The map shows your sessions and the public ones around you; open a game's details and join its group in one tap while seats are left.
- **Soundboard**: import mp3 files, arrange them in playlists and play ambient sounds during a session (stored on the device).
- **Profile**: username, bio, profile picture and activity counters (campaigns created, groups joined, files created).
- **Notifications**: an in-app inbox with a badge in the top bar, for example when a player joins your group; tapping one opens the related campaign.
- **Session reminders**: a phone notification one hour before your group's next session, also added to the in-app inbox.

## 📶 Offline mode

| Works offline | Needs a connection |
|---|---|
| Personal space: create folders, character sheets and lore, edit them, rename folders (synced when back online) | Deleting files and folders, uploading images |
| Dice rolls from Home, soundboard | Creating, joining or leaving a campaign, managing members |
| Group workspaces: the content already loaded stays visible | Sharing, unsharing or hiding documents in a group |
| | GM actions in a game, planning a session, the map and "Near you" on Home |

An offline banner is shown at the top of the screen, and each action that needs the server is disabled or refused with a short explanation.

## 🏗 Architecture

> [Architecture diagram (M3)](https://github.com/JDRNexus-Swent/App-project/wiki#architecture-diagram-m3)

The app follows **MVVM** with one-way data flow:

```
Compose screen  ──user actions──▶  ViewModel  ──calls──▶  Repository interface
      ▲                               │                          │
      └──── StateFlow<UiState> ───────┘                          ▼
                                                 Firebase / Room / Android implementation
```

- **Screens** (Jetpack Compose, Material 3) display a `UiState` and forward user actions. Each screen takes a ViewModel interface, so screen tests can use a fake.
- **ViewModels** hold the screen state in a `StateFlow` and depend only on **repository interfaces**, never on Firebase.
- **Repositories** do the data access and return `Result<T>` or a `Flow`. Firebase code lives only in their implementations (`…Firestore`, `…Firebase`).
- **Backend**: Firebase Authentication, Cloud Firestore (with offline persistence), Cloud Storage (images, profile pictures) and Cloud Functions (`functions/`, clean-up after a group is deleted). Access is enforced by security rules in `firebase/`.
- **Data model**: every file, folder and image is one document in a flat `documents` collection; a document's location in a group is a "placement". Details in [`DATA_ARCHITECTURE.md`](DATA_ARCHITECTURE.md).

Code is organised by feature under `app/src/main/java/com/github/se/jdrnexus/`:

| Package | Contents |
|---|---|
| `model/<feature>/` | Data classes, repository interfaces and implementations, pure logic |
| `ui/<feature>/` | Screens and their ViewModels |
| `ui/components/` | Composables shared by several screens (top/bottom bars, offline banner, folder cards) |
| `resources/C.kt` | Test tags |
| `MainActivity.kt` | Navigation graph and creation of ViewModels and repositories |

Tests mirror the same packages in `app/src/test/` (unit and Robolectric) and `app/src/androidTest/` (device and end-to-end).

## 🧩 Key components

| Feature | Screen(s) | ViewModel | Repository |
|---|---|---|---|
| Sign in / sign up | `SignInScreen`, `SignUpScreen` | `AuthViewModel` | `AuthRepository` (Firebase Auth: email, Google) |
| Home | `HomeScreen` (sections Upcoming sessions, Near you, Recent groups) | `AuthViewModel`, `GameManagementViewModel`, `NearYouViewModel` | `GroupRepository`, `MapRepository`, `RecentGroupsRepository` (on the device) |
| Personal space | `PersonalSpaceScreen` | `PersonalSpaceViewModel` | `WorkspaceRepository`, `ImageRepository` (delete with pictures) |
| Character and lore editor | `EditFileCharacter`, `EditFileLore` | `EditFileViewModel` | `WorkspaceRepository` (+ `JDRFileJsonCodec`) |
| Images | `ImageViewerScreen` | `ImageViewerViewModel` | `ImageRepository` (Storage) |
| Search | `DocumentSearchScreen` | `DocumentSearchViewModel` | `WorkspaceRepository` |
| Campaigns and invitations | `GameManagementScreen` | `GameManagementViewModel` | `GroupRepository` |
| Group members | `GroupManagementScreen` | `GroupManagementViewModel` | `GroupRepository` |
| Group workspace | `GroupWorkspaceScreen` | `GroupWorkspaceViewModel` | `GroupRepository`, `WorkspaceRepository` |
| Game (GM) | `GameScreenGM` | `GameViewModelGMViewModel` | `GameSessionRepository` |
| Game (player) | `GameScreenPlayer` | `GamePlayerViewModel` | `WorkspaceRepository`, `GroupRepository` |
| Dice | `DiceOfflineScreen` | `DiceViewModel` | `DiceRepository` |
| Session planning | `PlanSessionScreen` | `PlanSessionViewModel` | `PlannedSessionRepository` |
| Map | `MapScreen`, `GameDetailsDialog` (shared with Campaigns) | `MapViewModel` | `MapRepository`, `MapLocationRepository`, `GroupRepository` (join from the map) |
| Soundboard | `SoundboardScreen`, `SoundboardEditScreen` | `SoundboardViewModel`, `SoundboardEditViewModel` | `SoundboardRepository` (Room) |
| Profile | `ProfileScreen` | `ProfileViewModel` | `ProfileRepository` |
| Notifications | `NotificationScreen` | `NotificationViewModel` | `NotificationRepository` |
| Session reminders | phone notification | — (`SessionReminderSync`, background workers) | `PlannedSessionRepository`, `NotificationRepository` |
| Connectivity | `OfflineBanner` | read by the ViewModels | `ConnectivityRepository` |

## 🛠 Tech stack

- Kotlin, Jetpack Compose, Material 3, Navigation Compose
- Firebase: Authentication (email/password and Google via Credential Manager), Cloud Firestore, Cloud Storage, Cloud Functions (Node 22)
- Room (soundboard), Media3 ExoPlayer (sound playback), Coil (images), WorkManager (session reminders)
- Google Maps Compose, SceneView/Filament (3D dice), device sensors (shake to roll)
- Tests: JUnit, Robolectric, Compose UI tests, Firebase emulators; ktfmt, Jacoco, SonarCloud
- Android: minSdk 28, targetSdk 34

## 🚀 Getting started

### Prerequisites

- Android Studio (recent version) with an Android emulator or device (API 28+)
- JDK 21 (the version CI uses)
- Node.js 22 and the Firebase CLI: `npm install -g firebase-tools`

### Setup

1. Clone the repository:
   ```bash
   git clone https://github.com/JDRNexus-Swent/App-project.git
   cd App-project
   ```
2. Add the Firebase config: ask a teammate for `google-services.json` and put it in `app/`. It is not committed (`.gitignore`).
3. Add the Google Maps key (without it the app runs, but the map is blank). Gradle reads it as a Gradle property, so add it to `~/.gradle/gradle.properties` (not `local.properties`):
   ```properties
   MAPS_API_KEY=your-key
   ```
4. Install the Cloud Functions dependencies (needed by the tests):
   ```bash
   npm ci --prefix functions
   ```

### Run the app

Open the project in Android Studio and run the `app` configuration, or from a terminal:

```bash
./gradlew installDebug
```

The app uses the team's Firebase project; the emulators are only used by the tests.

### Run the tests

Unit tests use the Firebase emulators. This is the command CI runs:

```bash
firebase emulators:exec --only auth,firestore,functions './gradlew check' --project demo-jdrnexus
```

On Windows, `emulators:exec` runs the command with `cmd.exe` (even from Git Bash), which cannot start `./gradlew`; write it as:

```bash
firebase emulators:exec --only auth,firestore,functions "gradlew check" --project demo-jdrnexus
```

One test class (classes that do not need the emulators run without them):

```bash
./gradlew :app:testDebugUnitTest --tests "com.github.se.jdrnexus.ui.dice.DiceViewModelTest"
```

Device tests (an Android emulator must be running: the tests reach the Firebase emulators at `10.0.2.2`, which only an Android emulator maps to your computer):

```bash
firebase emulators:exec --only auth,firestore,storage './gradlew connectedDebugAndroidTest' --project demo-jdrnexus
# on Windows: "gradlew connectedDebugAndroidTest"
```

Formatting (ktfmt):

```bash
./gradlew ktfmtFormat   # format
./gradlew ktfmtCheck    # verify, as CI does
```

How we write tests: [`TESTING.md`](TESTING.md).

## 🤝 Contributing

- **Tasks** come from the [Scrum board](https://github.com/orgs/JDRNexus-Swent/projects/1); one branch and one focused PR per task.
- **Branches** follow [Conventional Branch](https://conventionalbranch.org/), from `main`: `feat/…`, `fix/…`, `docs/…`, `test/…`, `refactor/…`, `chore/…`.
- **Commits and PR titles** follow [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/): `feat(auth): add Google sign-in`.
- **PRs** use the [PR template](.github/PULL_REQUEST_TEMPLATE.md): what it does and why, the linked task, how it was tested, a screenshot for UI changes.
- **Reviews**: at least one teammate approval and a green CI before merging. Reviews are written in English.
- **Definition of Done**: the acceptance criteria are met, new code has unit tests, `./gradlew check` and `./gradlew ktfmtCheck` pass, and CI is green.
- **AI agents** may help with code, tests and docs; credit them with a `Co-authored-by` line at the top of the file. Rules for agents: [`AGENTS.md`](AGENTS.md).

Team guides:
- [Team Collaboration Decisions](https://github.com/JDRNexus-Swent/App-project/wiki/Team%E2%80%90Collaboration%E2%80%90Decisions): communication, reviews, naming and coding conventions
- [UI conventions](wiki/UI-conventions.md)
- [Testing conventions](TESTING.md)
- [Data architecture and Firestore conventions](DATA_ARCHITECTURE.md)

## 🎨 Design

- [Figma, M3](https://www.figma.com/design/ZjG9mZc75jXXEqUHVstTES/JDRNexus?node-id=1088-1053&p=f&t=l4h3DmstNmtiqMMB-0)
- [Figma, wireframes](https://www.figma.com/design/ZjG9mZc75jXXEqUHVstTES/JDRNexus?node-id=1138-369&p=f&t=l4h3DmstNmtiqMMB-0)
- [Figma, current mockups](https://www.figma.com/design/ZjG9mZc75jXXEqUHVstTES/App-design?node-id=0-1&t=LaPPKQe3UxfPWKZE-1)

## 👥 Contributors

- JDRNexus team: @Cledje, @ThibaultCochetEPFL, @bechlima, @Artyst05, @LDfrt, @MeriemEPFL, @s-tan-S
- AI agents

## Credits

- 3D dice: ["RPG Dice Set"](https://sketchfab.com/3d-models/rpg-dice-set-e4f74102066344a298dec7f455fa6bdb) by [ghosted](https://sketchfab.com/dianaavlis2002), licensed under [CC BY 4.0](http://creativecommons.org/licenses/by/4.0/). Changed: only the black set is kept, each die is centred, and the textures are shrunk to 1024 px.
