package com.artesdev.fluxcommand

import android.app.*
import android.content.*
import androidx.compose.runtime.*
import androidx.core.net.toUri
import androidx.lifecycle.*
import flux.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class Report(
    val title: String,
    val fields: List<Pair<String, String>>,
    val error: Boolean = false,
    val packageName: String? = null,
    val undo: List<String> = emptyList(),
) {
    constructor(
        title: String,
        text: String,
        error: Boolean = false,
    ) : this(title, listOf("" to text), error)

    fun plain() = fields.joinToString("\n") { (k, v) -> if (k.isEmpty()) v else "$k: $v" }
}

data class Matches(val query: String = "", val items: List<Hit> = emptyList())

class Model(application: Application) : AndroidViewModel(application) {
    val store = application as Flux
    val config = store.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, Config())
    val commands = allCommands()
    val registry =
        combine(store.apps, config) { apps, prefs ->
                Registry(commands + prefs.macros.map { it.command() }, apps, prefs)
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                Registry(commands, emptyList(), Config()),
            )
    private val recent =
        combine(store.history.observe(), config) { records, prefs ->
            if (prefs.history)
                records.filter { it.time >= cutoff(prefs) }.map { Usage(it.id, it.count, it.time) }
            else emptyList()
        }

    private fun cutoff(c: Config) = System.currentTimeMillis() - c.days * 86400000L

    val query = MutableStateFlow("")
    val results =
        combine(registry, recent, query) { index, records, text ->
                Matches(text, index.search(text, records))
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, Matches())
    var initialized = false
    var invocation by mutableIntStateOf(0)
    var selected by mutableIntStateOf(0)
    var page by mutableStateOf("")
    var report by mutableStateOf<Report?>(null)
    var pending by mutableStateOf<Hit?>(null)
    var busy by mutableStateOf(false)
    val progress = MutableStateFlow("")
    var job: Job? = null

    init {
        viewModelScope.launch { store.prefs.collect { store.history.prune(cutoff(it)) } }
    }

    fun backPage() {
        page = if (page == "Settings") "" else "Settings"
    }

    fun type(s: String) {
        query.value = s.take(4096)
        selected = 0
        report = null
    }

    fun edit(change: (Config) -> Config) {
        store.scope.launch { store.edit(change) }
    }

    fun star(key: String) = edit {
        it.copy(favorites = if (key in it.favorites) it.favorites - key else it.favorites + key)
    }

    fun select(hit: Hit, activity: Activity, confirmed: Boolean = false) {
        if (busy) return
        if (hit.incomplete) {
            val example = (hit.cmd.arg as? Arg.Value)?.example
            if (hit.hint?.startsWith("Try ") != true) type(hit.cmd.id + " ")
            if (example != null) report = Report("Example", example)
            return
        }
        if (
            hit.cmd.capability == Capability.SHIZUKU && store.bridge.state.value != Connection.READY
        ) {
            page = "Shizuku"
            return
        }
        if (hit.cmd.action is Macro && !confirmed) {
            try {
                runner(activity).plan(hit.cmd.action as Macro)
            } catch (e: Exception) {
                report = Report(hit.title, e.message ?: "Unavailable", true)
                return
            }
        }
        if (hit.cmd.confirm && !confirmed) {
            pending = hit
            return
        }
        busy = true
        job = viewModelScope.launch {
            try {
                val output = withContext(Dispatchers.IO) { runCommand(hit, activity) }
                if (config.value.history && output?.error != true)
                    store.scope.launch {
                        if (hit.cmd.capability != Capability.SHIZUKU || hit.app == null)
                            store.history.record(hit.key, System.currentTimeMillis())
                    }
                report = output?.copy(packageName = hit.app?.pkg)
                if (output == null && page.isEmpty()) activity.finish()
            } catch (e: CancellationException) {
                report = Report(hit.title, "Cancelled · check changes already applied", true)
                throw e
            } catch (e: ActivityNotFoundException) {
                report =
                    Report(hit.cmd.name, "This destination is unavailable on this device.", true)
            } catch (e: SecurityException) {
                report = Report(hit.cmd.name, "Android blocked this operation.", true)
            } catch (e: Exception) {
                report = Report(hit.cmd.name, e.message ?: "Unavailable on this device", true)
            } finally {
                busy = false
                progress.value = ""
            }
        }
    }

    suspend fun runCommand(hit: Hit, activity: Activity): Report? {
        val cmd = hit.cmd
        return when (val op = cmd.action) {
            is Macro -> sequence(op, activity)
            is Setting,
            Restore -> store.applySetting(hit)
            is Network -> store.network(op)
            Browse ->
                launch(
                    activity,
                    Intent(Intent.ACTION_VIEW, (hit.input as Input.Text).value.toUri()),
                )
            is Manage -> store.manage(activity, op, hit)
            is Diagnostic -> activity.diagnose(op)
            Action.Launch ->
                launch(
                    activity,
                    requireNotNull(store.packageManager.getLaunchIntentForPackage(hit.app!!.pkg)) {
                        "No available launcher"
                    },
                )
            Action.Preferences -> {
                withContext(Dispatchers.Main) { page = "Settings" }
                null
            }
            is Action.Compute ->
                Report(cmd.name, op.transform((hit.input as? Input.Text)?.value.orEmpty()))
            is Action.Destination ->
                try {
                    launch(activity, Intent("android.settings." + op.intent))
                } catch (e: ActivityNotFoundException) {
                    if (cmd.id == "wellbeing")
                        launch(
                            activity,
                            Intent("com.google.android.apps.wellbeing.action.HOME")
                                .setPackage("com.google.android.apps.wellbeing"),
                        )
                    else launch(activity, Intent("android.settings." + (op.fallback ?: throw e)))
                }
            else -> error("Command unavailable")
        }
    }
}

suspend fun launch(activity: Activity, intent: Intent): Report? =
    withContext(Dispatchers.Main) {
        check(!activity.isDestroyed && !activity.isFinishing) { "Return to Flux and try again" }
        activity.startActivity(intent)
        null
    }

fun Context.copyText(text: String) {
    getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("Flux Command", text))
}

fun allCommands() =
    baseCommands() + tools() + controls() + appCommands() + Diagnostic.entries.map { it.command() }
