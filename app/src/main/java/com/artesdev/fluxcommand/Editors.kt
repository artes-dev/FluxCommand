package com.artesdev.fluxcommand

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import flux.*
import java.util.UUID
import kotlinx.coroutines.*

fun newMacro() = "m-" + UUID.randomUUID().toString().take(13).replace("-", "")

@Composable
fun Macros(vm: Model, p: Config) {
    val ctx = LocalContext.current
    var id by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var steps by rememberSaveable { mutableStateOf(listOf<String>()) }
    var stop by rememberSaveable { mutableStateOf(true) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    fun load(m: Macro) {
        id = m.id
        name = m.name
        steps = m.steps
        stop = m.stopOnFailure
    }
    if (id == "") {
        Option("Create macro", "＋") { load(Macro(newMacro(), "", listOf(""))) }
        for (m in p.macros) Option(m.name, "${m.steps.size} steps") { load(m) }
        Text(
            "Use a command ID and arguments per step. Launch apps last. Macro arguments are saved on this device and included in exports.",
            Modifier.padding(18.dp),
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
        )
        return
    }
    val exists = p.macros.any { it.id == id }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ id = "" }) { Text("Cancel") }
        TextButton({
            val macro = Macro(id, name.trim(), steps.map(String::trim), stop)
            val changed =
                if (exists) p.macros.map { if (it.id == id) macro else it } else p.macros + macro
            runCatching { validate(p.copy(macros = changed), vm.commands, vm.store.apps.value) }
                .onSuccess {
                    vm.edit { it.copy(macros = changed) }
                    id = ""
                }
                .onFailure { ctx.toast(it.message ?: "Check name and steps") }
        }) {
            Text("Save macro")
        }
    }
    OutlinedTextField(
        name,
        { name = it.take(48) },
        Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        label = { Text("Name") },
        singleLine = true,
    )
    steps.forEachIndexed { index, line ->
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 14.dp, end = if (steps.size == 1) 14.dp else 0.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                line,
                { value -> steps = steps.toMutableList().apply { set(index, value.take(512)) } },
                Modifier.weight(1f),
                singleLine = true,
                label = { Text("Step ${index+1}") },
                placeholder = { Text("timeout 10m") },
                textStyle = LocalTextStyle.current.copy(fontFamily = mono, fontSize = 13.sp),
            )
            if (index > 0)
                SmallIcon(Icons.Outlined.KeyboardArrowUp, "Move up") {
                    steps = steps.toMutableList().apply { add(index - 1, removeAt(index)) }
                }
            if (steps.size > 1)
                SmallIcon(Icons.Outlined.Close, "Delete step") {
                    steps = steps.toMutableList().apply { removeAt(index) }
                }
        }
    }
    if (steps.size < 16) Option("Add step", "＋") { steps = steps + "" }
    Option("Stop on failure", stop.status()) { stop = !stop }
    if (exists) {
        Option("Duplicate") {
            id = newMacro()
            name = (name + " copy").take(48)
        }
        Option("Favorite", (id in p.favorites).status()) { vm.star(id) }
        Option("Delete macro") { deleting = true }
        if (deleting)
            Decision("Delete $name?", { deleting = false }) {
                val key = id
                vm.edit { cfg ->
                    cfg.copy(
                        macros = cfg.macros.filterNot { it.id == key },
                        favorites = cfg.favorites - key,
                        disabled = cfg.disabled - key,
                        aliases = cfg.aliases.filterValues { it != key },
                    )
                }
                deleting = false
                id = ""
            }
    }
}

