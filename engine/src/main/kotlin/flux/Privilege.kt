package flux

enum class Connection(val label: String) {
    ABSENT("Not installed"),
    IDLE("Start Shizuku"),
    ASK("Authorization needed"),
    DENIED("Permission denied"),
    READY("Connected"),
    LOST("Connection lost"),
    OLD("Unsupported version"),
    UNAVAILABLE("Operation unavailable"),
}

fun connection(
    installed: Boolean,
    alive: Boolean,
    version: Int,
    authorized: Boolean,
    denied: Boolean,
    lost: Boolean = false,
) =
    when {
        !alive && lost -> Connection.LOST
        !alive && !installed -> Connection.ABSENT
        !alive -> Connection.IDLE
        version < 13 -> Connection.OLD
        authorized -> Connection.READY
        denied -> Connection.DENIED
        else -> Connection.ASK
    }

const val MANAGER = "moe.shizuku.privileged.api"
const val SELF = "com.artesdev.fluxcommand"
private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

fun safePackage(pkg: String, userApp: Boolean, protected: Set<String> = emptySet()) =
    userApp &&
        pkg.length <= 220 &&
        packagePattern.matches(pkg) &&
        pkg !in protected &&
        pkg != SELF &&
        pkg != MANAGER &&
        !pkg.startsWith("com.android.") &&
        !pkg.contains("shizuku", true)

enum class Manage : Action {
    INFO,
    PERMISSION_SETTINGS,
    PERMISSIONS,
    NOTIFICATIONS,
    STORE,
    COPY,
    DETAILS,
    ACTIVITIES,
    STOP,
    RESTART,
    FREEZE,
    UNFREEZE,
    FROZEN,
    SPLIT,
}

fun appCommands() = buildList {
    fun app(
        id: String,
        title: String,
        op: Manage,
        result: ResultType = ResultType.INLINE,
        aliases: List<String> = emptyList(),
        keywords: String = "",
    ) {
        val privileged = op in listOf(Manage.STOP, Manage.RESTART, Manage.FREEZE, Manage.UNFREEZE)
        val arg =
            if (op == Manage.FROZEN) Arg.None
            else
                Arg.Application {
                    when (op) {
                        Manage.UNFREEZE -> it.frozen
                        Manage.FREEZE,
                        Manage.RESTART,
                        Manage.STOP -> it.eligible && it.launchable && !it.frozen
                        Manage.SPLIT -> it.launchable && !it.frozen
                        else -> true
                    }
                }
        add(
            Command(
                id,
                title,
                "Choose an app",
                Group.APPS,
                if (privileged) Symbol.POWER else Symbol.INFO,
                op,
                aliases,
                keywords,
                arg,
                if (privileged) ResultType.CHANGE else result,
                if (privileged) Capability.SHIZUKU
                else if (op == Manage.SPLIT) Capability.WINDOW else Capability.LOCAL,
                privileged,
                if (op == Manage.FREEZE) "unfreeze" else null,
            )
        )
    }
    app("appinfo", "App settings", Manage.INFO, ResultType.LAUNCH)
    app("grants", "App permission settings", Manage.PERMISSION_SETTINGS, ResultType.LAUNCH)
    app("permissions", "Permissions", Manage.PERMISSIONS, keywords = "grants")
    app("notifications", "Notification settings", Manage.NOTIFICATIONS, ResultType.LAUNCH)
    app("play", "Play Store", Manage.STORE, ResultType.LAUNCH)
    app("copy", "Copy package name", Manage.COPY, ResultType.CLIPBOARD)
    app(
        "package",
        "Package details",
        Manage.DETAILS,
        aliases = listOf("version", "pkg", "packages"),
    )
    app("activities", "Declared activities", Manage.ACTIVITIES)
    app("stop", "Force stop", Manage.STOP, aliases = listOf("kill"))
    app("restart", "Restart", Manage.RESTART, aliases = listOf("rst"))
    app("freeze", "Freeze", Manage.FREEZE)
    app("unfreeze", "Unfreeze", Manage.UNFREEZE)
    app("frozen", "Frozen applications", Manage.FROZEN)
    app("split", "Open adjacent", Manage.SPLIT, ResultType.LAUNCH)
}
