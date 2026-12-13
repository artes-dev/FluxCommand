package flux

import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Macro(
    val id: String,
    val name: String,
    val steps: List<String>,
    val stopOnFailure: Boolean = true,
) : Action {
    fun command() =
        Command(
            id,
            name,
            "${steps.size} actions",
            Group.MACRO,
            Symbol.MACRO,
            this,
            keywords = "macro " + name,
            confirm = true,
            result = ResultType.CHANGE,
        )
}

interface Capabilities {
    fun available(hit: Hit): Boolean
}

data class Progress(val index: Int, val total: Int, val action: String, val failure: String? = null)

class SequenceRunner(private val registry: Registry, private val capabilities: Capabilities) {
    fun plan(macro: Macro): List<Hit> {
        require(macro.steps.size in 1..16) { "Choose 1–16 actions" }
        val changes = mutableSetOf<Action>()
        return macro.steps.mapIndexed { i, line ->
            require(line.length <= 512) { "Step too long" }
            val hit =
                try {
                    registry.resolve(line)
                } catch (e: Exception) {
                    error("Check step ${i+1}: invalid command or argument")
                }
            require(hit.cmd.action !is Macro && hit.cmd.result != ResultType.EDITOR) {
                "No nested macros or editors"
            }
            require(
                hit.cmd.result != ResultType.LAUNCH && hit.cmd.action != Manage.RESTART ||
                    i == macro.steps.lastIndex
            ) {
                "Keep app launches last"
            }
            if (hit.cmd.action is Setting)
                require(changes.add(hit.cmd.action)) { "Change each setting once per macro" }
            require(capabilities.available(hit)) { "Unavailable at step ${i+1}: ${hit.cmd.name}" }
            hit
        }
    }

    suspend fun execute(
        macro: Macro,
        progress: (Progress) -> Unit,
        run: suspend (Hit) -> Unit,
    ): List<Progress> {
        val steps = plan(macro)
        return buildList {
            for ((i, step) in steps.withIndex()) {
                currentCoroutineContext().ensureActive()
                val item = Progress(i + 1, steps.size, step.title)
                progress(item)
                val finished =
                    try {
                        run(step)
                        item
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        item.copy(failure = e.message ?: "Failed")
                    }
                add(finished)
                if (finished.failure != null && macro.stopOnFailure) break
            }
        }
    }
}

private val syntax = Regex("[a-z][a-z0-9_-]{0,31}")

fun validate(c: Config, commands: List<Command>, apps: List<App>): Config {
    require(c.macros.sumOf { m -> m.steps.sumOf { it.length } } <= 48000)
    require(c.version == 1 && c.days in setOf(1, 7, 30, 90))
    require(
        c.theme in setOf("Dark", "Light", "System", "OLED") &&
            c.accent in setOf("Iris", "Amber", "Mint") &&
            c.position in setOf("Top", "Auto", "Bottom")
    )
    require(c.macros.size <= 40 && c.aliases.size <= 256 && c.favorites.size <= 300)
    val all = commands + c.macros.map { it.command() }
    val ids = all.map { it.id }.toSet()
    val names = all.flatMap { it.terms }.toSet()
    require(ids.size == all.size && c.disabled.all { it in ids && it != "flux" })
    require(c.aliases.all { (k, v) -> syntax.matches(k) && k !in names && v in ids }) {
        "Choose an unused lowercase alias"
    }
    require(
        c.favorites.all { key ->
            key.substringBefore(':') in ids && key.matches(Regex("[a-z0-9_-]+(:[A-Za-z0-9_.]+)?"))
        }
    )
    val registry = Registry(all, apps, c.copy(disabled = emptySet()))
    val runner =
        SequenceRunner(
            registry,
            object : Capabilities {
                override fun available(hit: Hit) = true
            },
        )
    c.macros.forEach { m ->
        require(
            m.id.matches(Regex("m-[a-f0-9]{12}")) &&
                m.name.length in 1..48 &&
                m.name.isNotBlank() &&
                m.name.none { it.isISOControl() }
        )
        runner.plan(m)
    }
    return c
}

fun decodeConfig(text: String, commands: List<Command>, apps: List<App>): Config {
    require(text.length <= 262144)
    var depth = 0
    var quoted = false
    var escaped = false
    for (ch in text) {
        if (escaped) {
            escaped = false
            continue
        }
        if (quoted && ch == '\\') {
            escaped = true
            continue
        }
        if (ch == '"') quoted = !quoted
        if (!quoted && ch in "[{") require(++depth <= 12)
        if (!quoted && ch in "]}") require(--depth >= 0)
    }
    val json = Json.parseToJsonElement(text)
    require(json is kotlinx.serialization.json.JsonObject && "version" in json)
    return validate(Json.decodeFromString<Config>(text), commands, apps)
}

val exportFormat = Json {
    encodeDefaults = true
    prettyPrint = true
}
