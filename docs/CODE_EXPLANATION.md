# Code explanation for beginners

This guide follows the code in learning order: start points, shared app flow, models and repositories, then feature screens and the Supabase dispute workflow.

## Concepts used throughout this codebase

### Kotlin building blocks

- A **class** groups data and functions. For example, `AuthService` groups authentication actions.
- An **interface** describes functions an implementation must provide. `FoundItemRepository` describes item/claim operations without deciding where data is stored.
- A **data class** is designed to hold values. Kotlin provides useful value-based functions such as `copy`, equality, and readable output. `FoundItem` is a data class.
- An **enum class** is a closed list of named choices. `ItemStatus` is one of `AVAILABLE`, `CLAIM_PENDING`, or `RETURNED`.
- A **function parameter** is an input named in a function declaration. A return type describes the result. For example, `getFoundItems(): List<FoundItem>` takes no explicit parameter and returns a list.
- A nullable type has `?` after its type. `String?` means the value may be a string or `null`. Code must account for the missing-value case.
- A **suspend function** can pause while waiting for work such as a network request without blocking the UI thread. It must be called from a coroutine or another suspend function. Repository network methods are suspend functions.

### Compose state and effects

`@Composable` marks a function that describes UI. Compose can **recompose** a composable when state it reads changes, so the displayed UI stays in sync with values.

- `remember { ... }` stores a value while the composable remains in the UI composition. `mutableStateOf(...)` makes a value observable to Compose.
- `var value by remember { mutableStateOf(...) }` uses Kotlin property delegation so code reads and assigns `value` directly while Compose tracks it.
- `LaunchedEffect(key)` runs coroutine work while that composable is present. If a key changes, Compose cancels the old effect and starts a new one. `LaunchedEffect(Unit)` is commonly used for one effect tied to the composable's lifetime.
- `rememberCoroutineScope()` gives a composable a coroutine scope for work started by button clicks. The scope is cancelled when the composable leaves composition.
- `CancellationException` signals that coroutine work was cancelled; screens often rethrow it instead of showing it as an ordinary network error.

### Data and service terms

- **Kotlin Multiplatform source sets** are folders of code compiled for specific targets. `commonMain` is shared; `androidMain` and `jvmMain` contain platform-specific actual implementations.
- The **repository pattern** puts data operations behind an interface so UI code depends on operations, not a particular database or network library.
- **SQLDelight** reads SQL schema/query files and generates typed Kotlin database APIs. This project uses it for a local SQLite database on Android and desktop.
- **Supabase Auth** handles accounts, sessions, and authentication providers. This project's `AuthService` uses its email API; Compose Auth starts Google login.
- **PostgREST** exposes database tables and PostgreSQL functions through an HTTP API. The Kotlin client uses it to select/insert rows and invoke RPC functions.
- An **RPC** (remote procedure call) asks the server to run a named function. A database function can validate and update related rows in one transaction, as the claim RPC does.
- **Row Level Security (RLS)** is a PostgreSQL mechanism that applies policies to rows based on the current database/auth context. Client-side checks control what the UI displays; they do not replace server-side policies.
- **Supabase Storage** stores files in buckets. This app uses a private bucket for dispute images and authenticated downloads.
- This project uses **manual dependency construction**: `App` creates repository implementations and passes them into screens. No dependency injection framework was found in the inspected Gradle files or source.

## 1. Platform entry points

### `androidApp/src/main/kotlin/com/example/mockup_mobapp/MainActivity.kt`

**Purpose and location:** Android launcher code belongs in the Android application module because it uses Android APIs such as `Context` and `ComponentActivity`.

**Important imports:** `ComponentActivity`, `Bundle`, `setContent`, and `enableEdgeToEdge` are Android/Compose activity APIs. `AppDatabase` and `createDatabaseDriver` come from shared code.

**Class and function:** `MainActivity` extends Android's `ComponentActivity`. Its `onCreate(savedInstanceState)` is called when Android creates the activity. It enables edge-to-edge layout, calls the platform database driver with `this` (the Android context), constructs `AppDatabase`, then calls `App(database)` inside Compose `setContent`.

**Depends on:** `shared` module's database declaration and `App` composable. Android-specific driver is in `shared/src/androidMain/.../DatabaseFactory.android.kt`.

### `desktopApp/src/main/kotlin/com/example/mockup_mobapp/main.kt`

**Purpose and location:** This is the JVM desktop entry point, so it belongs in `desktopApp` rather than the shared Android launcher.

**Important imports:** Compose Desktop's `application` and `Window` APIs open the desktop UI; `File` determines the database path. Shared imports provide the database and app.

