package com.artesdev.fluxcommand

import android.app.Application
import android.content.*
import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import flux.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

@androidx.room.Entity data class Visit(@PrimaryKey val id: String, val count: Int, val time: Long)

@Dao
interface Visits {
    @Query("SELECT * FROM Visit ORDER BY time DESC LIMIT 200") fun observe(): Flow<List<Visit>>

    @Query(
        "INSERT OR REPLACE INTO Visit VALUES (:id, COALESCE((SELECT count FROM Visit WHERE id=:id),0)+1,:now)"
    )
    suspend fun record(id: String, now: Long)

    @Query("DELETE FROM Visit WHERE time < :cutoff") suspend fun prune(cutoff: Long)

    @Query("DELETE FROM Visit") suspend fun clear()
}

@Database(entities = [Visit::class], version = 1)
abstract class History : RoomDatabase() {
    abstract fun visits(): Visits
}

private val Context.data by preferencesDataStore("flux")
private val choices = stringPreferencesKey("config")

class Flux : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val history by lazy {
        Room.databaseBuilder(this, History::class.java, "history.db").build().visits()
    }
    val prefs by lazy {
        data.data
            .map { row ->
                row[choices]?.let { runCatching { Json.decodeFromString<Config>(it) }.getOrNull() }
                    ?: Config()
            }
            .distinctUntilChanged()
    }

    suspend fun edit(change: (Config) -> Config) {
        data.edit { row ->
            val before = row[choices]?.let { Json.decodeFromString<Config>(it) } ?: Config()
            row[choices] = Json.encodeToString(change(before))
        }
    }

    val bridge by lazy { Bridge(this) }
    val apps = MutableStateFlow<List<App>>(emptyList())
    private val icons = LruCache<String, Bitmap>(72)

    suspend fun icon(pkg: String) =
        withContext(Dispatchers.IO) {
            icons[pkg]
                ?: runCatching {
                        packageManager.getApplicationIcon(pkg).toBitmap(88, 88).also {
                            icons.put(pkg, it)
                        }
                    }
                    .getOrNull()
        }

    val packageLock = kotlinx.coroutines.sync.Mutex()
    private var scan: Job? = null

    @Synchronized
    fun refresh() {
        scan?.cancel()
        scan = scope.launch {
            packageLock.withLock {
                val pm = packageManager
                val protected = runCatching { protectedApps() }.getOrNull()
                val records = frozen()
                val list =
                    pm.queryIntentActivities(
                            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                            0,
                        )
                        .distinctBy { it.activityInfo.packageName }
                        .filter { it.activityInfo.packageName != packageName }
                        .mapNotNull { entry ->
                            ensureActive()
                            runCatching {
                                    App(
                                        entry.activityInfo.packageName,
                                        entry.loadLabel(pm).toString(),
                                        protected != null &&
                                            eligible(entry.activityInfo.applicationInfo, protected),
                                    )
                                }
                                .getOrNull()
                        }
                        .sortedBy { it.label.lowercase() }
                ensureActive()
                // If Android or the user already recovered an app, discard its stale journal.
                val pending = records.filterNot { record -> list.any { it.pkg == record.pkg } }
                for (record in records - pending.toSet()) recovery
                    .edit()
                    .remove("f:" + record.pkg)
                    .apply()
                apps.value = pending + list
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch { syncShortcuts() }
        registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, i: Intent) {
                    i.data?.schemeSpecificPart?.let { icons.remove(it) }
                    refresh()
                }
            },
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addDataScheme("package")
            },
        )
        refresh()
    }
}
