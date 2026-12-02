# Project structure

This is a Kotlin Multiplatform project with two application targets: Android and Desktop (JVM). Most of the application is written once in `shared` and reused by both targets.

## Top-level directories

| Path | Purpose |
|---|---|
| `androidApp/` | Android application module. It contains the Android manifest, launcher activity, app icons, Android resources, and Android application Gradle configuration. |
| `desktopApp/` | Desktop JVM application module. It contains the desktop `main()` entry point and Compose Desktop packaging configuration. |
| `shared/` | Kotlin Multiplatform library containing shared Compose UI, screens, navigation, models, repository contracts and implementations, Supabase integration, and SQLDelight schema. |
| `supabase/migrations/` | SQL migrations for Supabase functions, policies, grants, dispute tables, and evidence Storage. |
| `gradle/` | Gradle wrapper and version catalog. `libs.versions.toml` centralizes plugin and library versions. |
| `docs/` | Project documentation. |
| `.gradle/`, `.kotlin/`, `build/` | Local/generated Gradle and Kotlin build data. These are not application source. |
| `.idea/`, `.vscode/` | IDE and editor settings. |

## Gradle modules

### `androidApp`

`androidApp/src/main/kotlin/com/example/mockup_mobapp/MainActivity.kt` is the Android entry point. It creates an Android SQLDelight driver and `AppDatabase`, then calls the shared `App(database)`. `AndroidManifest.xml` declares the launcher activity and internet permission. `androidApp/build.gradle.kts` configures the Android app and release signing.

### `desktopApp`

`desktopApp/src/main/kotlin/com/example/mockup_mobapp/main.kt` is the desktop entry point. It creates a SQLite file in the user's `.mockup_mobapp` home directory, creates the shared `AppDatabase`, and displays `App(database)` in a Compose Desktop window. `desktopApp/build.gradle.kts` configures JVM dependencies and desktop distributions.

### `shared`

This module contains the code used by both applications. Its Gradle configuration targets Android and JVM. The platform-specific SQLDelight drivers are supplied in platform source sets, while feature UI and repositories are mostly in `commonMain`.

## Kotlin Multiplatform source sets

Kotlin Multiplatform **source sets** are directories of code compiled for one or more targets.

| Source set | Use in this project |
|---|---|
| `shared/src/commonMain/` | Shared app, UI, models, repositories, SQLDelight schema, and generated Supabase configuration. This code must use APIs available to all configured targets. |
| `shared/src/androidMain/` | Android implementations, including `AndroidSqliteDriver` and Android platform information. |
| `shared/src/jvmMain/` | Desktop/JVM implementations, including `JdbcSqliteDriver` and JVM platform information. |
| `shared/src/commonTest/` | Tests that can run against shared Kotlin code. |
| `shared/src/jvmTest/` | JVM-specific tests. |
| `shared/src/androidHostTest/` | Android host-side tests configured by the shared module. |
| `shared/src/commonMain/sqldelight/` | SQLDelight `.sq` schema/query files and `.sqm` local database migrations. |

There are no iOS or web targets configured in the current Gradle files.

## Where to find application code

| Need to find... | Look here |
|---|---|
| App startup, session handling, profile state, screen selection | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/App.kt` |
| Screen names and UI role checks | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/Screen.kt` |
| Bottom navigation and desktop navigation rail | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/AppNavigation.kt` |
| Login and registration | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/AuthScreen.kt` and `data/remote/AuthService.kt` |
| Home, search, report, item detail, account, activity, staff, and dispute screens | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/screens/` |
| Reusable UI pieces | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/components/` |
| Colors, typography, shapes | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/ui/theme/LostFoundTheme.kt` |
| Item, claim, dispute, profile types and role/status enums | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/model/` |
| Repository interfaces | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/domain/repository/` |
| Supabase client, authentication, and remote repositories | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/` |
| Local SQLDelight repository and driver declaration | `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/repository/` and `data/local/` |
| Local SQL schema and migrations | `shared/src/commonMain/sqldelight/com/example/mockup_mobapp/data/` |
| Remote database functions, policies, grants, and Storage setup | `supabase/migrations/` |
| Dependency versions and plugin aliases | `gradle/libs.versions.toml` |
| Supabase configuration generation | `shared/build.gradle.kts` |

## Important similarly named files

The active Compose navigation function is in the root package file `shared/src/commonMain/kotlin/com/example/mockup_mobapp/AppNavigation.kt`. There is also `shared/src/commonMain/kotlin/com/example/mockup_mobapp/navigation/AppNavigation.kt`, which currently contains an empty class in a different package. Do not confuse these files when searching.

## Local and remote data code

`Item.sq` defines local SQLite tables and queries. `SqlDelightFoundItemRepository` implements the repository interface using that database. The app currently constructs this repository and passes it into `SupabaseFoundItemRepository`; the remote repository overrides the main reads, inserts, and claim RPC calls. Some methods still delegate to the local repository. The current role of the local database should therefore be understood from the implementation, not assumed to be a complete offline mode.

Supabase migrations in this repository are not a complete initial schema dump. They assume existing Supabase objects such as `profiles`, `items`, and `claims`; the source of those initial definitions and all deployed policies needs confirmation.