**Function:** `main()` runs inside `application { ... }`. It creates a `.mockup_mobapp` folder below the user's home directory, checks that it exists, creates `lost_found.db`, and opens a window whose content is `App(database)`.

**Depends on:** `shared` `AppDatabase`, JVM `createDatabaseDriver`, and Compose Desktop.

### Platform database drivers

`shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/local/DatabaseFactory.kt` declares `expect fun createDatabaseDriver(platformContext: Any): SqlDriver`. `expect` says each target must supply an implementation. `shared/src/androidMain/kotlin/data/local/DatabaseFactory.android.kt` supplies `actual fun createDatabaseDriver(platformContext: Any): SqlDriver` using `AndroidSqliteDriver` and casts the argument to Android `Context`. `shared/src/jvmMain/kotlin/data/local/DatabaseFactory.jvm.kt` supplies `actual fun createDatabaseDriver(platformContext: Any): SqlDriver` using `JdbcSqliteDriver` and treats the argument as a database path string.

**Key imports:** the common declaration imports SQLDelight's `SqlDriver`; the Android implementation imports Android `Context`, `AndroidSqliteDriver`, and `SqlDriver`; the JVM implementation imports `JdbcSqliteDriver` and `SqlDriver`.

## 2. Shared application coordinator

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/App.kt`

**Purpose and location:** This is shared application coordination: both targets use it to manage authentication/profile state, repositories, layout, and selected screen.

**Important imports:** Compose layout/runtime imports build UI and state. Supabase `auth` and `SessionStatus` expose session state. Coroutines `collectLatest`, `launch`, and `withTimeout` support asynchronous work. Repository classes and screen imports connect the coordinator to feature implementations.

**Signature:** `@Composable fun App(database: AppDatabase)` returns `Unit` implicitly. The `database` parameter is the shared SQLDelight database supplied by either launcher.

**`ScreenContent` signature:** `@Composable fun ScreenContent(currentScreen: Screen, onNavigate: (Screen) -> Unit, modifier: Modifier = Modifier, selectedItem: FoundItem?, itemsRefreshSignal: Int, onReportSubmitted: () -> Unit, profile: UserProfile, onItemSelected: (FoundItem) -> Unit, itemRepository: FoundItemRepository, claimDisputeRepository: ClaimDisputeRepository)`. It returns `Unit` implicitly. The callback parameters let the child screen request a navigation or report selection without owning the app's top-level state.

Important state and values:

- `isAuthenticated` and `isCheckingAuth` track the Supabase session state.
- `profile: UserProfile?` holds the current user profile or `null` when not loaded.
- `profileState` tracks `Idle`, `Loading`, `Loaded`, `Missing`, or `Error`.
- `profileRetryKey` changes to trigger a profile reload.
- `profileRepository` reads the current profile.
- `itemRepository` wraps `SqlDelightFoundItemRepository(database)` in `SupabaseFoundItemRepository`.
- `claimDisputeRepository` is a `SupabaseClaimDisputeRepository`.
- `currentScreen` stores navigation state; `selectedItem` holds the selected item; `itemsRefreshSignal` asks the home screen to reload.

Important effects and execution:

- `LaunchedEffect(Unit)` collects session status. Authenticated status starts profile loading; unauthenticated or refresh-failure status clears the profile; initializing status keeps the loading state.
- `LaunchedEffect(isAuthenticated, profileRetryKey, profileRepository)` loads the profile after login or retry. It rethrows coroutine cancellation and records other exceptions as a profile error.
- Another `LaunchedEffect(Unit)` makes a 15-second `items` connectivity request and logs its result. This request does not control which screen is shown.
- `LostFoundTheme` wraps the visible UI. The `when` branches select the auth spinner, `AuthScreen`, profile status, or signed-in app.
- `BoxWithConstraints` selects desktop navigation when the available width is at least 600 dp. Otherwise it uses bottom navigation.

**`ScreenContent(...)`** is the screen router. Its parameters are the current screen, navigation callbacks, optional layout `Modifier`, selected item, item refresh signal, profile, item selection callback, and the two repository interfaces. It checks `isScreenAuthorized`; if the current screen is no longer permitted, `LaunchedEffect` navigates to Home. Its `when` expression calls `HomeScreen`, `FindItemScreen`, `ReportItemScreen`, `ItemDetailsScreen`, `ClaimDisputeScreen`, `ReportProblemScreen`, `MyActivityScreen`, `MyAccountScreen`, or `StaffClaimScreen` and passes only the dependencies each screen needs.

**`ProfileLoadState`** is a private enum for profile loading outcomes. **`ProfileStatusScreen(state, onRetry, onLogout)`** displays the corresponding progress, missing-profile, or error UI and invokes callbacks supplied by `App`.

**Depends on:** navigation and authorization files, profile/auth/repository classes, and all screen composables. It is the point where dependencies are manually constructed and passed; there is no DI container.

**Key imports:** Compose `remember`, `mutableStateOf`, effects, layout, and Material components support UI/state. Supabase `auth`, `SessionStatus`, and PostgREST `from` support session observation and the connectivity request. Coroutine APIs support asynchronous collection and logout. The remaining project imports are the models, repositories, theme, and screens used by the router.

## 3. Navigation

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/Screen.kt`

