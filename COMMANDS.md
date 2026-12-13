# Command reference

All commands target Android 11–17 (API 30–37). Device support depends on installed apps, policies and exposed settings. An example is a query to enter. Select the result with a tap or Enter. Commands with arguments can also be selected first and completed in the input. Suggestions match package names, aliases, tokens, prefixes, acronyms and ordered characters.

**Verification key** — **E** ran on the Android 17 emulator, **A** ran in automated Android tests on API 30 and 37, **J** has a JVM test for parsing or computation, **B** built and still needs individual runtime checking. **S** in the access column means Shizuku API 13+ with explicit authorization, owner user and confirmation. **Local** uses ordinary Android APIs or local computation. **Intent** sends the request to a compatible activity. **Network state** uses ACCESS_NETWORK_STATE and sends no probes. A successful activity launch only means Android accepted the request.

## Applications

Replace `Chrome` with a visible app or package. Type `open` to browse apps or search directly, for example `sp`. In macros use a unique full app label or package name. Installed launchers from the current profile and the local recovery list are indexed. System and protected apps are excluded from disruptive commands.

| Example | Function and aliases | Access | Checked |
|---|---|---|---|
| `open Chrome` | Launch, also `launch` | Intent | E, A search |
| `appinfo Chrome` | Open app details | Intent | E via fallback |
| `grants Chrome` | Request system permission management or open app details → Permissions | Intent | E fallback |
| `permissions Chrome` | List requested permissions and grant flags | Local | B |
| `notifications Chrome` | Open per-app notification settings | Intent | B |
| `play Chrome` | Play listing in a compatible store or browser | Intent | B |
| `copy Chrome` | Copy package name | Local | B |
| `package Chrome` | Package ID, version, build code, target and minimum SDK, first install. Also `version`, `pkg`, `packages` | Local | B |
| `activities Chrome` | Declared activities and exported status | Local | B |
| `stop Slack` | Force-stop, also `kill` | S | E fixture |
| `restart Slack` | Validate launcher, stop and request launch. Also `rst`, for example `rst sl` | S | E fixture |
| `freeze Slack` | Disable an eligible user app | S | E fixture |
| `unfreeze Slack` | Enable only a recorded target | S | E fixture |
| `frozen` | List recovery records. Settings → Frozen apps offers direct recovery | Local | E records |
| `split Chrome` | Request adjacent launch from an existing multi-window session | Intent | B |

