<p align="center">
  <img src="docs/flux-command.png" width="100%" alt="Flux Command — Your Android command palette. A dark search window shows favorite apps, a battery report and a recent calculation.">
</p>

<p align="center">
  <strong>Android 11+</strong> · <strong>v0.1.2</strong> · No root required
</p>

<p align="center">
  <a href="https://github.com/artes-dev/FluxCommand/releases/latest"><strong>Download APK</strong></a> ·
  <a href="#hold-power-to-open-flux">Power key</a> ·
  <a href="COMMANDS.md">Commands</a> ·
  <a href="#optional-shizuku-controls">Shizuku</a>
</p>

# Flux Command

**Check a calculation without leaving your chat.** Open Flux over the conversation, type an expression, copy the answer and dismiss the palette. Your draft is still there. The same search bar finds apps, opens Android settings and runs your saved routines.

**New in 0.1.2** · Type `eq 5+5` or `=5+5` and **10** appears as you type. Change a number and the answer updates immediately. Press <kbd>Enter</kbd>, then tap the value to copy it.

<p align="center">
  <a href="screenshots/light-apps.png"><img src="screenshots/light-apps.png" width="30%" alt="Typing open ca finds Camera, Calendar and Contacts with their icons and package names."></a> &nbsp;
  <a href="screenshots/calculator-eq.png"><img src="screenshots/calculator-eq.png" width="30%" alt="Typing eq 5+5 shows 10 above the keyboard before pressing Enter."></a> &nbsp;
  <a href="screenshots/macro-output.png"><img src="screenshots/macro-output.png" width="30%" alt="A Status macro displays battery temperature, charge level and available memory together."></a>
</p>
<p align="center"><em>App search · Live calculator · Macros</em></p>

## Get started