`Screen` is an enum of destinations such as `HOME`, `FIND_ITEM`, `REPORT_ITEM`, and `STAFF_CLAIMS`. `internal fun isScreenAuthorized(screen: Screen, role: UserRole): Boolean` returns a client-side decision for the staff claims, report item, and claim dispute screens; other destinations return true. `App.kt` calls this to protect screen navigation in the UI. Under this exact check, `UNKNOWN` is allowed to report items because it is not `STAFF`; only `STUDENT` can enter claim disputes; and only `STAFF` can enter staff claims.

The UI check is not a database permission check. The server still needs to validate operations.

**Key import:** `UserRole` comes from `data/model/UserProfile.kt`; no UI or database framework is imported here.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/AppNavigation.kt`

`internal fun navigationScreensForRole(role: UserRole): List<Screen>` returns a list of screen enum values and is referenced by common tests. `@Composable fun AppNavigation(currentScreen: Screen, onNavigate: (Screen) -> Unit, isDesktop: Boolean, role: UserRole)` draws either Material `NavigationRail` or `NavigationBar` and returns `Unit` implicitly. Clicking an item calls `onNavigate(screen)`.

**Key imports:** Material 3 navigation components draw the rail/bar; Compose's `@Composable` marks the UI function; `UserRole` and `Screen` provide the app's role and destination values.

There is a second file at `shared/src/commonMain/kotlin/com/example/mockup_mobapp/navigation/AppNavigation.kt` containing an empty class. It is not the composable above; no source reference to it was found.

## 4. Models and role mapping

Models are placed under `data/model` because they represent values exchanged between UI and repository layers. Enums limit status/role values to a known set.

**Imports:** these four model files use Kotlin built-in types and enums/data classes declared in the same files, so they do not import UI, database, or Supabase libraries. Keeping remote serialization types in `data/remote` avoids making these app-facing models depend on Supabase annotations.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/model/FoundItem.kt`

- `ItemStatus`: `AVAILABLE`, `CLAIM_PENDING`, `RETURNED`.
- `ReportType`: `LOST`, `FOUND`.
- `FoundItem`: data class with `id`, `itemName`, `category`, `description`, `location`, `dateFound`, `reportType`, `status`, and nullable `userId`.

Its constructor signature is `data class FoundItem(val id: String, val itemName: String, val category: String, val description: String, val location: String, val dateFound: String, val reportType: ReportType = ReportType.FOUND, val status: ItemStatus = ItemStatus.AVAILABLE, val userId: String? = null)`. This file imports no project or library classes; its types are Kotlin types and enums declared in the same file.

The Supabase item repository maps database rows to this class. Screens display it and pass it back to the repository when reporting or claiming.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/model/Claim.kt`

- `ClaimStatus`: `PENDING`, `APPROVED`, `REJECTED` in the Kotlin-facing model.
- `Claim`: `id`, `itemId`, nullable `claimantId`, reason, identifying details, status, and creation time.

Its constructor is `data class Claim(val id: String, val itemId: String, val claimantId: String? = null, val claimReason: String, val identifyingDetails: String, val status: ClaimStatus = ClaimStatus.PENDING, val createdAt: String)`. `claimantId` may be absent in locally constructed/UI values; the remote submit RPC does not use a client-provided claimant ID.

The database uses `PENDING_REVIEW` for pending claims; `SupabaseFoundItemRepository.getClaims()` maps that value to `ClaimStatus.PENDING`.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/model/UserProfile.kt`

- `UserRole`: `STUDENT`, `STAFF`, `UNKNOWN`.
- `UserProfile`: profile ID, display name, and role.
- `normalizeUserRole(value: String?)`: trims and uppercases database text; unknown or missing values return `UNKNOWN`.

