package flux

import java.net.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.*
import kotlin.math.*
import kotlinx.serialization.json.*

private data class UnitDef(val kind: String, val scale: Double, val offset: Double = 0.0)

private val units = buildMap {
    fun unit(names: String, type: String, n: Double, offset: Double = 0.0) {
        names.split(" ").forEach { put(it, UnitDef(type, n, offset)) }
    }
    unit("m meter meters", "length", 1.0)
    unit("km kilometers", "length", 1000.0)
    unit("mi mile miles", "length", 1609.344)
    unit("cm", "length", .01)
    unit("mm", "length", .001)
    unit("ft feet", "length", .3048)
    unit("in inches", "length", .0254)
    unit("yd yards", "length", .9144)
    unit("kg", "mass", 1.0)
    unit("lb lbs pounds", "mass", .45359237)
    unit("g", "mass", .001)
    unit("oz", "mass", .028349523125)
    unit("c celsius", "temp", 1.0)
    unit("f fahrenheit", "temp", 5.0 / 9, -32.0)
    unit("k kelvin", "temp", 1.0, -273.15)
    unit("ms", "time", .001)
    unit("s seconds", "time", 1.0)
    unit("min minutes", "time", 60.0)
    unit("h hours", "time", 3600.0)
    unit("days", "time", 86400.0)
    unit("gb", "bytes", 1e9)
    unit("mb", "bytes", 1e6)
    unit("gib", "bytes", 1073741824.0)
    unit("mib", "bytes", 1048576.0)
}

fun convert(s: String): String {
    val (n, from, to) =
        requireNotNull(
                Regex("([+-]?[0-9.]+)\\s*([a-z]+)\\s+to\\s+([a-z]+)").matchEntire(s.lowercase())
            )
            .destructured
    val a = units.getValue(from)
    val b = units.getValue(to)
    require(a.kind == b.kind)
    return number((n.toDouble() + a.offset) * a.scale / b.scale - b.offset) + " " + to
}

private fun color(s: String): String {
    val fields = s.lowercase().trim().split(Regex("[ ,()%]+")).filter { it.isNotEmpty() }
    val values =
        when (fields.first()) {
            "rgb" -> fields.drop(1).map { it.toInt().also { n -> require(n in 0..255) } }
            "hsl" -> {
                require(fields.size == 4)
                val (h, sat, l) = fields.drop(1).map(String::toDouble)
                require(h in 0.0..360.0 && sat in 0.0..100.0 && l in 0.0..100.0)
                val a = sat / 100 * min(l / 100, 1 - l / 100)
                listOf(0, 8, 4).map { n ->
                    val k = (n + h / 30) % 12
                    ((l / 100 - a * max(-1.0, minOf(k - 3, 9 - k, 1.0))) * 255).roundToInt()
                }
            }
            else ->
                s.removePrefix("#")
                    .also { require(it.matches(Regex("[A-Fa-f0-9]{6}"))) }
                    .chunked(2)
                    .map { it.toInt(16) }
        }
    require(values.size == 3)
    val (r, g, b) = values.map { it / 255.0 }
    val hi = maxOf(r, g, b)
    val lo = minOf(r, g, b)
    val d = hi - lo
    val l = (hi + lo) / 2
    val sat = if (d == 0.0) 0.0 else d / (1 - abs(2 * l - 1))
    val hue =
        when {
            d == 0.0 -> 0.0
            hi == r -> (g - b) / d
            hi == g -> (b - r) / d + 2
            else -> (r - g) / d + 4
        }
    return "#" +
        values.joinToString("") { it.toString(16).padStart(2, '0').uppercase() } +
        "\nRGB " +
        values.joinToString() +
        "\nHSL " +
        listOf((hue * 60 + 360) % 360, sat * 100, l * 100).joinToString {
            it.roundToInt().toString()
        }
}

fun checkedUrl(value: String): String {
    val uri = URI(if ("://" in value) value else "https://$value")
    require(
        uri.scheme.lowercase() in listOf("http", "https") &&
            uri.host != null &&
            uri.userInfo == null
    )
    return uri.toASCIIString()
}

data object Browse : Action

