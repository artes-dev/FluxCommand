package com.artesdev.fluxcommand

import android.content.Intent
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.*
import flux.*
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    private val vm by viewModels<Model>()

    private fun read(i: Intent) {
        if (vm.busy || vm.pending != null) return
        // Only our OPEN contract accepts input. Never interpret assist extras as commands.
        vm.invocation++
        vm.page = ""
        vm.type(if (i.action == packageName + ".OPEN") i.getStringExtra("query").orEmpty() else "")
    }

    override fun onResume() {
        super.onResume()
        vm.store.bridge.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (!vm.initialized) {
            read(intent)
            vm.initialized = true
        }
        setContent {
            val prefs by vm.config.collectAsStateWithLifecycle()
            FluxTheme(prefs) {
                vm.pending?.let { Confirm(it, vm, this@MainActivity) }
                val close = {
                    if (vm.page.isNotEmpty()) vm.backPage()
                    else if (vm.report != null) vm.report = null else finish()
                }
                BackHandler { close() }
                val window by remember {
                    WindowInfoTracker.getOrCreate(this@MainActivity)
                        .windowLayoutInfo(this@MainActivity)
                }.collectAsStateWithLifecycle(null)
                val hinge =
                    window?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull {
                        it.isSeparating || it.state == FoldingFeature.State.HALF_OPENED
                    }
                val density = LocalDensity.current
                BoxWithConstraints(
                    Modifier.fillMaxSize().background(Color(0x99070910)).clickable(null, null) {
                        close()
                    }
                ) {
                    val maxW =
                        if (hinge?.orientation == FoldingFeature.Orientation.VERTICAL)
                            with(density) { hinge.bounds.left.toDp() }
                        else maxWidth
                    val maxH =
                        if (hinge?.orientation == FoldingFeature.Orientation.HORIZONTAL)
                            with(density) { hinge.bounds.top.toDp() }
                        else maxHeight
                    Box(
                        Modifier.size(maxW, maxH)
                            .windowInsetsPadding(
                                WindowInsets.systemBars.union(WindowInsets.displayCutout)
                            )
                            .then(if (maxH == maxHeight) Modifier.imePadding() else Modifier)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment =
                            when (prefs.position) {
                                "Top" -> Alignment.TopCenter
                                "Bottom" -> Alignment.BottomCenter
                                else -> Alignment.Center
                            },
                    ) {
                        val wide = maxW >= 720.dp && vm.page.isEmpty()
                        Surface(
                            modifier =
                                Modifier.widthIn(max = if (wide) 860.dp else 580.dp)
                                    .fillMaxWidth()
                                    .heightIn(max = 560.dp),
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, colors.outlineVariant),
                            shadowElevation = 12.dp,
                        ) {
                            if (vm.page.isEmpty())
                                Palette(vm, prefs, this@MainActivity, close, wide)
                            else Preferences(vm, prefs)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SmallIcon(
    icon: ImageVector,
    label: String,
    tint: Color = colors.onSurfaceVariant,
    click: () -> Unit,
) {
    IconButton(click, Modifier.size(44.dp)) { Icon(icon, label, Modifier.size(21.dp), tint) }
}

@Composable
fun Label(text: String) {
    Text(
        text,
        Modifier.padding(start = 18.dp, top = 14.dp, bottom = 6.dp),
        color = colors.onSurfaceVariant,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.4.sp,
    )
}

@Composable
fun Palette(vm: Model, prefs: Config, activity: MainActivity, close: () -> Unit, wide: Boolean) {
    val registry by vm.registry.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val items = results.items
    val focus = remember { FocusRequester() }
    val ime = LocalSoftwareKeyboardController.current
    val list = rememberLazyListState()
    var menu by remember { mutableStateOf<Hit?>(null) }
    val selected = vm.selected.coerceIn(0, maxOf(0, items.lastIndex))
    val current = items.getOrNull(selected)
    val view = LocalView.current
    fun run(hit: Hit?) {
        if (hit == null || query != results.query || vm.busy) return
        if (prefs.haptics)
            view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        vm.select(hit, activity)
        if (hit.incomplete) {
            focus.requestFocus()
            if (prefs.keyboard) ime?.show()
        }
    }
    LaunchedEffect(vm.invocation) {
        menu = null
        focus.requestFocus()
        if (prefs.keyboard) ime?.show() else ime?.hide()
    }
    var lastQuery by
        androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(results.query) }
    var lastSelection by
        androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(selected) }
    LaunchedEffect(selected, results.query) {
        if (lastQuery == results.query && lastSelection == selected) return@LaunchedEffect
        lastQuery = results.query
        lastSelection = selected
        if (
            items.isNotEmpty() &&
                (selected == 0 ||
                    list.layoutInfo.visibleItemsInfo.none {
                        it.index == selected &&
                            it.offset + it.size <= list.layoutInfo.viewportEndOffset
                    })
        )
            list.scrollToItem(selected)
    }
    Column(
        Modifier.onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) false
            else
                when {
                    e.key == Key.DirectionDown -> {
                        vm.selected = minOf(vm.selected + 1, maxOf(0, items.lastIndex))
                        true
                    }
                    e.key == Key.DirectionUp -> {
                        vm.selected = maxOf(0, vm.selected - 1)
                        true
                    }
                    e.key == Key.Escape -> {
                        close()
                        true
                    }
                    e.key == Key.K && e.isCtrlPressed -> {
                        menu = current
                        true
                    }
                    e.key == Key.D && e.isCtrlPressed -> {
                        current?.let { vm.star(it.key) }
                        true
                    }
                    e.key == Key.Comma && e.isCtrlPressed -> {
                        vm.page = "Settings"
                        true
                    }
                    else -> false
                }
        }
    ) {
        Row(
            Modifier.fillMaxWidth().height(68.dp).padding(start = 17.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, Modifier.size(25.dp), colors.primary)
            Spacer(Modifier.width(12.dp))
            var field by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
            val editing =
                if (query == field.text) field else TextFieldValue(query, TextRange(query.length))
            BasicTextField(
                editing,
                { next ->
                    if (next.text.length <= 4096) {
                        field = next
                        if (next.text != query) vm.type(next.text)
                    }
                },
                Modifier.weight(1f).focusRequester(focus).onPreviewKeyEvent {
                    if (it.key == Key.Enter || it.key == Key.NumPadEnter) {
                        if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0)
                            run(items.getOrNull(vm.selected))
                        true
                    } else false
                },
                textStyle = TextStyle(color = colors.onSurface, fontSize = 19.sp),
                cursorBrush = SolidColor(colors.primary),
                singleLine = true,
                keyboardOptions =
                    KeyboardOptions(
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Go,
                        showKeyboardOnFocus = prefs.keyboard,
                    ),
                keyboardActions = KeyboardActions(onGo = { run(current) }),
                decorationBox = { inner ->
                    if (query.isEmpty())
                        Text(
                            "Search apps & commands",
                            fontSize = 17.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    inner()
                },
            )
            if (query.isNotEmpty())
                SmallIcon(Icons.Outlined.Close, "Clear") {
                    vm.type("")
                    focus.requestFocus()
                }
            val state by vm.store.bridge.state.collectAsStateWithLifecycle()
            SmallIcon(
                Icons.Outlined.Bolt,
                "Shizuku · " + state.label,
                if (state == Connection.READY) Color(0xff4ec68e) else colors.onSurfaceVariant,
            ) {
                vm.page = "Shizuku"
            }
            SmallIcon(Icons.Outlined.Tune, "Settings") { vm.page = "Settings" }
        }
        HorizontalDivider(color = colors.outlineVariant)
        if (vm.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            val progress by vm.progress.collectAsStateWithLifecycle()
            if (progress.isNotEmpty())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(progress, Modifier.weight(1f).padding(start = 18.dp), fontSize = 13.sp)
                    TextButton({ vm.job?.cancel() }) { Text("Cancel") }
                }
        }
        val output = vm.report
        Row(Modifier.weight(1f)) {
            if (output != null && !wide) Output(output, vm, Modifier.weight(1f))
            else
                LazyColumn(
                    Modifier.weight(1f),
                    state = list,
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    if (items.isEmpty())
                        item {
                            Text(
                                "No matches",
                                Modifier.padding(22.dp),
                                color = colors.onSurfaceVariant,
                            )
                        }
                    itemsIndexed(items, key = { _, item -> item.key }) { i, hit ->
                        Column {
                            if (items.getOrNull(i - 1)?.section != hit.section) Label(hit.section)
                            Entry(
                                hit,
                                selected == i,
                                hit.key in prefs.favorites,
                                vm,
                                prefs,
                                {
                                    vm.selected = i
                                    run(hit)
                                },
                                {
                                    vm.selected = i
                                    menu = hit
                                },
                            )
                        }
                    }
                }
            if (wide) {
                VerticalDivider()
                Box(
                    Modifier.weight(.84f)
                        .fillMaxHeight()
                        .background(colors.surfaceContainer.copy(alpha = .5f))
                ) {
                    if (output != null) Output(output, vm, Modifier.fillMaxSize())
                    else if (current != null)
                        Column(Modifier.padding(22.dp).verticalScroll(rememberScrollState())) {
                            Icon(
                                glyph(current.cmd.icon),
                                null,
                                Modifier.size(30.dp),
                                colors.primary,
                            )
                            Spacer(Modifier.height(20.dp))
                            Text(current.title, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                            Text(
                                current.detail,
                                Modifier.padding(vertical = 12.dp),
                                fontFamily = mono,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                current.cmd.capability.name,
                                fontSize = 11.sp,
                                color = colors.primary,
                            )
                            Spacer(Modifier.height(18.dp))
                            FilledTonalButton({ run(current) }) {
                                Text(if (current.incomplete) "Add argument" else "Run  ↵")
                            }
                        }
                }
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
        Row(
            Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Terminal, null, Modifier.size(18.dp), colors.primary)
            Text(
                "  Flux Command",
                fontSize = 12.sp,
                color = colors.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            if (output != null) TextButton({ vm.report = null }) { Text("Results") }
            else if (current != null)
                Box {
                    Row(
                        Modifier.clickable { menu = current }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (wide)
                            Text(
                                "↑ ↓   Navigate      ↵   Run        ",
                                fontFamily = mono,
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant,
                            )
                        Text("Actions   ", fontSize = 12.sp)
                        Text(
                            "Ctrl K",
                            fontFamily = mono,
                            fontSize = 11.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    val hit = menu
                    DropdownMenu(hit != null, { menu = null }) {
                        if (hit != null) {
                            DropdownMenuItem(
                                {
                                    Text(
                                        if (hit.key in prefs.favorites) "Remove favorite"
                                        else "Add favorite"
                                    )
                                },
                                {
                                    vm.star(hit.key)
                                    menu = null
                                },
                            )
                            hit.app?.let { app ->
                                listOf(
                                        "appinfo",
                                        "grants",
                                        "permissions",
                                        "package",
                                        "copy",
                                        "notifications",
                                    )
                                    .forEach { id ->
                                        registry.restore(id + ":" + app.pkg)?.let { other ->
                                            DropdownMenuItem(
                                                { Text(other.cmd.name) },
                                                {
                                                    menu = null
                                                    run(other)
                                                },
                                            )
                                        }
                                    }
                            }
                            DropdownMenuItem(
                                { Text("Copy command") },
                                {
                                    activity.copyText(hit.syntax)
                                    menu = null
                                },
                            )
                        }
                    }
                }
        }
    }
}

@Composable
fun Entry(
    hit: Hit,
    active: Boolean,
    star: Boolean,
    vm: Model,
    prefs: Config,
    run: () -> Unit,
    more: () -> Unit,
) {
    val bg by
        animateColorAsState(
            if (active) colors.primary.copy(alpha = .14f) else Color.Transparent,
            tween(if (prefs.animate) 100 else 0),
        )
    Row(
        Modifier.padding(horizontal = 7.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = run)
            .padding(start = 12.dp, end = 2.dp)
            .heightIn(min = 58.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val pkg = hit.app?.pkg
        val icon by
            produceState<android.graphics.Bitmap?>(null, pkg) {
                if (pkg != null) value = vm.store.icon(pkg)
            }
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            val bmp = icon
            if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize())
            else
                Icon(
                    glyph(hit.cmd.icon),
                    null,
                    Modifier.size(22.dp),
                    if (active) colors.primary else colors.onSurfaceVariant,
                )
        }
        Column(Modifier.weight(1f).padding(horizontal = 11.dp, vertical = 7.dp)) {
            val answer = hit.cmd.icon == Symbol.CALC && hit.hint != null && !hit.incomplete
            Text(
                if (answer) hit.detail else hit.title,
                fontFamily = if (answer) mono else FontFamily.Default,
                fontSize = if (answer) 21.sp else 15.sp,
                lineHeight = if (answer) 26.sp else 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (answer) hit.title else hit.detail,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = if (pkg != null || (!answer && hit.hint != null)) mono else FontFamily.Default,
                color = colors.onSurfaceVariant,
            )
        }
        if (star) Icon(Icons.Outlined.Star, "Favorite", Modifier.size(16.dp), colors.primary)
        SmallIcon(Icons.Outlined.MoreHoriz, "Actions for " + hit.title, click = more)
    }
}

@Composable
fun Output(output: Report, vm: Model, modifier: Modifier) {
    val activity = LocalActivity.current as MainActivity
    val apps by vm.store.apps.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) {
            uri ->
            if (uri != null)
                vm.store.scope.launch {
                    val result = runCatching {
                        requireNotNull(context.contentResolver.openOutputStream(uri))
                            .bufferedWriter()
                            .use { it.write(output.plain()) }
                    }
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(
                                context,
                                if (result.isSuccess) "Report saved" else "Export failed",
                                android.widget.Toast.LENGTH_SHORT,
                            )
                            .show()
                    }
                }
        }
    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (output.packageName != null) {
                    val app = apps.singleOrNull { it.pkg == output.packageName }
                    if (app != null)
                        SmallIcon(Icons.Outlined.Settings, "App settings") {
                            runCatching {
                                    context.startActivity(
                                        Intent(
                                            android.provider.Settings
                                                .ACTION_APPLICATION_DETAILS_SETTINGS,
                                            android.net.Uri.fromParts("package", app.pkg, null),
                                        )
                                    )
                                }
                                .onFailure { context.toast("Settings unavailable") }
                        }
                }
                Text(
                    output.title,
                    Modifier.weight(1f),
                    color = if (output.error) colors.error else colors.primary,
                    fontWeight = FontWeight.Medium,
                )
                SmallIcon(Icons.Outlined.FileDownload, "Export") {
                    export.launch("flux-report.txt")
                }
                SmallIcon(Icons.Outlined.ContentCopy, "Copy all") {
                    vm.store.copyText(output.plain())
                }
            }
        }
        items(output.undo) { syntax ->
            TextButton({
                runCatching { vm.registry.value.resolve(syntax) }
                    .onSuccess { vm.select(it.copy(hint = syntax), activity) }
                    .onFailure { context.toast("Enable restore in Settings first") }
            }) {
                Text("Undo · " + syntax.removePrefix("restore "))
            }
        }
        items(output.fields) { (key, value) ->
            Column(
                Modifier.fillMaxWidth()
                    .clickable { vm.store.copyText(value) }
                    .padding(vertical = 9.dp)
            ) {
                if (key.isNotEmpty()) Text(key, fontSize = 12.sp, color = colors.onSurfaceVariant)
                Text(
                    value,
                    fontFamily = mono,
                    fontSize =
                        if (output.title == "Calculator" && !output.error && value.length < 17)
                            27.sp
                        else 15.sp,
                    lineHeight = 24.sp,
                )
            }
        }
    }
}
