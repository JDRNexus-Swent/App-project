<!-- Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com> -->
<!-- Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com> -->

# AGENTS.md

Rules for AI coding agents (Claude Code, Copilot, Codex…) working on JDRNexus, and for the teammates who drive them. The app's features and the setup are in the [README](README.md).

## Architecture

The app is Kotlin, Jetpack Compose and Material 3, following **MVVM**: a screen renders the state of its ViewModel and forwards user actions; the ViewModel calls repository interfaces; repository implementations talk to Firebase, Room or Android.

Where each layer lives (under `app/src/main/java/com/github/se/jdrnexus/`):

| Layer | Location |
|---|---|
| Data classes, repository interfaces and implementations, pure logic | `model/<feature>/` |
| Screens and their ViewModels | `ui/<feature>/` |
| Composables shared by several screens | `ui/components/` |
| Theme (colors, typography) | `ui/theme/` |
| Test tags | `resources/C.kt` (`C.Tag`) |
| Navigation graph, creation of ViewModels | `MainActivity.kt` |
| Navigation wrapper: drops taps during a transition, bottom bar rule; always navigate through it | `NavigationHelper.kt` |
| Firestore and Storage security rules | `firebase/` |
| Cloud Functions (clean-up after a deletion) | `functions/` |

Rules:
- **ViewModels never import Firebase** or a repository implementation; they depend on repository interfaces, passed in from outside so tests can give fakes.
- Firebase code stays in `model/` (repository implementations `…Firestore` / `…Firebase` and their providers); never in `ui/` or `MainActivity.kt`. The few repositories `MainActivity.kt` still builds directly are existing code: do not add more, and do not move them as part of another card. New repositories return `Result<T>` (authentication: `AuthResult`) or a `Flow`, and wrap Firestore calls in `safeFirestoreRequest` (`model/firestore/`).
- A ViewModel exposes its screen state as a read-only `StateFlow<…UiState>` (plus `isOnline` from `isOnlineIn` when it needs the connection state) and keeps its mutable state private. A screen takes the ViewModel's interface (`…InterfaceVM` / `…VM`) when it has one.
- Before changing Firestore data (documents, groups, sharing, rules), read [`DATA_ARCHITECTURE.md`](DATA_ARCHITECTURE.md): every file and folder is one document in a flat `documents` collection, and its invariants and permissions are listed there.
- Creating dependencies, for new code: a repository gets a `…RepositoryProvider` in its `model/<feature>/` package, which builds its implementation; a ViewModel is created in `MainActivity.kt` with `viewModelFactory { initializer { … } }` and receives its repositories as constructor parameters.

## Coding standards

Each part below sums up the rules agents get wrong most often. **If this summary and a guide disagree, the guide wins.**

### Kotlin and naming

- Descriptive English names: `PascalCase` for classes and composables, `camelCase` for functions and properties, `UPPER_SNAKE_CASE` for constants. Name classes by role: `…Screen`, `…ViewModel`, `…Repository`.
- Formatting is ktfmt's job: run `./gradlew ktfmtFormat`, never format by hand.
- Coroutines for asynchronous work; nothing blocking on the main thread.
- Errors are values: a repository or ViewModel says *which* error happened (an enum or a typed exception), and the screen picks the text. Never show an exception's message, and never recognise an error by its message text.
- Search for an existing component, helper or test fake before writing a new one (`ui/components/`, `test/.../utils/`).

Full rules: the wiki's [Team Collaboration Decisions](https://github.com/JDRNexus-Swent/App-project/wiki/Team%E2%80%90Collaboration%E2%80%90Decisions) (coding conventions).

### UI

- Each screen is a `Scaffold` with the shared `AppTopBar` and `ScreenBottomBar` (`ui/components/ScreenBars.kt`). The back action is in the top bar's leading slot, never a second one in the content.
- Colors come from the theme only (`MaterialTheme.colorScheme`, `LocalAppUiColors.current`); `Color(0x…)` only in `ui/theme/`. Text styles from `MaterialTheme.typography`.
- User-facing text goes in `app/src/main/res/values/strings.xml`.
- Test tags are constants in `C.Tag`; no literal tag strings in screens or tests.
- Show loading, empty, error and content states explicitly; never a blank screen. Disable an action while its request runs, and offer Retry after an error when retrying makes sense.
- An action that needs the server is disabled offline (or fails with `OfflineException` from `failWhenOffline`, `model/connectivity/ConnectionGuard.kt`), with `NeedsConnectionHint` explaining why.

Full rules: [UI conventions](wiki/UI-conventions.md).

### Tests

