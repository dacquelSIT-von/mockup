# Application architecture

## How the parts fit together

The Android and desktop applications are launchers. Both create a SQLDelight database using their platform's SQLite driver and pass it to the shared Compose app. The shared app owns the screens, session/profile state, navigation, and repository construction.

```mermaid
flowchart TD
    A[Android MainActivity] -->|AndroidSqliteDriver| DB[AppDatabase]
    D[Desktop main] -->|JdbcSqliteDriver| DB
    DB --> APP[Shared App(database)]
    APP --> AUTH[Supabase Auth session]
    APP --> PROFILE[SupabaseProfileRepository]
    APP --> ROUTER[ScreenContent and Screen enum]
    ROUTER --> UI[Shared Compose screens]
    UI --> FI[FoundItemRepository interface]
    UI --> CDI[ClaimDisputeRepository interface]
    FI --> SFI[SupabaseFoundItemRepository]
    SFI --> PG[Supabase PostgREST tables and RPCs]
    SFI -. selected delegated methods .-> LOCAL[SqlDelightFoundItemRepository]
    CDI --> SCD[SupabaseClaimDisputeRepository]
    SCD --> PG
    SCD --> STORAGE[Private Supabase Storage bucket]
    LOCAL --> DB
    PG --> SQL[supabase/migrations policies and functions]
    STORAGE --> SQL
```

The dotted arrow shows a real delegation present in the code. It does not mean every remote operation is cached locally.

## Startup on Android and Desktop

1. Android starts `MainActivity.onCreate()`. Desktop starts `main()` in `desktopApp`.
2. Each platform calls its actual implementation of `createDatabaseDriver(...)` and creates `AppDatabase`.
3. Both entry points call the shared `App(database)` composable.
4. `App` collects `supabase.auth.sessionStatus`. While the session initializes, it shows a loading indicator. If there is no authenticated session, it shows `AuthScreen`.
5. After authentication, `App` loads the current profile. It shows a profile loading, missing, or error state as appropriate.
6. During composition, before the authentication and profile-state UI branches are selected, `App` constructs `SupabaseFoundItemRepository` around `SqlDelightFoundItemRepository` and constructs `SupabaseClaimDisputeRepository`. This construction does not mean feature screens are visible yet. Feature screens are displayed only after authentication and successful profile loading.
7. At widths of 600 dp or more, `App` uses a navigation rail. At smaller widths, it uses a bottom navigation bar.

## Compose UI in this project

Compose UI is described with Kotlin functions marked `@Composable`. For example, `HomeScreen` describes the home layout and calls other composables such as `Text`, `Button`, and `AppCard`.

Compose **state** stores values that can change, such as the selected screen, loaded profile, or current form text. When state read by a composable changes, Compose can **recompose** that part of the UI: it runs the composable again to display the new state. `remember` keeps a value across recompositions while its call remains in the composition. `LaunchedEffect` starts coroutine work tied to the presence of a composable and restarts it when its keys change. This project uses these APIs for session observation, loading data, and screen form state.

`ScreenContent` in `App.kt` acts as a simple router. It matches a `Screen` enum value and calls the corresponding screen composable. It passes callbacks for navigation and repository objects for data work. `AppNavigation` draws the navigation controls and calls the supplied navigation callback.

## Repositories and dependency construction

A **repository** is an object that provides data operations behind a stable interface. A screen can ask for `getFoundItems()` without knowing whether the data comes from SQLite or Supabase.

- `FoundItemRepository` defines item and claim operations.
- `ClaimDisputeRepository` defines dispute and evidence operations.
- `SupabaseFoundItemRepository` and `SupabaseClaimDisputeRepository` implement these interfaces using Supabase.
- `SqlDelightFoundItemRepository` implements item/claim operations against SQLite.
- `InMemoryFoundItemRepository` is another implementation, but no production call site for it was found.

The project uses **manual dependency construction**, not a dependency injection framework. `App` creates repository objects and passes them as function parameters to screens. This keeps the dependency path visible, though `App` currently has several responsibilities.

