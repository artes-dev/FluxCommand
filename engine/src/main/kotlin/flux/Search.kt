package flux

import kotlin.math.min

private val separators = Regex("[^\\p{L}\\p{N}]+")
private val arithmetic = Regex("[+\\-−.(0-9][0-9.()%*/+^×÷−\\s-]*")

/** Accept compact calculator prefixes without stealing searches like "equalizer". */
private fun normalizeCommand(raw: String): String {
    val line = raw.trim()
    val prefixLength = when {
        line.startsWith('=') -> 1
        line.startsWith("eq", ignoreCase = true) && line.length > 2 &&
            (line[2].isWhitespace() || line[2] in "0123456789.(+-−") -> 2
        else -> return line
    }
    val expression = line.substring(prefixLength).trimStart()
    return if (expression.isEmpty()) line else line.take(prefixLength) + " " + expression
}

private data class Document(val title: String, val tags: String) {
    val words = (title + " " + tags).split(separators).filter(String::isNotEmpty)
    val acronym = words.joinToString("") { it.take(1) }

    fun score(q: String, tokens: List<String>): Int {
        if (q.isEmpty()) return 1
        if (title == q) return 180
        if (title.startsWith(q)) return 135
        if (tags == q) return 145
        if (acronym.startsWith(q)) return 110
        var total = 0
        for (t in tokens) {
            total +=
                when {
                    words.any { it.startsWith(t) } -> 97
                    tags.contains(t) || title.contains(t) -> 70
                    t.length >= 2 && subsequence(t, title) -> 42
                    else -> return 0
                }
        }
        return total / tokens.size
    }

    private fun subsequence(q: String, text: String): Boolean {
        var i = 0
        for (c in text) if (c == q[i] && ++i == q.length) return true
        return false
    }
}

class Registry(val commands: List<Command>, val apps: List<App>, val config: Config) {
    private val byId = commands.associateBy { it.id }
    private val byPackage = apps.associateBy { it.pkg }
    private val enabled = commands.filter { it.id !in config.disabled || it.id == "flux" }

    private fun names(c: Command) = c.terms + config.aliases.filterValues { it == c.id }.keys

    private val verbs = enabled.flatMap { cmd -> names(cmd).map { it.lowercase() to cmd } }.toMap()
    private val docs = enabled.associateWith {
        Document(it.name.lowercase(), (names(it).joinToString(" ") + " " + it.keywords).lowercase())
    }
    private val index = apps.associateWith { Document(it.label.lowercase(), it.pkg.lowercase()) }

    init {
        require(byId.size == commands.size)
    }

    fun restore(key: String): Hit? {
        val cmd = byId[key.substringBefore(':')]?.takeIf { it in enabled } ?: return null
        if (cmd.arg is Arg.Application) {
            val target = byPackage[key.substringAfter(':')]?.takeIf(cmd.arg.accepts) ?: return null
            return Hit(cmd, Input.Target(target))
        }
        return Hit(cmd)
    }

    fun resolve(raw: String): Hit {
        val line = normalizeCommand(raw)
        val cmd =
            requireNotNull(verbs[line.substringBefore(' ').lowercase()]) {
                "Unknown or disabled command"
            }
        val value = line.substringAfter(' ', "").trim()
        val input =
            when (val arg = cmd.arg) {
                Arg.None -> {
                    require(value.isEmpty()) { "No arguments expected" }
                    Input.None
                }
                is Arg.Application -> Input.Target(resolveApp(value, arg.accepts))
                is Arg.Value -> arg.parse(value.ifEmpty { arg.default.orEmpty() })
            }
        return Hit(cmd, input)
    }

    fun resolveApp(text: String, accepts: (App) -> Boolean): App {
        val match = byPackage[text] ?: apps.singleOrNull { it.label.equals(text, true) }
        return requireNotNull(match?.takeIf(accepts)) {
            "Use an eligible, unambiguous app or package name"
        }
    }

    fun search(raw: String, recent: List<Usage> = emptyList()): List<Hit> {
        val query = normalizeCommand(raw)
        val q = query.lowercase()
        val usage =
            recent.withIndex().associate {
                it.value.key to (min(it.value.count, 12) + maxOf(0, 12 - it.index))
            }
        fun boost(hit: Hit) = (usage[hit.key] ?: 0) + if (hit.key in config.favorites) 22 else 0
        if (q.isEmpty()) {
            val seen = mutableSetOf<String>()
            return buildList {
                fun section(keys: Collection<String>, label: String) {
                    for (key in keys) if (seen.add(key))
                        restore(key)?.let { add(it.copy(section = label)) }
                }
                section(config.favorites, "Favorites")
                section(recent.take(8).map { it.key }, "Recent")
                section(
                    listOf("battery", "calc", "wifi", "device", "developer", "flux"),
                    "Suggested",
                )
                section(enabled.filter { it.arg !is Arg.Application }.map { it.id }, "Commands")
            }
        }
        val word = q.substringBefore(' ')
        val verb =
            when {
                arithmetic.matches(q) -> verbs["calc"]
                numericUnits.matches(q) -> verbs["convert"]
                else -> verbs[word]
            }
        val tail =
            if (verb != null && word !in verbs) query else query.substringAfter(' ', "").trim()
        val candidates = mutableListOf<Pair<Hit, Int>>()
        if (verb?.arg is Arg.Value && (tail.isNotEmpty() || verb.arg.default != null)) {
            val arg = verb.arg
            val hit = runCatching {
                val input = arg.parse(tail.ifEmpty { arg.default.orEmpty() })
                Hit(verb, input, verb.preview?.invoke(input) ?: tail.ifEmpty { arg.default })
            }
                .getOrElse { Hit(verb, hint = "Try  " + arg.example) }
            candidates += hit to 500
        }
        val tokens = q.split(' ')
        for ((cmd, doc) in docs) {
            if (
                cmd.arg is Arg.Application ||
                    (cmd == verb &&
                        cmd.arg is Arg.Value &&
                        (tail.isNotEmpty() || cmd.arg.default != null))
            )
                continue
            val rank =
                if (verbs[q] == cmd) 220
                else if (q.length >= 3 && cmd.id.startsWith(q)) 165 else doc.score(q, tokens)
            if (rank > 0) Hit(cmd).let { candidates += it to rank + boost(it) }
        }
        val specific = verb?.takeIf { it.arg is Arg.Application }
        val appQuery = if (specific != null) tail.lowercase() else q
        val appTokens = appQuery.split(' ')
        val appVerb = specific ?: verbs["open"]
        if (appVerb?.arg is Arg.Application) {
            val arg = appVerb.arg
            for ((app, doc) in index) {
                if (!arg.accepts(app)) continue
                val score = doc.score(appQuery, appTokens)
                if (score > 0)
                    Hit(appVerb, Input.Target(app)).let {
                        candidates += it to score + boost(it) + if (specific != null) 250 else 0
                    }
            }
        }
        if (specific == null && !q.contains(' '))
            for (cmd in enabled) {
                if (cmd.arg is Arg.Application && names(cmd).any { it.startsWith(q) })
                    candidates += Hit(cmd, hint = "Select an application") to 90
            }
        val ranked = candidates.sortedByDescending { it.second }.map { it.first }
        return ranked.groupBy { it.section }.values.flatten()
    }

    private companion object {
        val numericUnits = Regex("[-.0-9]+\\s*[a-z]+\\s+to\\s+.+")
    }
}