`data class UserProfile(val id: String, val fullName: String, val role: UserRole)` represents the loaded profile. `fun normalizeUserRole(value: String?): UserRole` returns one of the role enum values. This file needs no imports because its types are declared in the same file.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/model/ClaimDispute.kt`

- `ClaimDisputeStatus`: `DRAFT`, `OPEN`, `RESOLVED`, `DISMISSED`.
- `ClaimDispute`: student-facing dispute data and evidence list. It intentionally omits `claimId` and `reporterId`.
- `ClaimDisputeEvidence`: metadata such as evidence ID, storage object path, MIME type, size, and creation time.

`ClaimDispute` stores a `List<ClaimDisputeEvidence>`; `resolvedAt` and `resolutionNote` are nullable because a new/open dispute may not have resolution data. This file uses Kotlin types and locally declared enums/data classes, so it has no imports.

Constructor signatures: `data class ClaimDispute(val id: String, val explanation: String, val status: ClaimDisputeStatus, val createdAt: String, val updatedAt: String, val resolvedAt: String?, val resolutionNote: String?, val evidence: List<ClaimDisputeEvidence> = emptyList())` and `data class ClaimDisputeEvidence(val id: String, val objectPath: String, val mimeType: String, val fileSizeBytes: Long, val createdAt: String)`.

## 5. Repository contracts and implementations

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/domain/repository/FoundItemRepository.kt`

An interface describes operations used by screens. Its important signatures are `suspend fun getFoundItems(): List<FoundItem>`, `suspend fun addFoundItem(item: FoundItem)`, `suspend fun getClaims(): List<Claim>`, `suspend fun getStaffClaimantNames(claimantIds: List<String>): Map<String, String> = emptyMap()`, `suspend fun addClaim(claim: Claim)`, `suspend fun reviewClaim(claimId: String, decision: String)`, `suspend fun updateClaimStatus(claimId: String, status: ClaimStatus)`, `suspend fun rejectOtherPendingClaims(itemId: String, approvedClaimId: String)`, and `suspend fun updateItemStatus(itemId: String, status: ItemStatus)`. Functions without an explicit return type return `Unit`. Most are `suspend`, so implementations can wait for I/O. The file imports the model classes used in these signatures.

Callers include Home, Find Item, Report Item, Item Details, My Activity, and Staff Claims screens. The app supplies `SupabaseFoundItemRepository` as the active implementation.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/domain/repository/ClaimDisputeRepository.kt`

Defines the student/staff dispute operations. Important signatures include `suspend fun createOrResumeDraft(itemId: String, explanation: String): String`, `suspend fun uploadEvidence(disputeId: String, mimeType: String, bytes: ByteArray): ClaimDisputeEvidence`, `suspend fun finalizeDispute(disputeId: String): ClaimDispute`, `suspend fun getMyDisputes(): List<ClaimDispute>`, `suspend fun getStaffDisputes(): List<ClaimDispute>`, `suspend fun downloadEvidence(objectPath: String): ByteArray`, and `suspend fun resolveDispute(disputeId: String, decision: String, resolutionNote: String?): ClaimDispute`. `ClaimDisputeUploadException(message: String, cause: Throwable, uploadedEvidence: ClaimDisputeEvidence? = null)` can include evidence that was successfully uploaded despite an interrupted response. The file imports the domain models used by the contract.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/SupabaseFoundItemRepository.kt`

Implements `FoundItemRepository` using Supabase Auth and PostgREST. It receives `localRepository` in its constructor.

**Key imports:** model classes represent decoded results; `FoundItemRepository` is the interface implemented here; Supabase `auth` gets the current user; PostgREST `from` selects/inserts table rows and `rpc` calls database functions; `Order` controls item ordering.

Constructor: `SupabaseFoundItemRepository(private val localRepository: FoundItemRepository)`. Important overrides return `List<FoundItem>` from `getFoundItems()`, `Unit` from `addFoundItem(item: FoundItem)`, `List<Claim>` from `getClaims()`, `Map<String, String>` from `getStaffClaimantNames(claimantIds: List<String>)`, and `Unit` from `addClaim(claim: Claim)` or `reviewClaim(claimId: String, decision: String)`. Methods without explicit return annotations infer `Unit` here.

- `getFoundItems()` selects `items`, orders by `created_at`, decodes `SupabaseItem`, and maps status/type strings to enums.
- `addFoundItem(item)` requires a current user, builds `SupabaseItemInsert` with that user ID, and inserts into `items`.
- `getClaims()` selects claim rows, maps database pending status `PENDING_REVIEW` to Kotlin `PENDING`, and maps row fields to `Claim`.
- `getStaffClaimantNames(ids)` removes duplicate/blank IDs, calls `get_staff_claimant_names`, then maps results by claimant ID.
- `addClaim(claim)` calls the `submit_claim` RPC with item ID, reason, and identifying details. The server derives the claimant identity.
- `reviewClaim(claimId, decision)` calls the `review_claim` RPC.
- `updateClaimStatus`, `rejectOtherPendingClaims`, and `updateItemStatus` delegate to the injected local repository.

`shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/SupabaseItem.kt`, `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/SupabaseClaim.kt`, and `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/SupabaseStaffClaimantName.kt` define/translate the serializable remote shapes and RPC parameters used by these methods.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/repository/SqlDelightFoundItemRepository.kt`

Implements the same item repository contract against `AppDatabase.itemQueries`.

**Key imports:** `AppDatabase` supplies generated SQLDelight queries; model enums/data classes convert database rows to app values; `FoundItemRepository` is the shared contract.

- Reads local item and claim rows, mapping snake_case database columns into Kotlin models.
- Inserts local items with `sync_status = "PENDING"`, local claims, and updates claim/item statuses.
- `reviewClaim` throws `UnsupportedOperationException`, because this implementation does not perform staff review.

The runtime app wraps this implementation in the Supabase repository, but the local schema/repository should not be described as a full offline feature without further investigation.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/repository/InMemoryFoundItemRepository.kt`

Stores items and claims in mutable lists and implements the repository interface for in-memory use. It is not constructed by `App` in the inspected source. Its staff review method throws, like the SQLDelight implementation.

**Key imports:** the repository contract and model types define what this implementation stores; Kotlin mutable lists hold the in-memory values.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/SupabaseClient.kt`

Creates the shared `supabase` client from generated `SupabaseConfig.URL` and `SupabaseConfig.PUBLISHABLE_KEY`. It installs Auth, PostgREST, Storage, and Compose Auth's Google native login configuration. `SupabaseConfig.kt` is generated at build time by the task in `shared/build.gradle.kts`.

**Key imports:** `createSupabaseClient` builds the client; Supabase Auth, PostgREST, and Storage are installed plugins; Compose Auth and `googleNativeLogin` configure the Google flow.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/AuthService.kt`

`AuthService` groups authentication calls:

- `suspend fun register(fullName: String, email: String, password: String)` calls `signUpWith(Email)`, passing credentials and `full_name` metadata. It returns `Unit`; session state is observed separately.
- `suspend fun login(email: String, password: String)` calls `signInWith(Email)` and returns `Unit`.
- `suspend fun logout()` calls `signOut()` and returns `Unit`.

**Key imports:** Supabase `auth` exposes authentication operations, `Email` selects the built-in email provider, and kotlinx serialization JSON helpers create the sign-up metadata object.

`AuthScreen` and the logout callbacks in `App.kt` call these suspend functions from coroutines.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/SupabaseProfileRepository.kt`

`getCurrentProfile(): UserProfile?` gets the authenticated Supabase user or throws if none exists. It selects the `profiles` row whose ID matches the user. A missing row returns `null`; a found row maps full name and normalized role to `UserProfile`. The private serializable `SupabaseProfile` mirrors the remote row fields.

**Key imports:** `UserProfile` and `normalizeUserRole` convert remote values into app values; Supabase `auth` supplies the current user; PostgREST `from` selects the row; serialization annotations map the database's `full_name` field. The profile table's full deployed policies are not included here.

## 6. Screens in user-task order

All screens in this section live under `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/` because these Compose screens are shared by Android and Desktop. The signatures below omit the `@Composable` annotation for readability; every listed screen function is composable and returns `Unit` implicitly.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/AuthScreen.kt`

`AuthScreen()` owns Compose state for registration mode, name, email, password visibility, status message, and submission progress. `remember { AuthService() }` retains the service for the screen. `rememberCoroutineScope()` supports button-triggered network calls. Email/password submission validates fields, launches a coroutine, calls `register` or `login`, then updates message/progress state. State changes trigger recomposition. The Google button invokes `googleAuthState.startFlow()` from Compose Auth.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/HomeScreen.kt`

`HomeScreen(repository: FoundItemRepository, onFindItem: () -> Unit, onReportItem: () -> Unit, onProfile: () -> Unit, showReportAction: Boolean, onItemSelected: (FoundItem) -> Unit, refreshSignal: Int)` loads recent items with `repository.getFoundItems()` in `LaunchedEffect`. Defaults are defined in source for all callback/visibility/signal parameters. It shows up to three items, error/loading/empty states, and callbacks to find or report. Selecting an item passes it to the parent app.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/FindItemScreen.kt`