The active item repository is constructed as `SupabaseFoundItemRepository(SqlDelightFoundItemRepository(database))`. The Supabase implementation overrides item reads/inserts, claim reads/submission, staff name lookup, and claim review. It delegates `updateClaimStatus`, `rejectOtherPendingClaims`, and `updateItemStatus` to its local repository. Staff review UI invokes `reviewClaim`, which performs the remote RPC.

## Supabase responsibilities

`SupabaseClient.kt` builds one client and installs Auth, PostgREST, Storage, and Compose Auth with Google native login.

- **Supabase Auth** manages signed-in sessions, email registration/login/logout, and Google authentication.
- **PostgREST** is the API used to select/insert rows in Supabase tables and call PostgreSQL functions exposed as RPCs.
- **RPC** means a database function invoked through the API. In this app, `submit_claim` and `review_claim` centralize important multi-row operations in SQL.
- **Row Level Security (RLS)** is a database feature that filters or blocks row operations based on policies, commonly using the authenticated user ID. UI role checks improve the interface but are not a security boundary. The SQL functions and deployed policies must enforce access on the server.
- **Supabase Storage** stores dispute evidence in the private `claim-dispute-evidence` bucket. Its policies and database reservations constrain permitted upload/read paths.

The checked-in migrations define staff helpers, some claim policies and functions, dispute tables and functions, evidence policies, and claimant-name access. In particular, `20261125231000_restrict_items_claims_table_grants.sql` grants the `authenticated` database role `SELECT`, `INSERT`, `UPDATE`, and `DELETE` on `public.items`; it grants `SELECT` on `public.claims`. These grants permit operations at the table-privilege layer. They do not by themselves establish which rows can be accessed when row-level security is enabled. `20261125222000_add_staff_claim_read_policy.sql` adds a claims `SELECT` policy whose `USING` expression permits a row when its `claimant_id` matches `auth.uid()` or `public.is_staff()` is true. This describes that policy's condition, not every effective claims policy or the complete deployed security configuration. The initial definitions for all referenced tables and the complete deployed RLS policies are not present here and still need verification in Supabase.

## SQLDelight responsibilities

SQLDelight reads `.sq` files to generate typed Kotlin database APIs. `Item.sq` defines local item/claim tables and query statements. `.sqm` files describe local database migrations. `DatabaseFactory.kt` uses Kotlin Multiplatform `expect`/`actual`: common code declares that a platform implementation is needed; Android and JVM source sets provide actual drivers.

The app creates the local database at startup. However, current item browsing and reporting use Supabase, and claim submission/review use Supabase RPCs. The repository has some local data methods, but this code does not establish a complete offline synchronization feature. The meaning of `sync_status` should be confirmed with the development team.

## Authentication, profile, and roles

`AuthScreen` calls `AuthService` for email registration and login. Its Google button starts the configured Supabase Compose Auth flow. `App` observes the Supabase session status independently of the login screen, then calls `SupabaseProfileRepository.getCurrentProfile()` after authentication.

The profile repository reads the current user's row from `profiles`. `normalizeUserRole()` maps the database role text to `STUDENT`, `STAFF`, or `UNKNOWN`. Under current client-side checks, an `UNKNOWN` role is treated as not staff for item reporting and can see the report action. Claim disputes are student-only and staff claim review is staff-only in the client UI. These are UI rules, not proof of server permission. Whether Supabase allows an `UNKNOWN` user to insert an item depends on the complete deployed policies and remains unverified.

Client checks are for user experience. Actual security depends on Supabase grants, RLS policies, and RPC checks. The `review_claim` SQL function checks `is_staff()` itself, so hiding the staff screen is not its only protection.

## Known feature limits

- `ReportProblemScreen` says that problem reports cannot currently be submitted.
- `ReportItemScreen` says item photo upload is unavailable.
- Dispute evidence upload is implemented separately and supports JPEG, PNG, and WebP up to 5 MB, subject to repository and server validation.
- Dispute evidence is limited to three images per dispute: the shared picker stops selection at three, and the server-side reservation RPC rejects a fourth reservation. The finalization RPC rechecks that the caller owns the draft, the caller is a student, the dispute remains a draft, the related claim is still pending and belongs to someone else, and every reserved image exists with the expected metadata.
- The repository contains no initial Supabase schema migration for all core tables; deployed schema/policy details need separate confirmation.
