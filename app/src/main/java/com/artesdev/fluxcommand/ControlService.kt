package com.artesdev.fluxcommand

import android.os.Bundle
import flux.safePackage
import java.io.ByteArrayOutputStream
import java.util.concurrent.*
import kotlin.system.exitProcess

/** Instantiated only by Shizuku. No shell interpreter and no free-form IPC. */
class ControlService : IControl.Stub() {
    private val readers = Executors.newCachedThreadPool()

    private fun owner() {
        check(command("/system/bin/am", "get-current-user") == "0") { "Owner profile only" }
    }

    private fun read(space: String, key: String) =
        command("/system/bin/settings", "--user", "0", "get", space, key)

    private fun put(space: String, key: String, value: String) {
        if (value == "null") command("/system/bin/settings", "--user", "0", "delete", space, key)
        else command("/system/bin/settings", "--user", "0", "put", space, key, value)
        check(read(space, key) == value) { "System did not retain this value" }
    }

    private val keys =
        listOf(
            "screen_brightness",
            "screen_brightness_mode",
            "screen_off_timeout",
            "accelerometer_rotation",
        )

    private fun night() =
        command("/system/bin/cmd", "uimode", "night").substringAfterLast(": ").lowercase()

    override fun readDisplay(field: Int) = reply {
        owner()
        if (field == 4)
            listOf("no", "yes", "auto")
                .indexOf(night())
                .also { check(it >= 0) { "Unsupported night schedule" } }
                .toString()
        else read("system", keys[field]).toInt().toString()
    }

    private fun change(field: Int, value: Int, range: IntRange) = reply {
        owner()
        require(value in range)
        if (field == 0)
            check(read("system", keys[1]) == "0") { "Turn adaptive brightness off first" }
        put("system", keys[field], value.toString())
        value.toString()
    }

    override fun setBrightness(level: Int) = change(0, level, 38..255)

    override fun setAdaptive(enabled: Boolean) = change(1, if (enabled) 1 else 0, 0..1)

    override fun setTimeout(millis: Int) = change(2, millis, 15000..1800000)

    override fun setRotation(enabled: Boolean) = change(3, if (enabled) 1 else 0, 0..1)

    override fun setNight(mode: Int) = reply {
        owner()
        val value = listOf("no", "yes", "auto")[mode]
        command("/system/bin/cmd", "uimode", "night", value)
        check(night() == value) { "Night mode unverified" }
        value
    }

    private fun dns() =
        read("global", "private_dns_mode") + "|" + read("global", "private_dns_specifier")

    override fun readDns() = reply {
        owner()
        dns()
    }

    override fun setDns(mode: String, hostname: String) = reply {
        owner()
        require(mode in setOf("off", "opportunistic", "hostname", "null"))
        require(flux.validHost(hostname) || (hostname == "null" && mode != "hostname"))
        if (mode == "hostname") put("global", "private_dns_specifier", hostname)
        put("global", "private_dns_mode", mode)
        if (mode != "hostname") put("global", "private_dns_specifier", hostname)
        check(dns() == "$mode|$hostname")
        "Private DNS configuration saved"
    }

    private fun command(vararg argv: String): String {
        val process = ProcessBuilder(argv.toList()).redirectErrorStream(true).start()
        val data =
            readers.submit(
                Callable {
                    val output = ByteArrayOutputStream()
                    val chunk = ByteArray(4096)
                    process.inputStream.use { stream ->
                        while (true) {
                            val n = stream.read(chunk)
                            if (n < 0) break
                            output.write(chunk, 0, minOf(n, 131072 - output.size()))
                        }
                    }
                    output.toString("UTF-8").trim()
                }
            )
        try {
            check(process.waitFor(4, TimeUnit.SECONDS)) { "Operation timed out" }
            val text = data.get(1, TimeUnit.SECONDS)
            check(
                process.exitValue() == 0 &&
                    !text.startsWith("Error") &&
                    !text.contains("SecurityException")
            ) {
                "Exit " + process.exitValue() + " · " + text.take(200)
            }
            return text
        } finally {
            if (process.isAlive) process.destroyForcibly()
            data.cancel(true)
        }
    }

    private fun reply(block: () -> String) =
        Bundle().apply {
            try {
                putString("value", block())
            } catch (e: Exception) {
                putString("failure", e.message?.take(250) ?: "Operation unavailable")
            }
        }

    private fun listed(pkg: String, flag: String) =
        command("/system/bin/pm", "list", "packages", flag, "--user", "0", pkg).lineSequence().any {
            it == "package:$pkg"
        }

    private fun validate(pkg: String) {
        require(safePackage(pkg, true))
        check(command("/system/bin/am", "get-current-user") == "0") { "Owner profile only" }
        check(listed(pkg, "-3")) { "Only user applications are eligible" }
    }

    override fun capabilities() = reply {
        check(command("/system/bin/am", "get-current-user") == "0") { "Owner profile only" }
        check(
            command("/system/bin/pm", "list", "packages", "--user", "0", "com.artesdev.fluxcommand")
                .contains("package:com.artesdev.fluxcommand")
        )
        buildString {
            append("Owner profile · package manager available")
            val reads =
                listOf("Brightness", "Adaptive", "Timeout", "Rotation", "Night mode")
                    .mapIndexedNotNull { index, label ->
                        if (readDisplay(index).containsKey("value")) label else null
                    }
            append("\nReadable display settings · " + reads.joinToString().ifBlank { "None" })
            append(
                "\nPrivate DNS · " +
                    if (readDns().containsKey("value")) "Readable" else "Unavailable"
            )
            append("\nWrite access is checked per operation.")
        }
    }

    override fun stopApp(packageName: String) = reply {
        validate(packageName)
        check(listed(packageName, "-e"))
        command("/system/bin/am", "force-stop", "--user", "0", packageName)
        val result = command("/system/bin/dumpsys", "package", packageName)
        check(
            result.lineSequence().any {
                it.trimStart().startsWith("User 0:") && "stopped=true" in it
            }
        ) {
            "Stop requested, state unverified"
        }
        "Stopped"
    }

    override fun freezeApp(packageName: String, disable: Boolean) = reply {
        validate(packageName)
        check(listed(packageName, if (disable) "-e" else "-d")) {
            "State already changed outside Flux"
        }
        command(
            "/system/bin/pm",
            if (disable) "disable-user" else "enable",
            "--user",
            "0",
            packageName,
        )
        check(listed(packageName, if (disable) "-d" else "-e")) {
            "Package state unverified. Check recovery."
        }
        if (disable) "Frozen" else "Enabled"
    }

    override fun destroy() {
        readers.shutdownNow()
        exitProcess(0)
    }
}
