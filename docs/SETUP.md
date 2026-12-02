# Development setup

This project builds an Android application and a Desktop (JVM) application from shared Kotlin Multiplatform code.

## Required tools

The project pins the Gradle wrapper to 9.5.1 (`gradle/wrapper/gradle-wrapper.properties`) and the Gradle daemon JVM to Azul JDK 21 (`gradle/gradle-daemon-jvm.properties`). The daemon JDK is the Java runtime Gradle itself uses; it is separate from the JVM bytecode target of compiled code. As a practical starting point, install or allow Gradle's configured resolver to obtain the daemon JDK, and install:

- A JDK 21 runtime for the Gradle daemon. The daemon configuration specifies Azul as the vendor; the repository includes toolchain resolver URLs.
- Android Studio with Android SDK platform 37 available. The version catalog sets compile SDK 37, minimum SDK 26, and target SDK 37. An Android emulator or device is needed to run the app.
- Git and a terminal. On Windows, use the included `gradlew.bat` wrapper.
- Supabase project configuration described below.

The Android app and shared Android target explicitly set JVM bytecode target 11 in their Gradle files. The desktop module does not explicitly declare a JVM bytecode target in `desktopApp/build.gradle.kts`; do not assume it is 11 without checking the effective Gradle/Kotlin configuration. This project currently configures Android and JVM targets only. Check the Gradle, AGP, Kotlin, and Compose versions in `gradle/libs.versions.toml` if Gradle reports a compatibility issue.

## Configure local Supabase properties

`shared/build.gradle.kts` registers `generateSupabaseConfig`. It reads the root `local.properties` and requires these two properties:

```properties
SUPABASE_URL=<your Supabase project URL>
SUPABASE_PUBLISHABLE_KEY=<your Supabase publishable key>
```

Add them to your local root `local.properties` alongside the Android SDK path if Android Studio has created that file. Do not copy real values into documentation, source control, screenshots, or public issue reports. `.gitignore` excludes `local.properties`; verify it remains untracked before committing.

The build task generates `SupabaseConfig.kt` under `shared/build/`. Do not edit or commit that generated file. The publishable key is intended for client use, but access control must come from correct Supabase policies and server-side validation; never put a service-role key in the app.

Google sign-in also needs the matching Google provider/project configuration in Supabase and an appropriate OAuth client setup. `shared/src/commonMain/kotlin/com/example/mockup_mobapp/data/remote/SupabaseClient.kt` currently contains a hard-coded Google server client ID; it is not read from `local.properties` or Gradle properties. Verify that this ID matches the intended Google/Supabase provider configuration. The complete external provider setup is not documented in this repository and must be confirmed with the project administrator/provider console. Never place a Google client secret in the app or documentation.

## Configure release signing

`androidApp/build.gradle.kts` reads these Gradle properties for its release signing configuration:

```properties
RELEASE_STORE_FILE=<path to keystore file>
RELEASE_STORE_PASSWORD=<keystore password>
RELEASE_KEY_ALIAS=<key alias>
RELEASE_KEY_PASSWORD=<key password>
```

Store them in a user-level Gradle properties file (for example, `%USERPROFILE%\.gradle\gradle.properties` on Windows) or another private Gradle property source. Keep the keystore file outside the repository. The Gradle build script calls `.get()` for these properties while configuring the signing config, so Android Gradle configuration may require them even when a debug task is requested; if a task reports a missing signing property, configure all four before rerunning it.

Never commit:

- Keystore files such as `.jks` or `.keystore`.
- Keystore or key passwords, signing aliases if your team treats them as private, or private keys.
- Supabase service-role keys, access tokens, OAuth client secrets, or other server credentials.
- A populated local `local.properties` file.

If signing values are put into a project-level properties file instead of the user-level Gradle file, add/verify a Git ignore rule before writing any values there. Do not put secrets in Kotlin, SQL, Markdown, Gradle build scripts, or command lines that may be saved in shell history.

## Run the Android app

1. Open the project in Android Studio and allow Gradle sync, or open PowerShell in the project root.
2. Ensure `local.properties` has the Supabase URL and publishable key and that Android SDK path is configured.
3. Start an emulator or connect a device with USB debugging enabled.
4. Build and install the debug app:

```powershell
.\gradlew.bat :androidApp:installDebug
```

To build only the debug APK without installing it:

```powershell
.\gradlew.bat :androidApp:assembleDebug
```

The APK is normally written under `androidApp/build/outputs/apk/debug/`.

## Run the Desktop app

From the project root in PowerShell:

```powershell
.\gradlew.bat :desktopApp:run
```

The desktop launcher creates a local SQLite database under the user's home directory in `.mockup_mobapp/lost_found.db`. The application still requires network access and valid Supabase configuration for its remote data features.

## Build a release APK

1. Configure all four `RELEASE_*` signing properties and ensure the referenced keystore exists.
2. From the project root run:

```powershell
.\gradlew.bat :androidApp:assembleRelease
```

The release APK is normally under `androidApp/build/outputs/apk/release/`. The current Android configuration sets `isMinifyEnabled = false`. Keep keystore and signing information private and make a secure backup according to your team's release process.

## Tests

The repository README lists these tasks:

```powershell
.\gradlew.bat :shared:jvmTest
.\gradlew.bat :shared:testAndroidHostTest
```

This documentation task did not run builds or tests. Confirm test task names with Gradle if the project configuration changes.

## Before committing

- Run `git status` and confirm `local.properties`, keystores, passwords, generated build output, and tokens are not staged.
- Commit documentation and source separately when practical, so reviewers can inspect the documentation scope independently.
- Do not use the Supabase service-role key in this client application. Use only the configured publishable key and enforce permissions with server-side policies/functions.