**[Download the latest signed release APK](https://github.com/artes-dev/FluxCommand/releases/latest)** · [GitHub Actions](https://github.com/artes-dev/FluxCommand/actions/workflows/release.yml)

1. **Install Flux Command.** Under **Assets**, select the file ending in `-release.apk`. Open it on Android 11 or newer and follow the installation prompts. GitHub Actions builds and signs the APK for each versioned release.
2. **Try a command.** Open **Flux Command**, type `bat`, then choose **Battery report**. Tap a reading to copy it, or use the copy icon for the whole report.
3. **Make it a favorite.** Tap **⋯ → Add favorite** beside the result. Next time you open Flux, it will be there before you type.
4. **Pick a shortcut.** Type `flux` or tap the sliders to open **Flux settings → Invocation**. Start with the Quick Settings tile if you want to keep your current digital assistant.

App search, calculations, reports, settings shortcuts and local macros work without Shizuku. You can try all four steps without an account or overlay access.

> **Moving from an early test build?** If Android reports a signing conflict, export your configuration in Flux settings, unfreeze any frozen apps and restore any settings you want to undo **before uninstalling**. Removing Flux clears its local history and recovery records. Install the signed release, import your configuration and recheck your assistant and Shizuku settings. Future releases signed with the same key can update in place.

<details>
<summary><strong>Verify the release APK</strong></summary>

Download `SHA256SUMS` from the same release as the APK. In the folder containing both files, run `sha256sum -c SHA256SUMS` on Linux or `shasum -a 256 -c SHA256SUMS` on macOS. The filename should be followed by `OK`.

Every official APK uses the same signing certificate. To check it with [Android SDK Build Tools](https://developer.android.com/tools/apksigner), run `apksigner verify --print-certs Flux-Command-0.1.2-release.apk` with the filename you downloaded. Match the **certificate SHA-256 digest** against this value.

```text
2d78bb2bb9aa2fd0c71ec1d23509f787a5615549f4a5db9028fe427e0fb3f401
```

[Build checks, device coverage and known limits](VERIFICATION.md)

</details>

## What can I type?

Type a few letters of an app's name or package ID, then tap a result or press <kbd>Enter</kbd>. Type `open` to browse launchable apps. A command such as `notifications` narrows the list to app targets, so you can choose one without typing its full name.

| Try this | What you'll see |
| --- | --- |
| `open ca` | Matching apps such as Camera and Calendar. Select one to launch it. |
| `notifications Chrome` | Chrome's notification controls in Android settings. Substitute any visible app. |
| `wifi` · `bluetooth` · `vpn` | The corresponding settings page. |
| `=84 * 15%` | **12.6** in the palette. Handy for checking a tip. |
| `100 km to miles` · `convert 0 c to f` | A distance or temperature conversion, even offline. |
| `zone 14:30 America/New_York to Europe/London` | The London time for a 2:30 pm meeting in New York today. |
| `battery` · `memory` · `storage` | A focused report with individual values you can copy. |
| `ip` · `resolvers` · `connectivity` | Local addresses, DNS servers or a connection summary. |
| `package Chrome` · `permissions Chrome` | App version and target SDK, or requested permissions and grant status. |
| `color #8B9DFF` · `uuid` · `json {"ok":true}` | Color values, a new UUID or formatted JSON. |
| `search github kotlin coroutines` | A GitHub search opened in your browser. |

[Explore the full command reference](COMMANDS.md) for syntax, aliases, supported units, privileges and per-command test coverage.

## Hold Power to open Flux

On a Pixel, you can use the assistant gesture to bring up the palette while the phone is unlocked. **Choosing Flux replaces your current digital assistant for other gestures too.** Voice activation such as “Hey Google” may stop working.

1. In Flux, open **Settings → Invocation → Press and hold Power**.
2. Choose **Flux Command** as the default digital assistant. You can also reach the chooser through **Android Settings → Apps → Default apps → Digital assistant app**.
3. On the Pixel, open **Settings → System → Gestures → Press and hold power button** and select **Digital assistant**. Some versions call it **Hold for Assistant**.
4. With the screen unlocked, hold Power until the palette opens, release it and type.

To switch back, select your previous assistant in **Default apps**. Flux handles [Android's assistant intent](https://developer.android.com/reference/kotlin/androidx/core/role/RoleManagerCompat#ROLE_ASSISTANT). It ignores assistant extras and uses no microphone or key interception. [Gesture availability](https://support.google.com/pixelphone/answer/7443425?hl=en) varies by device. The [Power hold](screenshots/power-hold.png) was tested on an emulator. The role and gesture settings were confirmed on a Pixel 11 Pro Fold.

### Other ways to open the palette

| Shortcut | Setup |
| --- | --- |
| Quick Settings | Choose **Quick Settings tile → Add** on Android 13+. On Android 11–12, edit the panel and drag **Flux Command** into it. |
| Home screen | Choose **Home screen shortcut → Pin** on a supported launcher. |
| Favorite commands | Long-press the app icon for up to four favorites, subject to launcher limits. These prefill the palette so you can review the selection before running it. |
| Floating button | Choose **Floating button**, grant **Display over other apps**, then return and tap again. Long-press the button to stop it. It stays off after reboot. Some screens block overlays. |

## Make it yours

**Give a command a shorter name.** Open **Flux settings → Commands**, choose **Battery report**, enter `juice` under **Custom alias**, then tap **Save alias**. Now `juice` brings up the same report. You can also hide commands you never use.

**Build a two-step Status macro.** See battery and memory together, as in the [Status screenshot](screenshots/macro-output.png).

1. Open **Flux settings → Macros → Create macro** and name it **Status**.
2. Enter `battery` in **Step 1**. Tap **Add step** and enter `memory`.
3. Tap **Save macro**. Return to the palette, type `status`, select the macro and confirm the steps.

A macro can contain up to 16 registered commands. Put app launches last. Use **Stop on failure** to halt when a step fails. Cancelling skips future steps and leaves completed changes in place.

### Phones, foldables and tablets

Choose **System**, **Light**, **Dark** or **OLED**, then pick an accent and palette position. You can also adjust haptics, animations and whether the keyboard opens automatically. On a wide display, keep the matching commands on the left while reading a report on the right.

<p align="center">
  <a href="screenshots/expanded-battery.png"><img src="screenshots/expanded-battery.png" width="86%" alt="Wide dark palette with battery search results on the left and charge, temperature, voltage and health on the right."></a>
</p>
<p align="center"><em>Two-pane battery report on an expanded Android 17 emulator.</em></p>

### Physical keyboard

| Keys | Inside the palette |
| --- | --- |
| <kbd>↑</kbd> <kbd>↓</kbd> | Move through results |
| <kbd>Enter</kbd> or keypad Enter | Run the selection or fill in a command prefix |
| <kbd>Ctrl</kbd> + <kbd>K</kbd> | Open actions for the selected result |
| <kbd>Ctrl</kbd> + <kbd>D</kbd> | Add or remove a favorite |
| <kbd>Ctrl</kbd> + <kbd>,</kbd> | Open Flux settings |
| <kbd>Esc</kbd> | Close output or dismiss Flux |
| <kbd>Tab</kbd> / <kbd>Shift</kbd> + <kbd>Tab</kbd> | Move focus between controls |

These shortcuts work while Flux has focus. There is no global Ctrl+Space listener or accessibility shortcut. Android Back may hide the keyboard first.

## Optional Shizuku controls

With [Shizuku](https://shizuku.rikka.app/), you can change selected system settings and manage eligible user apps without rooting your phone. Flux asks for confirmation before making changes. Support depends on your device, Android policies and the active user.

| Goal | Command | Recovery |
| --- | --- | --- |
| Keep a recipe visible for longer | `timeout 10m` | `restore timeout` |
| Adjust brightness with adaptive brightness off | `brightness 60` | `restore brightness` |
| Turn on system dark mode | `dark on` | `restore dark` |
| Switch Private DNS providers | `dns cloudflare` | `restore dns` |
| Restart an unresponsive app | `restart Slack` | Save work first. Restarting can discard unsaved changes. |
| Temporarily disable an eligible app | `freeze Slack` | `unfreeze Slack` or **Flux settings → Frozen apps** |

Follow the [Shizuku setup guide](https://shizuku.rikka.app/guide/setup/), start the service, then tap the bolt in Flux. Choose **Request authorization** and review the prompt. Once connected, choose **Check capabilities**. You may need to start Shizuku again after rebooting.

**Before changing settings**, remember that Flux keeps one previous value per supported setting. Use **Undo** or the matching `restore` command. A strict DNS provider can interrupt connectivity. Unfreeze apps before clearing Flux data or uninstalling. [Read the recovery guide](SHIZUKU.md#recovery).

<details>
<summary><strong>See the connection check and confirmation screen</strong></summary>

<p align="center">
  <a href="screenshots/shizuku.png"><img src="screenshots/shizuku.png" width="38%" alt="Shizuku service status and capability check in Flux settings."></a> &nbsp;
  <a href="screenshots/confirmation.png"><img src="screenshots/confirmation.png" width="38%" alt="A timeout 10m request waits for the user to confirm or cancel the change."></a>
</p>

</details>

## Privacy and data

- **Local by default.** Flux has no account, analytics SDK, ads or Internet permission. Network reports use Android's existing connection state. Web searches, URLs and store links open an external app only when requested.
- **You control history.** Local ranking uses command IDs, eligible app targets, counts and last-use times. History excludes typed free-text arguments and report contents. Choose 1, 7, 30 or 90 days under **History retention**, turn off **Command history** to stop recording and ranking, or use **Clear history** to delete existing entries.
- **Portable settings.** Export and import configuration as readable JSON. The file includes favorites, aliases, package references and macro arguments. It excludes history, diagnostic results, permission grants, overlay state and recovery records. Keep exports private and review imported macros before running them. Android backup is disabled.
- **Sharing is deliberate.** Tap a report field to copy it or use the download icon to save a text file. Check for personal information before sharing. Your keyboard, clipboard manager and selected document provider have their own data policies.

## Build from source

For a ready-to-install copy, use [GitHub Releases](https://github.com/artes-dev/FluxCommand/releases/latest). To build locally, open the project in Android Studio with AGP 9.5 support and JDK 21. Install `platforms;android-37.1` and `build-tools;37.0.0`. Set `sdk.dir` in an untracked `local.properties` or configure `ANDROID_HOME`.

```sh
./gradlew --no-parallel :engine:test :app:lintRelease :app:assembleRelease
```

Gradle writes an optimized, unsigned APK to `app/build/outputs/apk/release/app-release-unsigned.apk`. Use your own signing key for local distribution. The official key stays out of the source tree.

<details>
<summary><strong>How maintainers publish a release</strong></summary>

The [Release APK workflow](https://github.com/artes-dev/FluxCommand/blob/main/.github/workflows/release.yml) runs the engine tests, release lint and R8 build on a clean Ubuntu runner. Running it manually on `main` checks the build without publishing.

1. Increment `versionCode` and set `versionName` in `app/build.gradle.kts`. Commit the changes to `main`.
2. Push a matching `vMAJOR.MINOR.PATCH` tag. For example, version `0.1.3` uses `git tag v0.1.3` followed by `git push origin v0.1.3`.
3. The signing job checks the package, version and alignment, signs the APK and verifies the pinned certificate. It publishes the signed APK and `SHA256SUMS` to GitHub Releases.

The tag-only `release` environment holds `ANDROID_KEYSTORE_BASE64` and `ANDROID_STORE_PASSWORD`. The PKCS#12 key alias is `fluxcommand`. Keep a separate secure backup of the original keystore and password for future updates.

</details>

<details>
<summary><strong>Open Flux from a keyboard or another app</strong></summary>

From a visible, user-initiated action, send an explicit intent. Use NEW_TASK from a non-Activity context. This is a version 1 open-only contract. The optional string extra `query` is truncated to 4096 UTF-16 code units. Omit it for the default palette. There is no result callback, execute flag, permission request, shell input or privileged exported service.

```kotlin
val open = Intent("com.artesdev.fluxcommand.OPEN")
    .setClassName("com.artesdev.fluxcommand", "com.artesdev.fluxcommand.MainActivity")
    .putExtra("query", "battery")
if (context !is Activity) open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
try {
    context.startActivity(open)
} catch (e: ActivityNotFoundException) {
    // Offer installation or let the user choose another action.
}
```

Android [background activity launch restrictions](https://developer.android.com/guide/components/activities/background-starts) still apply. An IME can bind its own gesture or hardware chord to the intent where allowed. No global keyboard or Flux Key compatibility is assumed. Avoid putting secrets in intents or example ADB commands. If execution or confirmation is in progress, Flux ignores a replacement query.

```sh
adb -s SERIAL shell am start -n com.artesdev.fluxcommand/.MainActivity -a com.artesdev.fluxcommand.OPEN --es query battery
```

</details>

<details>
<summary><strong>Package visibility, distribution and third-party notices</strong></summary>

The [visibility declarations](https://developer.android.com/training/package-visibility/declaring) cover launcher apps, Shizuku, VPN protection and app permission settings. Arbitrary non-launchable packages, other users and private profiles are outside the general index. Broadening this would require [Google Play package-visibility review](https://support.google.com/googleplay/android-developer/answer/10158779). The optional overlay uses SYSTEM_ALERT_WINDOW and [specialUse foreground service](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use). Review Play disclosures, foreground-service eligibility, privileged functionality, signing and device compatibility before distribution.

The bundled Material icon subset comes from the AndroidX 1.7.8 sources with the original notices. Apache 2.0 and Shizuku API MIT license text ship in [assets](app/src/main/assets/licenses).

</details>

[Command reference](COMMANDS.md) · [Shizuku setup and recovery](SHIZUKU.md) · [Architecture](ARCHITECTURE.md) · [Verification report](VERIFICATION.md)