@Composable
fun Commands(vm: Model, p: Config) {
    var target by rememberSaveable { mutableStateOf("") }
    var alias by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    val ctx = LocalContext.current
    OutlinedTextField(
        filter,
        { filter = it },
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        label = { Text("Find a command") },
        singleLine = true,
    )
    val commands = vm.commands + p.macros.map { it.command() }
    commands
        .filter { it.name.contains(filter, true) || it.id.contains(filter, true) }
        .forEach { cmd ->
            val id = cmd.id
            Option(cmd.name, if (id in p.disabled) "Off" else id) {
                target = id
                alias = p.aliases.entries.firstOrNull { it.value == id }?.key.orEmpty()
            }
        }
    if (target.isNotEmpty()) {
        val cmd = commands.firstOrNull { it.id == target } ?: return
        AlertDialog(
            onDismissRequest = { target = "" },
            title = { Text(cmd.name) },
            text = {
                Column {
                    Text(cmd.description, color = colors.onSurfaceVariant)
                    if (target != "flux")
                        Option("Enabled", (target !in p.disabled).status()) {
                            val key = target
                            vm.edit {
                                it.copy(
                                    disabled =
                                        if (key in it.disabled) it.disabled - key
                                        else it.disabled + key
                                )
                            }
                        }
                    if (cmd.arg !is Arg.Application)
                        Option("Favorite", (target in p.favorites).status()) { vm.star(target) }
                    OutlinedTextField(
                        alias,
                        { alias = it.take(32).lowercase() },
                        label = { Text("Custom alias") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton({
                    val aliases = p.aliases.filterValues { it != target }
                    if (
                        alias in aliases ||
                            (alias.isNotEmpty() &&
                                (!alias.matches(Regex("[a-z][a-z0-9_-]{0,31}")) ||
                                    commands.any { alias in it.terms }))
                    )
                        ctx.toast("Use an unused lowercase word")
                    else {
                        val updated = if (alias.isBlank()) aliases else aliases + (alias to target)
                        vm.edit { it.copy(aliases = updated) }
                        target = ""
                    }
                }) {
                    Text("Save alias")
                }
            },
            dismissButton = { TextButton({ target = "" }) { Text("Close") } },
        )
    }
}

@Composable
fun Decision(title: String, cancel: () -> Unit, accept: () -> Unit) {
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(title) },
        confirmButton = { TextButton(accept) { Text("Confirm") } },
        dismissButton = { TextButton(cancel) { Text("Cancel") } },
    )
}

@Composable
fun DataOptions(vm: Model, p: Config) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var decision by rememberSaveable { mutableStateOf("") }
    var imported by remember { mutableStateOf<Config?>(null) }
    val save =
        rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
            if (uri != null)
                scope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                requireNotNull(ctx.contentResolver.openOutputStream(uri, "wt"))
                                    .bufferedWriter()
                                    .use { it.write(exportFormat.encodeToString(p)) }
                            }
                        }
                    ctx.toast(if (result.isSuccess) "Configuration exported" else "Export failed")
                }
        }
    val open =
        rememberLauncherForActivityResult(OpenDocument()) { uri ->
            if (uri != null)
                scope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val text =
                                    requireNotNull(ctx.contentResolver.openInputStream(uri))
                                        .bufferedReader()
                                        .use {
                                            val buffer = CharArray(262145)
                                            var n = 0
                                            while (n < buffer.size) {
                                                val count = it.read(buffer, n, buffer.size - n)
                                                if (count < 0) break
                                                n += count
                                            }
                                            String(buffer, 0, n)
                                        }
                                decodeConfig(text, vm.commands, vm.store.apps.value)
                            }
                        }
                    result
                        .onSuccess { imported = it }
                        .onFailure { ctx.toast("Invalid configuration or unavailable application") }
                }
        }
    Option("History retention", "${p.days} days") {
        vm.edit { it.copy(days = p.days.toString().next("1", "7", "30", "90").toInt()) }
    }
    Option("Clear history") { decision = "Clear command history?" }
    Option("Export configuration") {
        decision = "Export settings, favorites, aliases and macro arguments?"
    }
    Option("Import configuration") { open.launch(arrayOf("application/json", "text/plain")) }
    Option("Reset preferences") { decision = "Reset preferences, favorites, aliases and macros?" }
    val new = imported
    if (new != null)
        Decision(
            "Replace configuration with ${new.macros.size} imported macros and ${new.favorites.size} favorites?",
            { imported = null },
        ) {
            vm.edit { new }
            imported = null
        }
    if (decision.isNotBlank())
        Decision(decision, { decision = "" }) {
            when {
                decision.startsWith("Clear") -> vm.store.scope.launch { vm.store.history.clear() }
                decision.startsWith("Export") -> save.launch("flux-command.json")
                else -> vm.edit { Config() }
            }
            decision = ""
        }
}

@Composable
fun Favorites(vm: Model, p: Config) {
    val registry by vm.registry.collectAsStateWithLifecycle()
    if (p.favorites.isEmpty()) Label("Use the actions menu to add favorites")
    p.favorites.forEach { key ->
        Option(registry.restore(key)?.title ?: key, "Remove") { vm.star(key) }
    }
}

@Composable
fun Recovery(vm: Model) {
    val list by vm.store.apps.collectAsStateWithLifecycle()
    val activity = androidx.activity.compose.LocalActivity.current as MainActivity
    if (list.none { it.frozen }) Label("No frozen applications recorded")
    list
        .filter { it.frozen }
        .forEach { app ->
            Option(app.label, "Unfreeze") {
                vm.page = ""
                vm.select(
                    Hit(vm.commands.first { it.id == "unfreeze" }, Input.Target(app)),
                    activity,
                )
            }
        }
    Text(
        "Unfreeze before deleting Flux or clearing its storage. If the app was removed or reinstalled, confirm its current state in Android settings.",
        Modifier.padding(18.dp),
        fontSize = 14.sp,
        color = colors.onSurfaceVariant,
    )
}
