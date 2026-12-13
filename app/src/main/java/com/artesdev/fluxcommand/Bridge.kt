package com.artesdev.fluxcommand

import android.content.*
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.*
import flux.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import rikka.shizuku.Shizuku

class Bridge(private val app: Flux) {
    val state = MutableStateFlow(Connection.ABSENT)
    val detail = MutableStateFlow("")
    private val mutex = Mutex()
    @Volatile private var denied = false
    @Volatile private var lost = false

    private fun arguments() =
        Shizuku.UserServiceArgs(ComponentName(app, ControlService::class.java))
            .processNameSuffix("control")
            .daemon(false)
            .version(BuildConfig.VERSION_CODE)
            .tag("flux-" + java.util.UUID.randomUUID())

    init {
        Shizuku.addBinderDeadListener {
            lost = true
            state.value = Connection.LOST
            detail.value = ""
        }
        Shizuku.addBinderReceivedListenerSticky {
            lost = false
            refresh()
        }
        Shizuku.addRequestPermissionResultListener { _, result ->
            denied = result != PERMISSION_GRANTED
            refresh()
        }
        refresh()
    }

    private fun inspect(): Connection = runCatching {
        val active = Shizuku.pingBinder()
        connection(
            app.packageManager.getLaunchIntentForPackage(MANAGER) != null,
            active,
            if (active) Shizuku.getVersion() else 0,
            active && Shizuku.checkSelfPermission() == PERMISSION_GRANTED,
            denied || (active && Shizuku.shouldShowRequestPermissionRationale()),
            lost,
        )
    }
        .getOrDefault(Connection.UNAVAILABLE)

    fun refresh() {
        app.scope.launch {
            val next = inspect()
            if (next != Connection.READY) detail.value = ""
            state.value = next
        }
    }

    fun authorize() {
        if (state.value in setOf(Connection.ASK, Connection.DENIED))
            runCatching { Shizuku.requestPermission(61) }.onFailure { refresh() }
    }

    suspend fun call(op: (IControl) -> Bundle): String =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val connection = inspect()
                state.value = connection
                check(connection == Connection.READY) { "Shizuku · " + connection.label }
                val args = arguments()
                val ready = CompletableDeferred<IControl>()
                val client =
                    object : ServiceConnection {
                        override fun onServiceConnected(c: ComponentName, b: IBinder) {
                            ready.complete(IControl.Stub.asInterface(b))
                        }

                        override fun onServiceDisconnected(c: ComponentName) {
                            ready.completeExceptionally(DeadObjectException())
                        }
                    }
                try {
                    Shizuku.bindUserService(args, client)
                    withTimeoutOrNull(24000) {
                        val remote = ready.await()
                        val result = CompletableDeferred<Bundle>()
                        val task =
                            app.scope.launch {
                                try {
                                    result.complete(op(remote))
                                } catch (e: Exception) {
                                    result.completeExceptionally(e)
                                }
                            }
                        val reply =
                            try {
                                result.await()
                            } finally {
                                task.cancel()
                            }
                        reply.getString("failure")?.let { error(it) }
                        requireNotNull(reply.getString("value"))
                    } ?: error("Shizuku timed out. Check the current state.")
                } catch (e: Exception) {
                    detail.value =
                        Connection.UNAVAILABLE.label + " · " + (e.message ?: "Service disconnected")
                    refresh()
                    throw e
                } finally {
                    runCatching { Shizuku.unbindUserService(args, client, true) }
                }
            }
        }
}