`FindItemScreen(repository: FoundItemRepository, onBack: () -> Unit, onItemSelected: (FoundItem) -> Unit)` loads all repository items in an effect and stores search query, category, location, and status-tab state. The callback parameters have defaults in source. It filters the list in memory, then invokes `onItemSelected(item)` when the user chooses an item. It does not implement a server-side search query in the inspected code.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/ReportItemScreen.kt`

`internal fun currentLocalDate(): LocalDate` returns the current date in the device's local time zone. `internal fun foundDateValidationError(value: String, today: LocalDate): String?` returns a user-facing error or `null` when valid; it validates required date, expected `YYYY/MM/DD` syntax, calendar validity, and that the date is not in the future. `ReportItemScreen(repository: FoundItemRepository, onGoHome: () -> Unit)` stores form state, validates required inputs/date, creates a `FoundItem`, and calls `repository.addFoundItem`. It shows progress/error/success UI. It displays an optional contact-details input, but that value is not passed into `FoundItem` or the remote insert in this code path. The screen explicitly says photo upload is not available.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/ItemDetailScreen.kt`

`ItemDetailsScreen(item: FoundItem, repository: FoundItemRepository, onReportProblem: () -> Unit, canReportClaimConcern: Boolean, onReportClaimConcern: () -> Unit)` displays item data and conditionally shows a claim form for available items or a concern action for pending items. Defaults for the last three parameters are in source. The claim button checks that reason and identifying details are nonblank, starts a coroutine, creates a `Claim`, and calls `repository.addClaim`. After a successful response, local state displays the item as pending; this screen does not signal the app-wide item refresh. `private fun DetailRow(label: String, value: String)` is a private display helper.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/MyActivityScreen.kt`

`MyActivityScreen(repository: FoundItemRepository, claimDisputeRepository: ClaimDisputeRepository, currentUserId: String, userRole: UserRole)` loads item reports and, for non-staff roles, claims. Students additionally load disputes. It filters reports by current user for students and claims by claimant ID. The screen renders tabs and helper cards for reports, claims, and disputes. Loading and error state are stored in Compose state and reload keys trigger retries.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/MyAccountScreen.kt`

`MyAccountScreen(profile: UserProfile, onLogout: () -> Unit)` displays the profile name and role. It stores whether the logout confirmation dialog is open. Confirming invokes `onLogout`; this screen does not call Supabase directly.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/StaffClaimScreen.kt`

`StaffClaimScreen(repository: FoundItemRepository, disputeRepository: ClaimDisputeRepository, userRole: UserRole)` first shows an access message unless role is `STAFF`. For staff it loads claims, items, claimant names, and submitted disputes. Local function `submitDecision(claim: Claim, decision: String)` calls `repository.reviewClaim(...)` and refreshes claims; `resolveDispute(disputeId: String, decision: String)` calls `disputeRepository.resolveDispute(...)` and refreshes disputes. The UI offers approve/reject actions, dispute evidence download, and optional resolution notes. `private fun ClaimDetail(label: String, value: String)` formats a label/value pair.

The SQL RPC also checks the staff role; this UI guard alone is not authorization.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/ClaimDisputeScreen.kt`

`ClaimDisputeScreen(itemId: String, currentUserId: String, userRole: UserRole, repository: ClaimDisputeRepository, onBack: () -> Unit, onSubmitted: () -> Unit)` returns a student-only message for roles other than `STUDENT`. It remembers explanation, selected images, uploaded image IDs, draft ID, progress/errors, and submission state. It validates explanation length, creates/resumes a draft, uploads only pending images, finalizes the dispute, and handles retryable errors. A delayed `LaunchedEffect` returns to the item screen after successful submission.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/ReportProblemScreen.kt`

`ReportProblemScreen(item: FoundItem, onBack: () -> Unit)` displays an explicit unavailable-feature message and the item name. Its callback has a default in source. It does not submit a problem report.

**Screen key imports:** all screens use Compose runtime/layout/Material APIs. `AuthScreen.kt` also imports `AuthService`, the shared Supabase client, Compose Auth sign-in, and coroutine launch. `HomeScreen.kt`, `FindItemScreen.kt`, and `MyActivityScreen.kt` import repository interfaces and item/claim models. `ReportItemScreen.kt` imports `FoundItem`, item enums, `FoundItemRepository`, coroutine APIs, and `kotlinx.datetime`/clock helpers. `ItemDetailScreen.kt` imports `Claim`, item status, and `FoundItemRepository`. `MyAccountScreen.kt` imports `UserProfile`. `StaffClaimScreen.kt` imports claim/item/role models, both repository interfaces, claimant-name formatting, and image decoding for evidence. `ClaimDisputeScreen.kt` imports dispute status/role, the dispute repository and upload exception, evidence picker types, and coroutine cancellation/delay/launch. `ReportProblemScreen.kt` imports `FoundItem`. These imports connect screens to Compose UI, domain contracts, app models, or the platform-independent libraries used for their task.

## 7. Dispute repository and remote data shapes

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/SupabaseClaimDisputeRepository.kt`

