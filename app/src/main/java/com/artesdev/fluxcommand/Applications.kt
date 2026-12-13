package com.artesdev.fluxcommand

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.*
import android.content.pm.*
import android.net.*
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import androidx.core.content.edit
import androidx.core.net.toUri
import flux.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock

fun Context.protectedApps(): Set<String> = buildSet {
    addAll(
        getSystemService(DevicePolicyManager::class.java).activeAdmins.orEmpty().map {
            it.packageName
        }
    )
    packageManager.queryIntentServices(Intent(VpnService.SERVICE_INTERFACE), 0).forEach {
        add(it.serviceInfo.packageName)
    }
    getSystemService(InputMethodManager::class.java).inputMethodList.forEach { add(it.packageName) }
    getSystemService(AccessibilityManager::class.java).installedAccessibilityServiceList.forEach {
        add(it.resolveInfo.serviceInfo.packageName)
    }
    packageManager
        .resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        ?.let { add(it.activityInfo.packageName) }
    getSystemService(TelecomManager::class.java).defaultDialerPackage?.let { add(it) }
    Telephony.Sms.getDefaultSmsPackage(this@protectedApps)?.let { add(it) }
    Settings.Secure.getString(contentResolver, "assistant")?.let { add(it.substringBefore('/')) }
}

fun Context.eligible(info: ApplicationInfo, protected: Set<String>) =
    android.os.Process.myUserHandle() == android.os.UserHandle.getUserHandleForUid(0) &&
        safePackage(
            info.packageName,
            info.enabled &&
                info.uid >= 10000 &&
                info.flags and
                    (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0,
            protected,
        )

// SharedPreferences KTX edit returns Unit. A failed journal commit must block the write.
@android.annotation.SuppressLint("UseKtx")
fun Context.saveRecovery(key: String, value: String) =
    recovery.edit().putString(key, value).commit()

val Context.recovery
    get() = getSharedPreferences("recovery", Context.MODE_PRIVATE)

fun Context.frozen() =
    recovery.all
        .filterKeys { it.startsWith("f:") }
        .map {
            App(it.key.removePrefix("f:"), it.value.toString(), frozen = true, launchable = false)
        }

suspend fun Flux.manage(activity: Activity, op: Manage, hit: Hit): Report? = packageLock.withLock {
    val pm = packageManager
    if (op == Manage.FROZEN)
        return Report(
            "Recovery",
            frozen()
                .map { it.label to "unfreeze " + it.pkg }
                .ifEmpty { listOf("" to "No changes recorded") },
        )
    val app = requireNotNull(hit.app)
    val pkg = app.pkg
    val uri = Uri.fromParts("package", pkg, null)
    fun details() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
    fun launcher() = requireNotNull(pm.getLaunchIntentForPackage(pkg)) { "Launcher unavailable" }
    fun output(text: String) = Report(app.label, text)
    return when (op) {
        Manage.INFO -> launch(activity, details())
        Manage.PERMISSION_SETTINGS -> {
            val permissionIntent =
                Intent("android.intent.action.MANAGE_APP_PERMISSIONS")
                    .putExtra(Intent.EXTRA_PACKAGE_NAME, pkg)
            val target =
                pm.resolveActivity(
                    permissionIntent,
                    PackageManager.MATCH_SYSTEM_ONLY or PackageManager.MATCH_DEFAULT_ONLY,
                ) ?: return launch(activity, details())
            permissionIntent.setPackage(target.activityInfo.packageName)
            try {
                launch(activity, permissionIntent)
            } catch (e: SecurityException) {
                launch(activity, details())
            } catch (e: ActivityNotFoundException) {
                launch(activity, details())
            }
        }
        Manage.NOTIFICATIONS ->
            launch(
                activity,
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
            )
        Manage.STORE ->
            launch(
                activity,
                Intent(
                    Intent.ACTION_VIEW,
                    ("https://play.google.com/store/apps/details?id=" + Uri.encode(pkg)).toUri(),
                ),
            )
        Manage.COPY -> {
            copyText(pkg)
            output("Package name copied")
        }
        Manage.PERMISSIONS,
        Manage.DETAILS,
        Manage.ACTIVITIES -> {
            val info =
                pm.getPackageInfo(
                    pkg,
                    PackageManager.GET_PERMISSIONS or
                        PackageManager.GET_ACTIVITIES or
                        PackageManager.MATCH_DISABLED_COMPONENTS,
                )
            val fields =
                when (op) {
                    Manage.PERMISSIONS ->
                        info.requestedPermissions.orEmpty().mapIndexed { i, perm ->
                            perm to
                                if (
                                    (info.requestedPermissionsFlags?.getOrNull(i) ?: 0) and
                                        PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
                                )
                                    "Granted"
                                else "Not granted"
                        }
                    Manage.ACTIVITIES ->
                        info.activities.orEmpty().map {
                            it.name to if (it.exported) "Exported" else "Internal"
                        }
                    else ->
                        listOf(
                            "Package" to pkg,
                            "Version" to (info.versionName ?: "Unknown"),
                            "Build" to info.longVersionCode.toString(),
                            "Target API" to info.applicationInfo?.targetSdkVersion.toString(),
                            "Minimum API" to info.applicationInfo?.minSdkVersion.toString(),
                            "First installed" to java.util.Date(info.firstInstallTime).toString(),
                        )
                }
            Report(app.label, fields.ifEmpty { listOf("" to "None declared") })
        }
        Manage.SPLIT -> {
            check(activity.isInMultiWindowMode) {
                "Start split screen from Recents first. Then choose the adjacent app here."
            }
            launch(
                activity,
                launcher()
                    .addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        Manage.UNFREEZE -> {
            check(frozen().any { it.pkg == pkg }) { "No recovery record" }
            val result = bridge.call { it.freezeApp(pkg, false) }
            recovery.edit { remove("f:$pkg") }
            refresh()
            output(result)
        }
        Manage.FREEZE,
        Manage.STOP,
        Manage.RESTART -> {
            check(eligible(pm.getApplicationInfo(pkg, 0), protectedApps())) {
                "Protected or unavailable application"
            }
            val launch = launcher()
            if (op == Manage.FREEZE) {
                check(!recovery.contains("f:$pkg"))
                check(saveRecovery("f:$pkg", app.label)) { "Could not save recovery record" }
                try {
                    val result = bridge.call { it.freezeApp(pkg, true) }
                    output(result)
                } catch (e: Exception) {
                    if (runCatching { pm.getApplicationInfo(pkg, 0).enabled }.getOrDefault(false))
                        recovery.edit { remove("f:$pkg") }
                    throw e
                } finally {
                    refresh()
                }
            } else {
                val result = bridge.call { it.stopApp(pkg) }
                if (op == Manage.RESTART)
                    try {
                        launch(activity, launch)
                    } catch (e: Exception) {
                        Report(app.label, "Stopped, but could not relaunch", true)
                    }
                else output(result)
            }
        }
        Manage.FROZEN -> error("Missing record")
    }
}
