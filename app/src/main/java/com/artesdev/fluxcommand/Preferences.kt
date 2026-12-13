package com.artesdev.fluxcommand

import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import flux.*
import kotlinx.coroutines.launch

@Composable
fun Option(label: String, value: String = "", click: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = click)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp)
        if (value.isNotEmpty()) Text(value, color = colors.primary, fontSize = 14.sp)
    }
}

fun Boolean.status() = if (this) "On" else "Off"

fun String.next(vararg items: String) = items[(items.indexOf(this) + 1) % items.size]

@Composable
fun Preferences(vm: Model, p: Config) {
    Column {
        Row(
            Modifier.height(60.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallIcon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") { vm.backPage() }
            Text(vm.page, fontSize = 18.sp)
        }
        HorizontalDivider()
        key(vm.page) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)
            ) content@{
                when (vm.page) {
                    "Macros" -> {
                        Macros(vm, p)
                        return@content
                    }
                    "Commands" -> {
                        Commands(vm, p)
                        return@content
                    }
                    "Invocation" -> {
                        Invocation()
                        return@content
                    }
                    "Favorites" -> {
                        Favorites(vm, p)
                        return@content
                    }
                    "Frozen apps" -> {
                        Recovery(vm)
                        return@content
                    }
                    "Licenses" -> {
                        val context = LocalContext.current
                        Label("AndroidX · Material icons · Kotlin · kotlinx")
                        Text(
                            "Material icons © 2025 The Android Open Source Project",
                            Modifier.padding(horizontal = 18.dp),
                            fontSize = 13.sp,
                        )
                        var license by remember { mutableStateOf("") }
                        Option("Apache License 2.0", "Read") { license = "Apache" }
                        Option("Shizuku API · MIT", "Read") { license = "Shizuku" }
                        val contents by
                            produceState("", license) {
                                if (license.isNotEmpty())
                                    value =
                                        kotlinx.coroutines.withContext(
                                            kotlinx.coroutines.Dispatchers.IO
                                        ) {
                                            context.assets
                                                .open("licenses/$license.txt")
                                                .bufferedReader()
                                                .use { it.readText() }
                                        }
                            }
                        Text(contents, Modifier.padding(18.dp), fontSize = 13.sp)
                        return@content
                    }
                }
                if (vm.page == "Shizuku") {
                    ShizukuPage(vm)
                    return@content
                }
                Option("Shizuku", vm.store.bridge.state.collectAsStateWithLifecycle().value.label) {
                    vm.page = "Shizuku"
                }
                listOf("Invocation", "Commands", "Favorites", "Macros", "Frozen apps").forEach {
                    label ->
                    Option(label, "›") { vm.page = label }
                }
                Label("Appearance")
                Option("Theme", p.theme) {
                    vm.edit { it.copy(theme = p.theme.next("System", "Dark", "OLED", "Light")) }
                }
                Option("Accent", p.accent) {
                    vm.edit { it.copy(accent = p.accent.next("Iris", "Mint", "Amber")) }
                }
                Option("Position", p.position) {
                    vm.edit { it.copy(position = p.position.next("Auto", "Top", "Bottom")) }
                }
                Option("Haptics", p.haptics.status()) { vm.edit { it.copy(haptics = !p.haptics) } }
                Option("Animations", p.animate.status()) {
                    vm.edit { it.copy(animate = !p.animate) }
                }
                Option("Show keyboard", p.keyboard.status()) {
                    vm.edit { it.copy(keyboard = !p.keyboard) }
                }
                Label("Privacy")
                Option("Command history", p.history.status()) {
                    vm.edit { it.copy(history = !p.history) }
                }
                DataOptions(vm, p)
                Label(
                    "Flux Command  " +
                        BuildConfig.VERSION_NAME +
                        " · " +
                        BuildConfig.BUILD_TYPE +
                        " · API 37"
                )
                Option("Open-source licenses", "›") { vm.page = "Licenses" }
            }
        }
    }
}

@Composable
fun ShizukuPage(vm: Model) {
    val context = LocalContext.current
    val bridge = vm.store.bridge
    val state by bridge.state.collectAsStateWithLifecycle()
    val detail by bridge.detail.collectAsStateWithLifecycle()
    Label("Service · " + state.label)
    Option(if (state == Connection.ABSENT) "Shizuku setup guide" else "Open Shizuku") {
        runCatching {
            context.startActivity(
                context.packageManager.getLaunchIntentForPackage(MANAGER)
                    ?: Intent(Intent.ACTION_VIEW, "https://shizuku.rikka.app/guide/setup/".toUri())
            )
        }
    }
    if (state == Connection.ASK || state == Connection.DENIED)
        Option("Request authorization") { bridge.authorize() }
    if (state == Connection.READY) {
        Option("Check capabilities") {
            bridge.detail.value = "Checking…"
            vm.store.scope.launch {
                runCatching { bridge.detail.value = bridge.call { it.capabilities() } }
            }
        }
        if (detail.isNotBlank()) Text(detail, Modifier.padding(18.dp), fontFamily = mono)
    }
    Text(
        "Required for stop, restart, freeze, display changes and Private DNS. Start Shizuku again after reboot, then authorize Flux here. If denied, check Authorized applications in Shizuku. Requires service API 13 or later.",
        Modifier.padding(18.dp),
        color = colors.onSurfaceVariant,
        fontSize = 14.sp,
    )
}

@Composable
fun Confirm(hit: Hit, vm: Model, activity: MainActivity) {
    AlertDialog(
        onDismissRequest = { vm.pending = null },
        title = { Text(hit.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    listOfNotNull(
                            hit.app?.pkg,
                            when (val op = hit.cmd.action) {
                                is Macro ->
                                    op.steps
                                        .mapIndexed { i, line -> "${i+1}. $line" }
                                        .joinToString("\n")
                                Manage.FREEZE ->
                                    "Disables this app until recovery. Unfreeze before uninstalling Flux or clearing its data."
                                Manage.UNFREEZE -> "Enable this recorded app again?"
                                Manage.STOP,
                                Manage.RESTART -> "Unsaved work may be lost."
                                else -> hit.detail
                            },
                        )
                        .joinToString("\n\n")
                )
            }
        },
        confirmButton = {
            TextButton({
                vm.pending = null
                vm.select(hit, activity, true)
            }) {
                Text("Confirm")
            }
        },
        dismissButton = { TextButton({ vm.pending = null }) { Text("Cancel") } },
    )
}
