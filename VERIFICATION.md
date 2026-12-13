# Implementation and verification

## 0.1.2 · Live calculator prefixes

Typed [eq 5+5](screenshots/calculator-eq.png) and [=5+5](screenshots/calculator-equals.png) on an API 36.1 emulator. The first result displayed **10** while the keyboard remained open, before Enter. Replacing the expression updated the result without leaving the palette.

[14 engine tests](verification/engine-0.1.2.xml) and [11 Android tests](verification/android-36-calculator.txt) passed. Debug, minified release and lint builds passed. Lint reported no errors or warnings.

[Pixel 11 Pro Fold](verification/pixel-0.1.2.txt) verified the APK checksum and installed 0.1.2 over 0.1.1. Flux remains the default assistant with a 500 ms Power hold. The live calculator UI was tested on the emulator only.

Debug APK SHA-256 `84171177f9051a7b87b4efc10da236878f45bc7ec7965c0e7b6101105ac187fb`

## 0.1.1 · Power-button support

The API 36.1 emulator routed a simulated 900 ms Power key hold to Flux through ACTION_ASSIST after it became the default assistant. A repeated 850 ms hold from Home brought the app back, cleared the previous text and reopened the keyboard. [Emulator evidence](verification/android-36-power.txt) · [Screenshot](screenshots/power-hold.png)

All 10 instrumentation tests passed, including assistant dispatch, ignoring extras and shortcut setup discovery. The 13 JVM tests, lint, debug build and unsigned minified release build passed. Lint reported one informational hint, no errors or warnings.

The debug build was installed as an update on the Pixel 11 Pro Fold. With explicit approval, the default digital assistant was switched from Google to Flux. Android reported Flux as the role holder and assistant activity and a 500 ms Power hold configured to invoke the assistant. [Configuration check](verification/pixel-assistant.txt). The physical phone was asleep. Actual button use on the Fold remains untested.

Debug APK SHA-256: `62f8159adf48cfee7d9be7de43f4bb5312f1f92800f9cc072c5a256360d3df16`

## 0.1.0 · Earlier baseline

12 December 2026 • Flux Command 0.1.0 • com.artesdev.fluxcommand

Android Studio project with Kotlin engine and Compose application modules, Gradle wrapper, Room schema, DataStore configuration, adaptive vector icon, AIDL, local macro editor, optional Shizuku and invocation controls. The debug app is signed with a development certificate. The minified release artifact is unsigned.

## Automated checks

| Check | Result |
|---|---|
| Debug build after each of four phases | Passed |
| Final debug, test APK, R8 release, JVM tests and lint | Gradle build successful |
| Debug signature | apksigner verification passed, APK Signature Scheme v2 |
| Engine JVM suite | 13 passed |
| API 30, 720 × 1280, 320 dpi | 8 instrumented tests passed |
| API 37, 1080 × 2400, 420 dpi | 8 instrumented tests passed |
| API 37, 2208 × 1840 override, dark | 8 instrumented tests passed |
| Android lint | 0 errors, 0 warnings, 1 informational shortcut-usage hint |

Test logs are in [verification](verification/). Android tests cover keyboard execution, recreation, exact and partial battery queries, launcher app resolution and actions, settings navigation, external prefill without execution, Room reopen and retention, and warm search. The engine suite covers syntax, aliases, ranking, argument boundaries, conversions, calculator errors, macros, fake capability denial, cancellation, binder state mapping, critical packages, rollback limits and configuration validation.

## Timing

Warm search over synthetic indexes, 120 warm-ups and 500 timed searches across eight queries. The Android benchmark measures the registry call in the debug process. It excludes package discovery, initial indexing, keyboard input, Flow scheduling, graphics and frames. Results are emulator measurements. They cannot establish end-to-end Pixel latency.

| Environment | Indexed apps | Median | p95 |
|---|---:|---:|---:|
| JVM | 505 | 0.074 ms | 0.196 ms |
| API 30 compact | 500 | 1.637 ms | 2.860 ms |
| API 37 compact | 500 | 0.524 ms | 2.701 ms |
| API 37 expanded | 500 | 0.460 ms | 2.771 ms |

Sample Android 17 debug activity starts observed with `am start -W` were about 0.5–0.9 s cold and 90–125 ms warm. These spot checks are not a controlled startup benchmark.

## Additional Android 17 checks

* Opened Chrome from Flux, toggled favorites with Ctrl D, confirmed dynamic IDs in Android's shortcut service and used explicit query intents.
* Installed the tile through the disposable emulator's status bar controls and verified System UI launched Flux. Granted overlay access in that emulator, opened Flux from the visible handle, long-pressed to stop it and removed the grant.
* Created and ran a battery and memory macro. Observed both results. Checked light and dark themes, keyboard-visible app results, expanded two-pane output, and a pending timeout confirmation across a live resize.
* Used the official Shizuku release asset v13.6.0 on the isolated API 37 emulator. Authorized via its dialog, read capabilities, stopped the server, observed connection loss, restarted it and confirmed reconnection on foreground return.
* Verified a 30-minute timeout changed to 10 minutes and restored to 30 using Undo. Confirmed manual brightness 102 → 153 → 102, night mode no → yes → no, and Private DNS unset → opportunistic → unset. Read back system values independently.
* Verified force-stop, restart and disable/enable with an expendable launcher fixture. Checked the foreground activity, stopped flag, enabled and disabled listings, and cleared recovery journal.
* Captured the [screenshots](screenshots/) from the running debug app. No physical device was modified. Tests used isolated AVDs. The original emulator was left alone.

## Remaining checks and limits

* The Pixel 11 Pro Fold, physical keyboard hardware, mechanical hinge, tabletop and OEM window policies remain unverified. The expanded run used a size override. No real two-app split pair, assistant role, global shortcut or accessibility service is claimed.
* Direct density, forced orientation, font and refresh writes remain unavailable without independent rollback. Use Android Display settings. App permissions may open app details. Wireless debugging opens Developer options. Activity and process visibility varies.
* Verify pinning on the intended launcher, document-provider import/export, denial and revocation on physical devices, fork compatibility, OEM settings, strict DNS providers, accessibility, thermal and long-term battery performance before wider release. Commands tested only in code are marked in [COMMANDS.md](COMMANDS.md).
* Release signing and Google Play review remain separate distribution work. Only the debug variant was installed and exercised.

Debug APK SHA-256 at verification time

```text
ffea9a24cb42c04b35e04b98b1cdb1361bc010fe0e230a276fcef9902bf8768e
```
