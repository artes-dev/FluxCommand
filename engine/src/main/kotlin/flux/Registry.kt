package flux

import kotlinx.serialization.Serializable

enum class Group(val label: String) {
    APPS("Applications"),
    DEVICE("Device"),
    TOOLS("Utilities"),
    SETTINGS("Android settings"),
    DISPLAY("Display"),
    NETWORK("Network"),
    DEV("Developer"),
    MACRO("Macros"),
    FLUX("Flux Command"),
}

enum class Symbol {
    APP,
    INFO,
    SEARCH,
    CALC,
    WIFI,
    BLUETOOTH,
    SETTINGS,
    KEY,
    SCREEN,
    BATTERY,
    CODE,
    TIME,
    STORAGE,
    SECURITY,
    NETWORK,
    SOUND,
    MACRO,
    STAR,
    POWER,
    COPY,
}

enum class ResultType {
    INLINE,
    LAUNCH,
    CLIPBOARD,
    CHANGE,
    EDITOR,
}

enum class Capability {
    LOCAL,
    SHIZUKU,
    WINDOW,
}

sealed interface Input {
    data object None : Input

    data class Target(val app: App) : Input

    data class Text(val value: String) : Input

    data class Amount(val value: Int) : Input

    data class Toggle(val enabled: Boolean) : Input

    data class Choice(val key: String) : Input
}

data class App(
    val pkg: String,
    val label: String,
    val eligible: Boolean = false,
    val frozen: Boolean = false,
    val launchable: Boolean = true,
)

interface Action {
    data object Launch : Action

    data object Preferences : Action

    data class Destination(val intent: String, val fallback: String? = null) : Action

    class Compute(val transform: (String) -> String) : Action
}

sealed interface Arg {
    data object None : Arg

    data class Application(val accepts: (App) -> Boolean = { it.launchable && !it.frozen }) : Arg

    data class Value(
        val example: String,
        val default: String? = null,
        val parse: (String) -> Input,
    ) : Arg
}

data class Command(
    val id: String,
    val name: String,
    val description: String,
    val group: Group,
    val icon: Symbol,
    val action: Action,
    val aliases: List<String> = emptyList(),
    val keywords: String = "",
    val arg: Arg = Arg.None,
    val result: ResultType = ResultType.INLINE,
    val capability: Capability = Capability.LOCAL,
    val confirm: Boolean = false,
    val undo: String? = null,
    val preview: ((Input) -> String?)? = null,
) {
    val terms = listOf(id) + aliases
}

data class Hit(
    val cmd: Command,
    val input: Input = Input.None,
    val hint: String? = null,
    val section: String = cmd.group.label,
) {
    val app
        get() = (input as? Input.Target)?.app

    val key
        get() = cmd.id + (app?.let { ":" + it.pkg } ?: "")

    val title
        get() =
            app?.let { if (cmd.id == "open") it.label else cmd.name + " · " + it.label } ?: cmd.name

    val detail
        get() = hint ?: app?.pkg ?: cmd.description

    val incomplete
        get() =
            input == Input.None && cmd.arg !is Arg.None && (cmd.arg as? Arg.Value)?.default == null

    val syntax
        get() = cmd.id + (app?.let { " " + it.pkg } ?: "")
}

@Serializable
data class Config(
    val macros: List<Macro> = emptyList(),
    val version: Int = 1,
    val theme: String = "System",
    val accent: String = "Iris",
    val haptics: Boolean = true,
    val animate: Boolean = true,
    val keyboard: Boolean = true,
    val position: String = "Auto",
    val history: Boolean = true,
    val days: Int = 30,
    val favorites: Set<String> = emptySet(),
    val aliases: Map<String, String> = emptyMap(),
    val disabled: Set<String> = emptySet(),
)

data class Usage(val key: String, val count: Int, val time: Long)

fun baseCommands() = buildList {
    add(
        Command(
            "open",
            "Open",
            "Launch an application",
            Group.APPS,
            Symbol.APP,
            Action.Launch,
            listOf("launch"),
            arg = Arg.Application(),
            result = ResultType.LAUNCH,
        )
    )
    add(
        Command(
            "flux",
            "Flux settings",
            "Appearance, commands and privacy",
            Group.FLUX,
            Symbol.SETTINGS,
            Action.Preferences,
            listOf("preferences", "config"),
            result = ResultType.EDITOR,
        )
    )
    val calculate = { s: String -> Calculator(s).evaluate() }
    add(
        Command(
            "calc",
            "Calculator",
            "Evaluate an expression",
            Group.TOOLS,
            Symbol.CALC,
            Action.Compute(calculate),
            listOf("math", "eq", "="),
            arg =
                Arg.Value("1250 * 0.085") {
                    calculate(it)
                    Input.Text(it)
                },
            preview = { calculate((it as Input.Text).value) },
        )
    )
    fun settings(
        id: String,
        name: String,
        action: String,
        icon: Symbol = Symbol.SETTINGS,
        keywords: String = "",
        fallback: String? = null,
    ) {
        add(
            Command(
                id,
                name,
                "Open Android settings",
                Group.SETTINGS,
                icon,
                Action.Destination(action, fallback),
                keywords = "settings $keywords",
                result = ResultType.LAUNCH,
            )
        )
    }
    settings("settings", "Android settings", "SETTINGS")
    settings("wifi", "Wi-Fi settings", "WIFI_SETTINGS", Symbol.WIFI, "wireless internet")
    settings("bluetooth", "Bluetooth settings", "BLUETOOTH_SETTINGS", Symbol.BLUETOOTH)
    settings(
        "hotspot",
        "Hotspot & tethering",
        "TETHER_SETTINGS",
        Symbol.NETWORK,
        fallback = "WIRELESS_SETTINGS",
    )
    settings("vpn", "VPN settings", "VPN_SETTINGS", Symbol.SECURITY)
    settings("developer", "Developer options", "APPLICATION_DEVELOPMENT_SETTINGS", Symbol.CODE)
    settings(
        "debug",
        "Wireless debugging · Developer options",
        "APPLICATION_DEVELOPMENT_SETTINGS",
        Symbol.CODE,
        "adb",
    )
    settings("accessibility", "Accessibility", "ACCESSIBILITY_SETTINGS")
    settings("notices", "Notification access", "ACTION_NOTIFICATION_LISTENER_SETTINGS")
    settings("apps", "Manage applications", "MANAGE_APPLICATIONS_SETTINGS", Symbol.APP)
    settings("defaults", "Default applications", "MANAGE_DEFAULT_APPS_SETTINGS", Symbol.APP)
    settings("keyboard", "Keyboard management", "INPUT_METHOD_SETTINGS", Symbol.KEY, "ime")
    settings(
        "optimization",
        "Battery optimization",
        "IGNORE_BATTERY_OPTIMIZATION_SETTINGS",
        Symbol.BATTERY,
    )
    settings("display", "Display settings", "DISPLAY_SETTINGS", Symbol.SCREEN)
    settings("sound", "Sound & vibration", "SOUND_SETTINGS", Symbol.SOUND)
    settings("disk", "Storage settings", "INTERNAL_STORAGE_SETTINGS", Symbol.STORAGE)
    settings("security", "Security & privacy", "SECURITY_SETTINGS", Symbol.SECURITY)
    settings("language", "Languages", "LOCALE_SETTINGS")
    settings("date", "Date & time", "DATE_SETTINGS", Symbol.TIME)
    settings("wellbeing", "Digital Wellbeing", "WELLBEING_SETTINGS", Symbol.TIME)
}
