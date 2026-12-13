package flux

enum class Setting : Action {
    BRIGHTNESS,
    ADAPTIVE,
    TIMEOUT,
    ROTATE,
    DARK,
    DNS,
}

data object Restore : Action

enum class Network : Action {
    IP,
    CONNECTION,
    RESOLVERS,
    WIRELESS,
    CONNECTIVITY,
}

private val hostLabel = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")

fun validHost(host: String) =
    host.length in 3..253 &&
        '.' in host &&
        host.substringAfterLast('.').any { it in 'a'..'z' } &&
        host.split('.').all { hostLabel.matches(it) }

fun dnsValue(s: String): String {
    val value = s.lowercase()
    return when (value) {
        "cloudflare" -> "one.one.one.one"
        "google" -> "dns.google"
        "quad9" -> "dns.quad9.net"
        "automatic",
        "off" -> value
        else -> value.also { require(validHost(it)) }
    }
}

fun controls() = buildList {
    fun setting(op: Setting, name: String, arg: Arg.Value) {
        val dns = op == Setting.DNS
        add(
            Command(
                op.name.lowercase(),
                name,
                arg.example,
                if (dns) Group.NETWORK else Group.DISPLAY,
                if (dns) Symbol.NETWORK else Symbol.SCREEN,
                op,
                arg = arg,
                result = ResultType.CHANGE,
                capability = Capability.SHIZUKU,
                confirm = true,
                undo = "restore " + op.name.lowercase(),
                preview = { argValue ->
                    when (argValue) {
                        is Input.Amount ->
                            if (op == Setting.BRIGHTNESS) "${argValue.value}%"
                            else "${argValue.value/1000} seconds"
                        is Input.Toggle -> if (argValue.enabled) "On" else "Off"
                        is Input.Choice -> argValue.key
                        else -> null
                    }
                },
            )
        )
    }
    fun toggle(id: String) =
        Arg.Value("$id on | off") {
            require(it in listOf("on", "off"))
            Input.Toggle(it == "on")
        }
    setting(
        Setting.BRIGHTNESS,
        "Manual brightness",
        Arg.Value("brightness 60 · 15–100%") {
            Input.Amount(it.removeSuffix("%").toInt().also { n -> require(n in 15..100) })
        },
    )
    setting(Setting.ADAPTIVE, "Adaptive brightness", toggle("adaptive"))
    setting(
        Setting.TIMEOUT,
        "Screen timeout",
        Arg.Value("timeout 10m · 15s–30m") {
            require(it.matches(Regex("[0-9]{1,4}[sm]")))
            val ms = it.dropLast(1).toInt() * if (it.endsWith("s")) 1000 else 60000
            require(ms in 15000..1800000)
            Input.Amount(ms)
        },
    )
    setting(Setting.ROTATE, "Auto-rotation", toggle("rotate"))
    setting(Setting.DARK, "Dark mode", toggle("dark"))
    setting(
        Setting.DNS,
        "Private DNS",
        Arg.Value("dns automatic | off | cloudflare | google | quad9 | hostname") {
            Input.Choice(dnsValue(it))
        },
    )
    add(
        Command(
            "restore",
            "Restore a setting",
            "Previous value saved by Flux",
            Group.DISPLAY,
            Symbol.TIME,
            Restore,
            arg =
                Arg.Value("restore dns | brightness | adaptive | timeout | rotate | dark") {
                    Input.Choice(Setting.valueOf(it.uppercase()).name)
                },
            result = ResultType.CHANGE,
            capability = Capability.SHIZUKU,
            confirm = true,
        )
    )
    listOf(
            "dpi" to "Density & display size",
            "font" to "Font scale",
            "refresh" to "Refresh rate",
            "orientation" to "Orientation",
        )
        .forEach { (id, label) ->
            add(
                Command(
                    id,
                    label,
                    "Adjust in Android display settings",
                    Group.DISPLAY,
                    Symbol.SCREEN,
                    Action.Destination("DISPLAY_SETTINGS"),
                    result = ResultType.LAUNCH,
                )
            )
        }
    listOf(
            "Local IP addresses",
            "Active network",
            "DNS configuration",
            "Wi-Fi information",
            "Connectivity diagnostics",
        )
        .forEachIndexed { i, title ->
            val op = Network.entries[i]
            add(
                Command(
                    op.name.lowercase(),
                    title,
                    "Inspect active connection",
                    Group.NETWORK,
                    Symbol.NETWORK,
                    op,
                    keywords = if (i == 2) "dns" else if (i == 3) "wifi" else "internet",
                )
            )
        }
}

/** Reject writes when the previous system value could not pass the restore policy. */
fun restorable(op: Setting, prior: String): Boolean {
    val v = prior.toIntOrNull()
    return when (op) {
        Setting.ADAPTIVE,
        Setting.ROTATE -> v == 0 || v == 1
        Setting.TIMEOUT -> v != null && v in 15000..1800000
        Setting.DARK -> v != null && v in 0..2
        Setting.BRIGHTNESS -> v != null && v in 38..255
        Setting.DNS -> {
            val pieces = prior.split('|')
            pieces.size == 2 &&
                pieces.first() in setOf("off", "opportunistic", "hostname", "null") &&
                (validHost(pieces.last()) ||
                    pieces.last() == "null" && pieces.first() != "hostname")
        }
    }
}
