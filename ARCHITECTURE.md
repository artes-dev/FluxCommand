# Architecture

## Boundaries

`:engine` is a Kotlin/JVM library targeting JVM 17. It depends on coroutines and kotlinx.serialization. `:app` contains the Android application, Compose surfaces, system adapters, AIDL and storage. The split lets a desktop or future Android utility reuse search and parsing without pulling in a device runtime. Small feature files within `:app` avoid creating a separate Gradle project for every command family.

| Source | Responsibility |
|---|---|
| engine / Registry, Search | Immutable app and command snapshots, typed arguments, hit identity, exact resolution, fuzzy retrieval and ordering |
| engine / Calculator, Utilities | Bounded recursive-descent arithmetic and deterministic conversions. UUID and clock commands read local sources |
| engine / Privilege, Controls | Connection mapping, package protection, validated display values, DNS and rollback policy |
| engine / Macros | Versioned configuration validation, capability interface, preflight, progress, cancellation and failure handling |
| app / Store | Application-scoped services, Room history, DataStore configuration, package broadcasts and bitmap cache |
| app / Model, Automation | ViewModel, selection, navigation, execution, confirmation, macro runner and reports |
| app / Applications, Diagnostics, SystemControls | Android APIs and verification of reversible settings |
| app / Bridge, ControlService, IControl.aidl | Official Shizuku connection and privilege boundary |
| app / MainActivity, Theme, Preferences, Editors | Palette, adaptive layout, keyboard controls, preferences, macro editor and document pickers |
| app / CommandTile, Invocation | User-triggered entry points, dynamic shortcuts and optional floating handle |

## Power-button invocation

MainActivity handles ACTION_ASSIST with CATEGORY_DEFAULT. Android owns the hardware gesture and calls the default assistant. Flux registers an activity only. It does not request a voice interaction service, screen capture, microphone, or accessibility permission. On a fresh invocation the single-task activity resets search and restores input focus. The only action allowed to prefill text is the public OPEN contract. During a confirmation or execution, the current operation takes precedence. The Invocation page checks RoleManager on resume and opens the system chooser.

## State and ordering

The Application is the composition root. The ViewModel receives it through the standard AndroidViewModel factory. No DI code generation is needed. A capability implementation checks the current bridge or window state during macro planning. The JVM tests substitute a fake implementation.

A package scan collects current-profile launcher entries, deduplicates packages and checks protected roles off the UI thread. Broadcasts invalidate the affected icon and rebuild the index. The cache retains up to 72 rendered icons. A mutex serializes package changes with scans so an in-flight freeze journal cannot be removed by reconciliation. A separate bridge mutex serializes Shizuku sessions.

DataStore and app snapshots produce a Registry on Dispatchers.Default. Indexed documents normalize titles and keywords once per snapshot. The query, recent keys and registry produce immutable Matches. Ranking includes exact IDs, aliases, prefixes, token and acronym matches, ordered subsequences, favorite status and bounded frequency and recency boosts. Results group by category ordered by the best hit. Application verbs first filter by eligibility. Empty queries deduplicate favorites, recent hits, suggestions and browseable commands. The UI ignores a result for a previous query.

Compose collects flows with lifecycle awareness. Selection, pending confirmation, query, progress and output are owned by the ViewModel. Lazy list position uses Compose saved state. WindowManager reports separating and half-open features. Flux confines its palette to the upper or left region and uses a preview pane from 720 dp of usable width. IME insets reduce available height. State survives activity recreation in the same process. Deliberately transient command text and confirmations are not a durable queue after process death.

A selection passes through argument completion, capability checks and any confirmation before dispatch. Command work runs on IO and activity handoff runs on Main. A report contains copyable labeled fields and optional recovery commands. A command that launches another activity finishes the palette on success. A macro returns a per-step summary and allows a launch only as its final action. It cannot force a background launch if Android declines.

## Persistence and failure handling

Room stores a counter and last-used timestamp per key. Queries return the latest 200 keys. Retention options are 1, 7, 30 and 90 days. Raw calculations, hostnames, URLs, diagnostic values, arbitrary query text and privileged app targets are excluded from history. User-created macro arguments and favorite package names are deliberately part of configuration.

Preferences DataStore holds versioned JSON. Imports are read with a size limit, checked for nesting and version, decoded strictly, and validated against known commands, app targets, aliases, limits and argument parsers. Replacement requires confirmation. Imports never run macros. Private recovery records use a synchronous SharedPreferences commit on IO so disk failure can prevent a system change. See [Shizuku recovery](SHIZUKU.md).

## Extending the library

1. Define a unique stable ID, readable metadata, aliases and an argument parser in an engine command family. Use `Arg.Application` for an eligible app or `Arg.Value` with a typed `Input` and optional default. A preview must be cheap, local and side-effect free.
2. Reuse `Action.Compute` for local computation or `Action.Destination` for a settings intent. A new capability needs an adapter and dispatch branch in Model. Introduce a narrow AIDL method only when the Android API is insufficient. Check the input again at that boundary.
3. Include the family in `allCommands()` and add parser, validation and result tests. Neither search nor the palette needs command-specific rendering for standard reports.
4. Keep command IDs stable for macros and history. Add migration logic before changing configuration version or Room schema. Keep the checked-in Room schemas and update [the reference](COMMANDS.md).

## Build choices

Versions are centralized in `gradle/libs.versions.toml`. The wrapper, AGP 9.5.2, Kotlin and Compose compiler 2.4.21, KSP 2.3.14 and Compose BOM 2026.11.01 form the tested stable set. Newer published versions were visible in repository metadata. This build favors the tested combination. Room 2.8.5, DataStore 1.3.0, Activity 1.13.0, Lifecycle 2.11.1, WindowManager 1.5.1, coroutines 1.11.0 and Shizuku 13.1.5 are pinned. Dependency sources include [Google Maven](https://maven.google.com/), [Kotlin](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/maven-metadata.xml) and [Shizuku on Maven Central](https://repo.maven.apache.org/maven2/dev/rikka/shizuku/api/maven-metadata.xml).

Material icons core is supplemented with 21 unmodified outlined vectors from the AndroidX 1.7.8 extended source artifact. This reduced debug APK size by approximately 30 MiB compared with shipping the full extended icon library. The adaptive launcher and tile mark are original vector resources.

## Instrumented tests

Use a fresh English-language emulator with Android Settings visible in the launcher. Replace `SERIAL` with its ADB serial. The UI suite creates local history in the test installation. The Room test uses its own database. The tests do not grant Shizuku access.

```sh
./gradlew :engine:test :app:assembleDebug :app:assembleDebugAndroidTest lint
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s SERIAL install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s SERIAL shell am instrument -w com.artesdev.fluxcommand.test/androidx.test.runner.AndroidJUnitRunner
adb -s SERIAL logcat -d -s FluxBenchmark:I
```
