package flux

import kotlin.system.measureNanoTime
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class EngineTest {
    private val apps =
        listOf(
            App("com.spotify.music", "Spotify", true),
            App("com.chat.slack", "Slack", true),
            App("com.reader", "Simple Reader", true),
            App("com.android.systemui", "System UI"),
            App("org.ex.old", "Old", frozen = true),
        )
    private val commands = baseCommands() + appCommands() + controls() + tools()
    private val index = Registry(commands, apps, Config())

    private fun rejects(f: () -> Any?) {
        assertTrue(runCatching(f).isFailure)
    }

    @Test
    fun typedInputs() {
        assertEquals(Input.Amount(600000), index.resolve("timeout 10m").input)
        assertEquals(Input.Toggle(false), index.resolve("dark off").input)
        assertEquals(Input.Choice("dns.google"), index.resolve("dns google").input)
        assertEquals(Input.Amount(60), index.resolve("brightness 60%").input)
        listOf(
                "timeout 0s",
                "timeout 31m",
                "brightness 110",
                "dark 1",
                "dns bad_host",
                "rotate landscape",
                "wifi junk",
                "restore root",
            )
            .forEach { rejects { index.resolve(it) } }
    }

    @Test
    fun matching() {
        val later =
            Command(
                "battery",
                "Battery report",
                "State",
                Group.DEVICE,
                Symbol.BATTERY,
                Action.Compute { "" },
            )
        assertEquals(
            "battery",
            Registry(commands + later, apps, Config()).search("battery").first().cmd.id,
        )
        assertEquals("Spotify", index.search("sp").first().title)
        assertEquals("Spotify", index.search("sptfy").first().title)
        assertEquals("Simple Reader", index.search("sr").first().title)
        assertEquals("Slack", index.search("com.chat.slack").first().title)
        assertEquals("wifi", index.search("sett wifi").first().cmd.id)
        assertEquals("33", index.search("calc 99/3").first().hint)
        assertEquals("33", index.search("99/3").first().hint)
    }

    @Test
    fun applicationArgumentsAndAliases() {
        assertEquals("Slack", index.search("rst sl").first().app?.label)
        assertEquals("Slack", index.resolve("restart com.chat.slack").app?.label)
        assertEquals("Old", index.resolve("unfreeze Old").app?.label)
        rejects { index.resolve("freeze System UI") }
        rejects { index.resolve("open Old") }
        assertEquals(3, index.search("restart").count { it.app != null })
        val custom = Registry(commands, apps, Config(aliases = mapOf("go" to "open")))
        assertEquals("Spotify", custom.resolve("go Spotify").app?.label)
        rejects {
            Registry(commands, apps + App("org.foo", "Slack"), Config()).resolve("open Slack")
        }
    }

    @Test
    fun historyAndRanking() {
        val frequent = Usage("open:com.chat.slack", 20, 10)
        assertEquals("Slack", index.search("s", listOf(frequent)).first().title)
        val starred = Registry(commands, apps, Config(favorites = setOf("wifi", "open:com.reader")))
        assertEquals(
            listOf("Favorites", "Favorites", "Recent"),
            starred.search("", listOf(frequent)).take(3).map { it.section },
        )
        assertEquals("calc", index.search("calc 123456").first().key)
        assertEquals("json", index.search("json private").first().key)
        assertTrue(
            Registry(commands, apps, Config(disabled = setOf("wifi"))).search("wifi").none {
                it.cmd.id == "wifi"
            }
        )
    }

    @Test
    fun calculatorPrefixesPreviewAndResolveToTheSameCommand() {
        for (query in listOf("eq 5+5", "=5+5", "= 5 + 5", "EQ(2+3)*2", "eq5+5", "  eq   5+5 ")) {
            val hit = index.search(query).first()
            assertEquals(query, "calc", hit.key)
            assertEquals(query, "10", hit.hint)
            assertEquals(query, index.resolve(query).input, hit.input)
        }
        for (partial in listOf("eq", "=", "eq 5+", "=1/0")) {
            assertTrue(partial, index.search(partial).first().incomplete)
        }
        val equalizer = App("org.audio.equalizer", "Equalizer")
        assertEquals(equalizer, Registry(commands, listOf(equalizer), Config()).search("equalizer").first().app)
        val disabled = Registry(commands, apps, Config(disabled = setOf("calc")))
        assertTrue(disabled.search("=5+5").none { it.cmd.id == "calc" })
        rejects { disabled.resolve("eq 5+5") }
    }

    @Test
    fun calculator() {
        mapOf(
                "1250 * 0.085" to "106.25",
                "200*5%" to "10",
                "-2^2" to "-4",
                "(2+3)*6" to "30",
                "2^3^2" to "512",
                "0.1+0.2" to "0.3",
            )
            .forEach { (k, v) -> assertEquals(v, Calculator(k).evaluate()) }
        listOf("1/0", "(1+", "exec(2)", "4 4", "+", "-".repeat(52) + "1", "2^100000").forEach {
            rejects { Calculator(it).evaluate() }
        }
    }

    @Test
    fun conversions() {
        assertEquals("1 mi", convert("1.609344 km to mi"))
        assertEquals("32 f", convert("0 c to f"))
        assertTrue(index.search("100 km to miles").first().hint!!.startsWith("62.137"))
        rejects { convert("1 kg to ft") }
        fun compute(line: String): String {
            val h = index.resolve(line)
            return (h.cmd.action as Action.Compute).transform((h.input as Input.Text).value)
        }
        assertEquals("Hello", compute("decode SGVsbG8="))
        assertTrue(compute("color hsl 0 100 50").startsWith("#FF0000"))
        assertEquals("2024-02-29", compute("days 2024-02-28 +1"))
        assertEquals("1970-01-01T00:00:00Z", compute("unix 0"))
        assertTrue(compute("zone 2024-07-01T12:00 Europe/London to UTC").contains("11:00"))
    }

    @Test
    fun privilegeBoundaries() {
        listOf(
                "invalid/target",
                "a.b;date",
                "a.b xyz",
                SELF,
                MANAGER,
                "com.android.phone",
                "org.other.shizuku",
            )
            .forEach { assertFalse(safePackage(it, true)) }
        assertFalse(safePackage("org.good.app", false))
        assertFalse(safePackage("org.good.app", true, setOf("org.good.app")))
        assertTrue(safePackage("org.good.app", true))
        listOf(
                "a..com",
                "localhost",
                "abc.123",
                "8.8.8.8",
                "-x.org",
                "dns.google;echo",
                "https://a.com",
                "x." + "a".repeat(64),
            )
            .forEach { assertFalse(validHost(it)) }
        rejects { checkedUrl("file:///data/") }
        rejects { checkedUrl("https://me@example.com") }
    }

    @Test
    fun binderLifecycle() {
        assertEquals(Connection.ABSENT, connection(false, false, 0, false, false))
        assertEquals(Connection.IDLE, connection(true, false, 0, false, false))
        assertEquals(Connection.ASK, connection(true, true, 13, false, false))
        assertEquals(Connection.DENIED, connection(true, true, 13, false, true))
        assertEquals(Connection.OLD, connection(true, true, 11, true, false))
        assertEquals(Connection.READY, connection(false, true, 13, true, true))
        assertEquals(Connection.LOST, connection(true, false, 0, true, false, true))
    }

    private fun macro(vararg lines: String) = Macro("m-0123456789ab", "Work", lines.toList())

    private fun runner(allowed: Boolean = true) =
        SequenceRunner(
            index,
            object : Capabilities {
                override fun available(hit: Hit) = allowed || hit.cmd.capability == Capability.LOCAL
            },
        )

    @Test
    fun macroFailures() = runBlocking {
        val work = macro("calc 2+2", "brightness 65", "open Slack")
        val result = runner().execute(work, {}) { if (it.cmd.id == "brightness") error("Denied") }
        assertEquals(2, result.size)
        assertEquals("Denied", result.last().failure)
        assertEquals(
            3,
            runner().execute(work.copy(stopOnFailure = false), {}) { error("Offline") }.size,
        )
        rejects { runner(false).plan(work) }
        rejects { runner().plan(macro("open Slack", "uuid")) }
        rejects { runner().plan(work.copy(steps = List(17) { "uuid" })) }
        rejects { runner().plan(macro("sh echo test")) }
    }

    @Test
    fun cancellation() = runBlocking {
        val events = mutableListOf<String>()
        val job = launch {
            runner().execute(macro("uuid", "uuid"), {}) {
                events += it.cmd.id
                cancel()
            }
        }
        job.join()
        assertEquals(1, events.size)
    }

    @Test
    fun rollbackLimits() {
        assertTrue(restorable(Setting.TIMEOUT, "600000"))
        assertFalse(restorable(Setting.TIMEOUT, "2147483647"))
        assertTrue(restorable(Setting.DNS, "null|null"))
        assertTrue(restorable(Setting.DNS, "hostname|dns.google"))
        assertFalse(restorable(Setting.DNS, "hostname|null"))
        assertFalse(restorable(Setting.BRIGHTNESS, "1"))
        assertFalse(restorable(Setting.DARK, "custom"))
    }

    @Test
    fun configurationValidation() {
        val valid =
            Config(
                macros = listOf(macro("timeout 10m", "open Slack")),
                favorites = setOf("open:com.chat.slack"),
            )
        assertEquals(valid, decodeConfig(exportFormat.encodeToString(valid), commands, apps))
        listOf(
                valid.copy(version = 2),
                valid.copy(theme = "root"),
                valid.copy(aliases = mapOf("wifi" to "calc")),
                valid.copy(macros = listOf(macro("m-0123456789ab"))),
                valid.copy(macros = listOf(macro("timeout -10m"))),
            )
            .forEach { c ->
                rejects { decodeConfig(exportFormat.encodeToString(c), commands, apps) }
            }
        rejects { decodeConfig("{}", commands, apps) }
        rejects { decodeConfig("x".repeat(262145), commands, apps) }
    }

    @Test
    fun warmBenchmark() {
        val r =
            Registry(
                commands,
                apps + List(500) { App("org.sample.app$it", "Sample app $it", true) },
                Config(),
            )
        val cases =
            listOf("sp", "s", "restart sa", "app 127", "sett wifi", "99/3", "com.chat", "sptfy")
        repeat(120) { r.search(cases[it % cases.size]) }
        val timings =
            List(500) { measureNanoTime { r.search(cases[it % cases.size]) } / 1e6 }.sorted()
        println("505 apps / 500 JVM searches: median=${timings[250]} ms, p95=${timings[475]} ms")
    }
}