Implements `ClaimDisputeRepository` using PostgREST RPCs and Supabase Storage.

Its important signatures match the interface: `suspend fun createOrResumeDraft(itemId: String, explanation: String): String`, `suspend fun uploadEvidence(disputeId: String, mimeType: String, bytes: ByteArray): ClaimDisputeEvidence`, `suspend fun finalizeDispute(disputeId: String): ClaimDispute`, `suspend fun getMyDisputes(): List<ClaimDispute>`, `suspend fun getStaffDisputes(): List<ClaimDispute>`, `suspend fun downloadEvidence(objectPath: String): ByteArray`, and `suspend fun resolveDispute(disputeId: String, decision: String, resolutionNote: String?): ClaimDispute`.

Its important signatures match the interface: `suspend fun createOrResumeDraft(itemId: String, explanation: String): String`, `suspend fun uploadEvidence(disputeId: String, mimeType: String, bytes: ByteArray): ClaimDisputeEvidence`, `suspend fun finalizeDispute(disputeId: String): ClaimDispute`, `suspend fun getMyDisputes(): List<ClaimDispute>`, `suspend fun getStaffDisputes(): List<ClaimDispute>`, `suspend fun downloadEvidence(objectPath: String): ByteArray`, and `suspend fun resolveDispute(disputeId: String, decision: String, resolutionNote: String?): ClaimDispute`.

**Key imports:** `ClaimDisputeRepository` is the contract; dispute models are returned to screens; Supabase PostgREST imports perform row queries/RPC calls; Storage imports access the evidence bucket; Ktor `ContentType` sets the upload MIME type; coroutine cancellation/context APIs preserve cancellation and perform safe cleanup.

- `createOrResumeDraft(itemId, explanation)` calls `create_claim_dispute_draft_for_item` and decodes a dispute ID.
- `uploadEvidence(disputeId, mimeType, bytes)` validates allowed MIME and 1–5 MB size, reserves an evidence path via RPC, reads reservation metadata, uploads to private Storage, and returns domain evidence metadata. On failures it checks object existence and carefully releases only unused reservations. Cancellation is rethrown; cleanup uses `NonCancellable` when handling upload cancellation.
- `finalizeDispute(disputeId)` calls `finalize_claim_dispute`, then loads the saved dispute.
- `getMyDisputes()` calls `get_my_claim_disputes`, fetches evidence metadata allowed by RLS, groups evidence by dispute ID, and maps rows to domain models.
- `getStaffDisputes()` calls `get_staff_claim_disputes`, loads allowed evidence metadata, filters to submitted states, and maps the results.
- `downloadEvidence(objectPath)` downloads bytes using authenticated access to the private bucket.
- `resolveDispute(disputeId, decision, resolutionNote)` validates the decision/note, calls the resolution RPC, and reads the updated dispute.
- Private helpers read one dispute/evidence reservation, release an unused reservation, log failures, and map remote serialization classes to domain models.
- `submittedStaffDisputes()` keeps only `OPEN`, `RESOLVED`, or `DISMISSED` rows. `validateStaffDisputeResolution()` permits the two terminal decisions and notes up to 2,000 characters.

`shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/SupabaseClaimDispute.kt` contains serializable DTOs (remote data transfer objects) for RPC parameters and full remote rows. `SupabaseClaimDisputeRepository` maps these fuller rows into a student-facing domain model that omits claim/reporter IDs. The remote classes are internal serialization shapes, not the types passed to the screens.

### `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/components/ClaimDisputeEvidencePicker.kt`

`ClaimDisputeEvidencePicker(selectedImages: List<ClaimDisputeEvidenceImage>, onImagesChanged: (List<ClaimDisputeEvidenceImage>) -> Unit, modifier: Modifier = Modifier)` integrates the FileKit picker, validates image bytes/type/size, and renders selected-image previews. The function returns `Unit` implicitly and enforces a client-side maximum of three images, five MB per image, and JPEG/PNG/WebP content. `ClaimDisputeEvidenceImage` holds an image ID, file name, MIME type, bytes, and preview bitmap; private helpers read and validate a `PlatformFile`, detect MIME from bytes, and format size text. The picker is shared UI, while reservation and storage upload belong to the repository. **Key imports:** FileKit opens/reads selected files; Compose state and layout render selection/progress; `decodeToImageBitmap` builds previews; coroutine APIs process file reads without blocking the UI.

