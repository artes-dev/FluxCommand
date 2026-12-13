package com.artesdev.fluxcommand

import android.app.*
import android.content.*
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.*
import android.text.format.Formatter
import flux.*
import java.util.Locale

enum class Diagnostic(val title: String, val symbol: Symbol, val terms: String) : Action {
    BATTERY("Battery report", Symbol.BATTERY, "charge temperature health"),
    MEMORY("Memory usage", Symbol.STORAGE, "ram"),
    STORAGE("Storage usage", Symbol.STORAGE, "space disk"),
    CPU("CPU information", Symbol.CODE, "processor cores abi"),
    UPTIME("Device uptime", Symbol.TIME, "boot"),
    DEVICE("Device information", Symbol.INFO, "android build model version configuration"),
    METRICS("Display metrics", Symbol.SCREEN, "resolution density refresh rate dpi"),
    SENSORS("Available sensors", Symbol.INFO, "hardware"),
    PROCESSES("Visible processes", Symbol.CODE, "running"),
    REPORT("System summary", Symbol.CODE, "diagnostics export");

    fun command() =
        Command(
            name.lowercase(),
            title,
            "View and copy values",
            Group.DEVICE,
            symbol,
            this,
            keywords = terms,
        )
}

fun Activity.diagnose(kind: Diagnostic): Report {
    val am = getSystemService(ActivityManager::class.java)
    fun size(bytes: Long) = Formatter.formatFileSize(this, bytes)
    val values =
        buildList<Pair<String, String>> {
            when (kind) {
                Diagnostic.BATTERY -> {
                    val b =
                        requireNotNull(
                            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                        )
                    fun get(k: String) = b.getIntExtra(k, -1)
                    val scale = get("scale")
                    add(
                        "Level" to
                            if (scale > 0 && get("level") >= 0) "${get("level")*100/scale}%"
                            else "Unknown"
                    )
                    add(
                        "Status" to
                            (mapOf(
                                2 to "Charging",
                                3 to "Discharging",
                                4 to "Not charging",
                                5 to "Full",
                            )[get("status")] ?: "Unknown")
                    )
                    add(
                        "Temperature" to
                            if (b.hasExtra("temperature")) "${get("temperature")/10.0} °C"
                            else "Unavailable"
                    )
                    add("Voltage" to "${get("voltage")} mV")
                    add(
                        "Health" to
                            (mapOf(
                                2 to "Good",
                                3 to "Overheated",
                                4 to "Dead",
                                5 to "Overvoltage",
                                6 to "Failure",
                                7 to "Cold",
                            )[get("health")] ?: "Unknown")
                    )
                    b.getStringExtra("technology")?.let { add("Technology" to it) }
                }
                Diagnostic.STORAGE ->
                    StatFs(filesDir.path).let {
                        add("Data volume" to size(it.totalBytes))
                        add("Available" to size(it.availableBytes))
                        add("Used" to size(it.totalBytes - it.freeBytes))
                    }
                Diagnostic.MEMORY ->
                    ActivityManager.MemoryInfo().also(am::getMemoryInfo).let {
                        add("Physical RAM" to size(it.totalMem))
                        add("Available" to size(it.availMem))
                        add("In use" to size(it.totalMem - it.availMem))
                    }
                Diagnostic.CPU -> {
                    add("ABIs" to Build.SUPPORTED_ABIS.joinToString())
                    add(
                        "Available processors" to
                            Runtime.getRuntime().availableProcessors().toString()
                    )
                    if (Build.VERSION.SDK_INT >= 31) add("SoC" to Build.SOC_MODEL)
                }
                Diagnostic.UPTIME -> {
                    val s = SystemClock.elapsedRealtime() / 1000
                    add("Since boot" to "${s/86400}d ${s/3600%24}h ${s/60%60}m ${s%60}s")
                }
                Diagnostic.DEVICE -> {
                    add("Model" to (Build.MANUFACTURER + " " + Build.MODEL))
                    add("Android" to "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
                    add("Build" to Build.DISPLAY)
                    add("Security patch" to Build.VERSION.SECURITY_PATCH)
                    add("Locale" to Locale.getDefault().toLanguageTag())
                }
                Diagnostic.METRICS -> {
                    val d = requireNotNull(display)
                    add("Display mode" to "${d.mode.physicalWidth} × ${d.mode.physicalHeight} px")
                    add("Window density" to "${resources.displayMetrics.densityDpi} dpi")
                    add("Refresh rate" to "${d.refreshRate} Hz")
                    add(
                        "Reported modes" to
                            d.supportedModes.map { it.refreshRate }.distinct().joinToString() +
                                " Hz"
                    )
                    add("Font scale" to resources.configuration.fontScale.toString())
                }
                Diagnostic.SENSORS ->
                    getSystemService(SensorManager::class.java)
                        .getSensorList(Sensor.TYPE_ALL)
                        .forEach { add(it.name to it.vendor) }
                Diagnostic.PROCESSES ->
                    am.runningAppProcesses.orEmpty().forEach {
                        add(it.processName to "PID " + it.pid)
                    }
                Diagnostic.REPORT ->
                    listOf(
                            Diagnostic.DEVICE,
                            Diagnostic.METRICS,
                            Diagnostic.CPU,
                            Diagnostic.MEMORY,
                            Diagnostic.STORAGE,
                            Diagnostic.BATTERY,
                            Diagnostic.UPTIME,
                        )
                        .forEach { addAll(diagnose(it).fields) }
            }
        }
    return Report(kind.title, values.ifEmpty { listOf("" to "No data visible") })
}