- All new code comes with tests, in the package that mirrors the class under test: `app/src/test/` (JUnit + Robolectric, runs in `./gradlew check`) for almost everything, `app/src/androidTest/` for end-to-end flows, Firebase Storage (its SDK does not work under Robolectric) and what Robolectric cannot render.
- A test must be able to fail: break the code under test once and see the test go red.
- Assert the observable result (the exact state, value or displayed text), not just "no crash". No `assertTrue(true)`, no `Thread.sleep`, no `@Ignore` to make CI pass.
- Repositories are tested against the Firebase emulators (`utils/FirebaseEmulatorTestUtils.kt`); ViewModels with fake repositories and `utils/MainDispatcherRule`; screens with `createComposeRule`, a fake ViewModel and the tags from `C.Tag`. Firestore security rules have their own tests in `firestoreRules/`; Storage repository and rules tests are in `androidTest/` (`utils/StorageEmulatorTestUtils.kt`).
- Cover failure and edge cases, not only the happy path.
- Shared fakes and helpers go in `utils/`; do not copy one into another test file.

Full rules: [`TESTING.md`](TESTING.md).

## Build and test commands

Run them from the repository root. They need JDK 21 (the version CI uses), Node.js 22 and the Firebase CLI (`npm install -g firebase-tools`); the README covers `google-services.json` and the Maps key.

```bash
# once, and after functions/package.json changes
npm ci --prefix functions

# build and install the debug app on a running emulator or device
./gradlew installDebug

# all unit tests and lint, inside the Firebase emulators (the command CI runs)
firebase emulators:exec --only auth,firestore,functions './gradlew check' --project demo-jdrnexus

# one test class
./gradlew :app:testDebugUnitTest --tests "com.github.se.jdrnexus.ui.dice.DiceViewModelTest"

# formatting
./gradlew ktfmtFormat
./gradlew ktfmtCheck

# device tests: an Android emulator must be running (the tests reach the Firebase emulators at 10.0.2.2)
firebase emulators:exec --only auth,firestore,storage './gradlew connectedDebugAndroidTest' --project demo-jdrnexus
```

- **On Windows**, `emulators:exec` runs its command with `cmd.exe`, which cannot start `./gradlew`: write `"gradlew check"` and `"gradlew connectedDebugAndroidTest"` instead.
- **Name test classes one by one.** A package wildcard (`--tests "com.github.se.jdrnexus.model.*"`) also picks the `*FirestoreTest` classes, which hang without the emulators.
- `./gradlew check` alone, without the emulators, fails or hangs on the repository tests: that is not a bug in your change.

## Agent workflow

How the team uses AI agents. Agents help with code, tests and documentation, as the course policy allows; **the teammate who opens the PR is its author**: they read every line, can explain it in review, and answer for it.

1. **Start from the card.** Read the issue and its acceptance criteria, this file, and the guide of the layer you touch. Stay within the card.
2. **Read before writing.** Look at how the same layer is already written in this app (a neighbouring repository, ViewModel or screen and its tests) and follow it. Reuse existing components and fakes.
3. **Tests with the code.** Every change comes with its tests in the same PR. For a bug, add a test that fails without the fix and passes with it. Never skip (`@Ignore`), comment out, weaken or delete a test just to make CI pass: fix the test or the code. CI must be green before merge.
4. **Verify.** Run the test classes of the change, then the full `check` command above and `ktfmtCheck`, before asking for review.
5. **Credit the agent.**
   - **Required:** every file an AI created or changed starts with a `Co-authored-by` line naming it, in the file's comment syntax (`// Co-authored-by: …` in Kotlin, `<!-- Co-authored-by: … -->` in Markdown). Keep the lines already there and add yours. The course requires acknowledging AI contributions; this header is the team's way to do it.
   - **Recommended:** a `Co-authored-by: …` trailer at the end of the commit message too.
6. **Git hygiene.** Stage only the files you changed, by path: never `git add .` or `git add -A` (it can pull in `local.properties` or `google-services.json`). Never commit secrets.

## Commits and pull requests

- Commits follow [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/): `<type>[(scope)]: <description>` (the scope is optional), for example `feat(auth): add Google sign-in`. Types: `feat`, `fix`, `docs`, `test`, `refactor`, `chore`. Add a body wrapped at 72 characters when the subject is not enough.
- Branches follow [Conventional Branch](https://conventionalbranch.org/), from `main`: `feat/…`, `fix/…`, `docs/…`.
- One bounded, reviewable change per PR; split it if it sprawls across unrelated files.
- PR title like a commit; description from the [PR template](.github/PULL_REQUEST_TEMPLATE.md): what it does and why, `Closes #<issue>`, how it was tested, a screenshot for UI changes. Assign yourself.
- Merge after at least one teammate approval and a green CI.

## Definition of Done

- The acceptance criteria of the card are met.
- All new code has tests, written as in `TESTING.md`.
- The full `check` command above and `./gradlew ktfmtCheck` pass, and CI is green.
- Every file an AI contributed to has its `Co-authored-by` line.