### Other shared components

- `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/components/AppCard.kt`: `@Composable fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit)` is a reusable Material card composable, optionally clickable. Compose Material/layout imports build the card; `LostFoundTheme.kt` supplies spacing/theme values.
- `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/components/StatusBadge.kt`: `@Composable fun StatusBadge(status: String, modifier: Modifier = Modifier)` displays a status string with colors selected by a private helper. Material 3 and Compose UI imports provide its surface, typography, and colors.
- `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/theme/LostFoundTheme.kt`: `@Composable fun LostFoundTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit)` provides Material color schemes, typography, and shapes. Compose Material, shape, color, text, and size imports define those tokens. `AppSpacing` groups spacing values.

## 8. Local database files

### `shared/src/commonMain/sqldelight/com/example/mockup_mobapp/data/local/Item.sq`

Defines `items` and `claims` local tables and named queries such as `selectAllItems`, `insertItem`, `selectAllClaims`, `insertClaim`, and status updates. SQLDelight generates `AppDatabase` and typed query APIs from this source.

### `shared/src/commonMain/sqldelight/com/example/mockup_mobapp/data/migrations/1.sqm` and `shared/src/commonMain/sqldelight/com/example/mockup_mobapp/data/migrations/2.sqm`

These migrate existing local databases: migration 1 adds/fills item `created_at`; migration 2 creates local `claims`. They are local SQLDelight migrations and are distinct from `supabase/migrations/`, which apply to the remote Supabase database.

## 9. Supabase migrations and server-side rules

The migration folder contains SQL, not Kotlin. Its functions are called by name from the repository code. For example, `review_claim` performs staff verification and atomic claim/item status changes; the client sends a decision but does not implement the multi-row transaction itself. Dispute migrations create `claim_disputes` and `claim_dispute_evidence`, policies, RPCs, and Storage bucket rules. The evidence picker and reservation RPC both enforce a maximum of three images. `finalize_claim_dispute` additionally checks the authenticated student owns the draft, the draft is still `DRAFT`, the related claim remains `PENDING_REVIEW` and belongs to another user, and every reserved object exists with matching metadata. These are source-defined checks; the complete deployed policies and schema still require Supabase verification.

There are two dispute-draft RPCs in the checked-in migration history. `supabase/migrations/20261130120000_create_claim_disputes_and_evidence.sql` defines and grants `public.create_claim_dispute_draft(p_claim_id UUID, p_explanation TEXT)`, which accepts a claim ID. `supabase/migrations/20261130130000_create_claim_dispute_draft_for_item.sql` adds `public.create_claim_dispute_draft_for_item(p_item_id UUID, p_explanation TEXT)`, which accepts an item ID and returns only the dispute ID. `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/SupabaseClaimDisputeRepository.kt` currently calls the item-based RPC from `createOrResumeDraft(itemId, explanation)`. The earlier claim-ID function remains in the checked-in migration history; whether it is still deployed and should be retained requires verification in Supabase.

The migrations refer to pre-existing core tables such as `profiles`, `items`, and `claims`. Their initial creation and the complete deployed RLS setup are not included in the inspected source, so those details remain unknown here. The checked-in grants and claims policy are described in `docs/ARCHITECTURE.md`; they do not establish the complete effective row access rules without the deployed RLS configuration.

## 10. Tests and starter code

Shared tests live under `shared/src/commonTest/`; JVM tests under `shared/src/jvmTest/`; Android host tests under `shared/src/androidHostTest/`. Examples include `shared/src/commonTest/kotlin/com/example/mockup_mobapp/SharedCommonTest.kt`, `shared/src/commonTest/kotlin/com/example/mockup_mobapp/ui/screens/FoundDateValidationTest.kt`, `shared/src/commonTest/kotlin/com/example/mockup_mobapp/data/remote/StaffClaimDisputeRepositoryMappingTest.kt`, and `shared/src/commonTest/kotlin/com/example/mockup_mobapp/data/remote/StaffClaimantNameTest.kt`. The greeting files (`shared/src/commonMain/kotlin/com/example/mockup_mobapp/Greeting.kt`, `shared/src/commonMain/kotlin/com/example/mockup_mobapp/GreetingUtil.kt`, and platform name files) are starter-style sample code. `shared/src/commonMain/kotlin/com/example/mockup_mobapp/navigation/AppNavigation.kt` is an empty class in the current source. `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/repository/InMemoryFoundItemRepository.kt` is available as another implementation but is not constructed by the application entry flow found in `App.kt`.