fun tools() = buildList {
    fun tool(
        id: String,
        name: String,
        example: String,
        aliases: List<String> = emptyList(),
        preview: Boolean = false,
        compute: (String) -> String,
    ) {
        val arg =
            if (example.isBlank()) Arg.None
            else
                Arg.Value(example, if (id == "unix") "now" else null) {
                    require(it.isNotEmpty())
                    if (
                        preview ||
                            id in listOf("decode", "json", "decodeurl", "days", "zone", "unix")
                    )
                        compute(it)
                    Input.Text(it)
                }
        add(
            Command(
                id,
                name,
                example.ifBlank { "Generate locally" },
                Group.TOOLS,
                Symbol.CODE,
                Action.Compute(compute),
                aliases,
                arg = arg,
                preview = if (preview) { i: Input -> compute((i as Input.Text).value) } else null,
            )
        )
    }
    tool("convert", "Unit conversion", "100 km to miles", preview = true, compute = ::convert)
    tool("uuid", "Generate UUID", "") { UUID.randomUUID().toString() }
    tool("base64", "Encode Base64", "base64 Hello", listOf("b64")) {
        Base64.getEncoder().encodeToString(it.toByteArray())
    }
    tool("decode", "Decode Base64", "decode SGVsbG8=") {
        Base64.getDecoder().decode(it).decodeToString(throwOnInvalidSequence = true)
    }
    tool("json", "Format JSON", "json {\"ok\":true}") {
        require(it.count { c -> c == '{' || c == '[' } <= 100)
        val json = Json { prettyPrint = true }
        json.encodeToString(json.parseToJsonElement(it))
    }
    tool("encodeurl", "URL encode", "encodeurl Hello World") { URLEncoder.encode(it, "UTF-8") }
    tool("decodeurl", "URL decode", "decodeurl hello%20world") { URLDecoder.decode(it, "UTF-8") }
    tool("color", "HEX · RGB · HSL", "color #8B9DFF", preview = true, compute = ::color)
    tool("unix", "Unix timestamp", "unix now | seconds | ISO instant", listOf("epoch")) {
        when {
            it.isEmpty() || it == "now" -> Instant.now().epochSecond.toString()
            it.toLongOrNull() != null -> Instant.ofEpochSecond(it.toLong()).toString()
            else -> Instant.parse(it).epochSecond.toString()
        }
    }
    tool("days", "Date arithmetic", "days 2026-10-10 +7") {
        val parts = it.split(" ")
        require(parts.size == 2)
        (if (parts[0] == "today") LocalDate.now() else LocalDate.parse(parts[0]))
            .plusDays(parts[1].toLong())
            .toString()
    }
    tool(
        "zone",
        "Time zone conversion",
        "zone 14:30 America/New_York to Europe/London",
        listOf("tz"),
    ) {
        val parts = it.split(" ")
        require(parts.size == 4 && parts[2] == "to")
        val from = ZoneId.of(parts[1])
        val date =
            if ('T' in parts[0]) LocalDateTime.parse(parts[0])
            else LocalDate.now(from).atTime(LocalTime.parse(parts[0]))
        date
            .atZone(from)
            .withZoneSameInstant(ZoneId.of(parts[3]))
            .format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm z"))
    }
    add(
        Command(
            "url",
            "Open URL",
            "HTTP or HTTPS",
            Group.TOOLS,
            Symbol.NETWORK,
            Browse,
            arg = Arg.Value("url example.org") { Input.Text(checkedUrl(it)) },
            result = ResultType.LAUNCH,
        )
    )
    add(
        Command(
            "search",
            "Web search",
            "Google, GitHub or DuckDuckGo",
            Group.TOOLS,
            Symbol.SEARCH,
            Browse,
            arg =
                Arg.Value("search github kotlin coroutines") {
                    require(it.isNotBlank())
                    val site =
                        mapOf(
                            "github" to "https://github.com/search?q=",
                            "ddg" to "https://duckduckgo.com/?q=",
                            "google" to "https://www.google.com/search?q=",
                        )
                    val route = site[it.substringBefore(' ')]
                    val term = if (route == null) it else it.substringAfter(' ', "")
                    require(term.isNotBlank())
                    Input.Text(
                        (route ?: site.getValue("google")) + URLEncoder.encode(term, "UTF-8")
                    )
                },
            result = ResultType.LAUNCH,
        )
    )
}
