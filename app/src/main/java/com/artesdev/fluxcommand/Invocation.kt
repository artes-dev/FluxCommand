package com.artesdev.fluxcommand

import android.app.*
import android.app.role.RoleManager
import android.content.*
import android.content.pm.*
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import flux.*
import kotlinx.coroutines.flow.*

fun Context.paletteIntent(query: String = "") =
    Intent(this, MainActivity::class.java)
        .setAction(packageName + ".OPEN")
        .putExtra("query", query)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

fun Context.shortcut(hit: Hit? = null) =
    ShortcutInfo.Builder(this, hit?.key ?: "palette")
        .setShortLabel((hit?.title ?: "Flux Command").take(38))
        .setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
        .setIntent(paletteIntent(hit?.syntax.orEmpty()))
        .build()

suspend fun Flux.syncShortcuts() {
    combine(prefs, apps) { config, apps ->
            val commands = allCommands() + config.macros.map { it.command() }
            val registry = Registry(commands, apps, config)
            config.favorites.mapNotNull(registry::restore).take(4).map { it.key to it.title }
        }
        .distinctUntilChanged()
        .collect { entries ->
            runCatching {
                val manager = getSystemService(ShortcutManager::class.java)
                if (!manager.isRateLimitingActive)
                    manager.dynamicShortcuts =
                        entries.take(manager.maxShortcutCountPerActivity).map { (key, title) ->
                            ShortcutInfo.Builder(this, key)
                                .setShortLabel(title.take(38))
                                .setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
                                .setIntent(paletteIntent(key.replace(':', ' ')))
                                .build()
                        }
            }
        }
}

class HandleService : Service() {
    companion object {
        val enabled = MutableStateFlow(false)
    }

    private var button: ImageButton? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this) || intent?.action == "stop") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (button != null) return START_NOT_STICKY
        val channel =
            NotificationChannel("handle", "Floating button", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(this, HandleService::class.java).setAction("stop"),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val notification =
            Notification.Builder(this, "handle")
                .setSmallIcon(R.drawable.tile)
                .setContentTitle("Flux Command")
                .setContentText("Floating button active · long-press to stop")
                .setOngoing(true)
                .addAction(Notification.Action.Builder(null as Icon?, "Stop", stop).build())
                .build()
        startForeground(42, notification)
        val size = (46 * resources.displayMetrics.density).toInt()
        val params =
            WindowManager.LayoutParams(
                    size,
                    size,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT,
                )
                .apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        val control =
            ImageButton(this).apply {
                setImageResource(R.drawable.tile)
                contentDescription = "Open Flux Command"
                background =
                    android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(0xee333957.toInt())
                    }
                setOnClickListener { runCatching { startActivity(paletteIntent()) } }
                setOnLongClickListener {
                    stopSelf()
                    true
                }
            }
        try {
            getSystemService(WindowManager::class.java).addView(control, params)
            button = control
            enabled.value = true
        } catch (e: RuntimeException) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        button?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        enabled.value = false
        super.onDestroy()
    }
}

fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

@Composable
private fun PowerButton() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var held by remember { mutableStateOf<Boolean?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            held = withContext(Dispatchers.IO) {
                runCatching {
                    context.getSystemService(RoleManager::class.java)
                        .isRoleHeld(RoleManager.ROLE_ASSISTANT)
                }.getOrNull()
            }
        }
    }
    Label("Hardware key")
    Option("Press and hold Power", if (held == true) "Manage" else "Set up") {
        val opened = listOf(
            Settings.ACTION_VOICE_INPUT_SETTINGS,
            Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
            Settings.ACTION_SETTINGS,
        ).any { action -> runCatching { context.startActivity(Intent(action)) }.isSuccess }
        if (!opened) context.toast("Open Android Settings → Default apps → Digital assistant app")
    }
    val instructions = if (held == true) {
        "Flux is your digital assistant. Hold Power while unlocked to open the palette."
    } else {
        "Choose Flux Command as your default digital assistant. This replaces your current assistant for other gestures too."
    }
    Text(
        instructions + "\n\nOn Pixel, open Settings → System → Gestures → Press and hold power button and select Digital assistant.",
        Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
        fontSize = 14.sp,
        color = colors.onSurfaceVariant,
    )
}

@Composable
fun Invocation() {
    val c = LocalContext.current
    val enabled by HandleService.enabled.collectAsStateWithLifecycle()
    PowerButton()
    Label("Other shortcuts")
    Option("Quick Settings tile", "Add") {
        if (Build.VERSION.SDK_INT >= 33)
            runCatching {
                c.getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(c, CommandTile::class.java),
                    "Flux Command",
                    Icon.createWithResource(c, R.drawable.tile),
                    c.mainExecutor,
                ) { result ->
                    c.toast(
                        when (result) {
                            1 -> "Already added"
                            2 -> "Tile added"
                            else -> "Edit Quick Settings to add Flux Command"
                        }
                    )
                }
            }
                .onFailure { c.toast("Edit Quick Settings to add Flux Command") }
        else c.toast("Edit Quick Settings and drag Flux Command into the panel")
    }
    Option("Home screen shortcut", "Pin") {
        runCatching {
                c.getSystemService(ShortcutManager::class.java)
                    .requestPinShortcut(c.shortcut(), null)
            }
            .onSuccess { if (!it) c.toast("Launcher does not support pinning") }
            .onFailure { c.toast("Unable to request shortcut") }
    }
    Option("Floating button", enabled.status()) {
        val intent = Intent(c, HandleService::class.java)
        runCatching {
            if (enabled) c.stopService(intent)
            else if (Settings.canDrawOverlays(c)) c.startForegroundService(intent)
            else
                c.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        ("package:" + c.packageName).toUri(),
                    )
                )
        }
            .onFailure { c.toast("Overlay unavailable") }
    }
    Text(
        "Grant display over other apps, then tap again. Long-press the button to stop it.\n\nKeyboard in Flux\n↑ ↓  Select     Enter  Run     Esc  Back\nCtrl K  Actions     Ctrl D  Favorite\nCtrl ,  Settings\n\nExternal keyboards and Flux Key can open the palette using the OPEN intent. Global key capture is unavailable.",
        Modifier.padding(18.dp),
        fontSize = 14.sp,
        color = colors.onSurfaceVariant,
    )
}