There is no supported guarantee of a two-app pair. Start split from Recents, then invoke Flux in multi-window and request the second app. The app, window manager and device decide whether to honor [adjacent launch](https://developer.android.com/reference/android/content/Intent#FLAG_ACTIVITY_LAUNCH_ADJACENT). `split Chrome Termux` is not a two-app operation.

## Device and developer reports

All are **Local**. Tap a field to copy the value, the copy icon for the complete report, or the download icon to choose a text file. Output can contain personal information. Review before sharing.

| Example | Values | Checked |
|---|---|---|
| `battery` or `battery report` | Percentage, charge status, temperature, voltage, health and technology | A, E |
| `memory` | Total, available and used RAM | E |
| `storage` | Data volume size, free-to-app space and used bytes | B |
| `cpu` | ABI list, processor count, SoC model on API 31+ | B |
| `uptime` | Elapsed time since boot including sleep | B |
| `device` | Manufacturer, model, Android, API, build, patch and locale | B |
| `metrics` | Physical mode, density, active and reported rates, font scale | B |
| `sensors` | Sensor names and vendors | B |
| `processes` | Android-visible process names and PIDs, usually restricted to the caller | B |
| `report` | Device, display, CPU, memory, storage, battery and uptime summary | B |

## Display and network

Writes require a restorable starting value. For example, an OEM-specific timeout or custom night schedule can prevent the change. Each setting has a single previous-value slot. Subsequent writes can replace it. Use Undo in the result or `restore`. Settings persistence is verified by reading the value back. This does not establish physical luminance, network availability or DNS server trust.

| Example | Accepted arguments or result | Access | Checked |
|---|---|---|---|
| `brightness 60` | 15–100 percent on the 8-bit Android setting, manual mode only | S | E, J |
| `adaptive off` | Adaptive brightness `on` / `off` | S | B |
| `timeout 10m` | Integer seconds or minutes, 15s–30m | S | E, J |
| `rotate on` | Auto-rotation `on` / `off` | S | B |
| `dark on` | System dark mode `on` / `off` | S | E, J |
| `dpi`, `font`, `refresh`, `orientation` | Open Display settings for manual adjustment where available | Intent | B |
| `ip` | Addresses on the active link | Network state | B |
| `connection` | Transport, validation, captive portal, metering | Network state | B |
| `resolvers` | DNS servers and Private DNS information | Network state | B |
| `wireless` | Wi-Fi signal, frequency and link speed if exposed | Network state | B |
| `connectivity` | Combined transport, link and DNS diagnostics | Network state | B |
| `dns automatic` | `automatic`, `off`, `cloudflare`, `google`, `quad9` or an ASCII hostname such as `dns.example.org` | S | E automatic, J validation |
| `restore dns` | `dns`, `brightness`, `adaptive`, `timeout`, `rotate` or `dark` | S | E DNS, brightness, timeout, dark |

DNS presets map to `one.one.one.one`, `dns.google` and `dns.quad9.net`. Strict Private DNS can interrupt networking. Restore from Flux or Android network settings. Direct density changes and reset, forced orientation, font scale and refresh-rate writes are intentionally unavailable. These aliases open Android's display page. No background watchdog or automatic rollback is claimed.

## Android settings

All entries use **Intent** on API 30+. The literal command is also the example. Android resolves the destination at launch. An unavailable or restricted destination produces a visible error or the indicated fallback.

| Commands | Destination in order | Checked |
|---|---|---|
| `settings`, `wifi`, `bluetooth` | System settings, Wi-Fi, Bluetooth | B, J Wi-Fi ranking |
| `hotspot`, `vpn` | Tethering with wireless fallback, VPN | B |
| `developer`, `debug` | Developer options, including the Wireless debugging row. Enable developer options first | B |
| `accessibility`, `notices` | Accessibility, notification listener access | B |
| `apps`, `defaults`, `keyboard` | App management, default apps, input methods | B |
| `optimization` | Battery optimization | E |
| `display`, `sound`, `disk` | Display, sound, internal storage | B |
| `security`, `language`, `date` | Security, languages, date and time | B |
| `wellbeing` | Digital Wellbeing with Google Wellbeing fallback | B, Google intent resolved on API 37 |

## Utilities

All work offline except requests handed to an external browser. Text arguments are trimmed at the edges. The command input is limited to 4096 characters.

| Example | Syntax and aliases | Access | Checked |
|---|---|---|---|
| `calc 1250 * 0.085` | Live preview with `eq 5+5`, `=5+5`, `= 5 + 5`, `math 5+5` or bare `99/3`. Parentheses, +, −, *, /, right-associative ^ and postfix %. `200*5%` gives 10 | Local | A, J |
| `100 km to miles` | Also `convert 0 c to f`. Use `number unit to unit` | Local | J |
| `zone 14:30 America/New_York to Europe/London` | Also `tz`. Source date defaults to today there. Use `2026-12-12T14:30` for a specific date | Local | J |
| `unix` | Also `epoch`. Omit the argument or use `now`, seconds or an ISO instant like `2026-12-12T00:00:00Z` | Local | J |
| `days 2026-12-12 +7` | Add signed integer days to an ISO date or `today` | Local | J |
| `uuid` | Random UUID | Local | B |
| `base64 Hello`, `decode SGVsbG8=` | UTF-8 encoding (also `b64`) and decoding | Local | J decode |
| `json {"ok":true}` | Pretty-print JSON, bounded to 100 opening braces/brackets | Local | B |
| `encodeurl Hello World`, `decodeurl hello%20world` | UTF-8 form encoding with + for spaces | Local | B |
| `color #8B9DFF` | Six hex digits, `rgb 139 157 255` or `hsl 230 100 77` after `color` | Local | J |
| `search github kotlin coroutines` | `github`, `ddg` or `google` prefix. Google is the default | Intent | B |
| `url example.org` | HTTP or HTTPS only. Defaults to HTTPS | Intent | J validation |

Calculator inputs allow up to 256 characters and 47 nested levels. Results use floating-point arithmetic rounded to 13 significant digits for display. Use short unit symbols for predictable conversion.

* Length — m, km, cm, mm, mi, ft, in, yd
* Mass — kg, lb, g, oz
* Temperature — C, F, K
* Time — ms, s, min, h, days
* Data — MB, GB, MiB, GiB

## Flux and macros

`flux` opens settings, also `preferences` and `config`. **Local**, tested in the settings UI. Select **Macros → Create macro**. Give it a name, enter one command per step, and use the up arrows to reorder. For a local **Status** macro try `battery` then `memory`. This was executed on API 37. For a privileged sequence try `brightness 65`, `timeout 10m` and `open com.example.reader` with a real package installed and adaptive brightness off.

Macros accept 1–16 registered steps. Use exact IDs, aliases, app labels or package names. Use `calc`, `math`, `eq` or `=` for arithmetic and `convert` for conversions. Launches and restarts must come last. Editors, recursion and duplicate writes to one setting are rejected. Review the full sequence before confirming. Cancel stops future steps. Earlier changes remain until undone. Use `restore` per changed setting, or Frozen apps for package recovery. Change aliases and enabled status under **Commands**. Names and aliases are searchable. Favorites always reopen the command without saved free-text arguments.
