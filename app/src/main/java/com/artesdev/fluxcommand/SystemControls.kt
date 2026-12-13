package com.artesdev.fluxcommand

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities.*
import android.net.wifi.WifiInfo
import androidx.core.content.edit
import flux.*
import kotlin.math.roundToInt

fun Context.network(op: Network): Report {
    val cm = getSystemService(ConnectivityManager::class.java)
    val network = cm.activeNetwork ?: return Report("Connectivity", "No active network")
    val caps = requireNotNull(cm.getNetworkCapabilities(network))
    val links = requireNotNull(cm.getLinkProperties(network))
    val fields = buildList {
        if (op == Network.CONNECTIVITY || op == Network.CONNECTION) {
            add(
                "Transport" to
                    mapOf(
                            TRANSPORT_WIFI to "Wi-Fi",
                            TRANSPORT_CELLULAR to "Cellular",
                            TRANSPORT_VPN to "VPN",
                            TRANSPORT_ETHERNET to "Ethernet",
                        )
                        .filterKeys { caps.hasTransport(it) }
                        .values
                        .joinToString()
                        .ifEmpty { "Other" }
            )
            add(
                "Internet validated by Android" to
                    caps.hasCapability(NET_CAPABILITY_VALIDATED).toString()
            )
            add("Captive portal" to caps.hasCapability(NET_CAPABILITY_CAPTIVE_PORTAL).toString())
            add("Metered" to cm.isActiveNetworkMetered.toString())
        }
        if (op == Network.IP || op == Network.CONNECTIVITY)
            links.linkAddresses.forEach {
                add("Local IP" to (it.address.hostAddress ?: "Unavailable"))
            }
        if (op == Network.RESOLVERS || op == Network.CONNECTIVITY) {
            add(
                "Private DNS" to
                    (links.privateDnsServerName
                        ?: if (links.isPrivateDnsActive) "Active" else "Inactive")
            )
            links.dnsServers.forEach { add("Resolver" to (it.hostAddress ?: "Unavailable")) }
        }
        if (op == Network.WIRELESS) {
            val wifi = caps.transportInfo as? WifiInfo
            if (wifi == null) add("Wi-Fi" to "No visible Wi-Fi transport")
            else {
                add("Signal" to "${wifi.rssi} dBm")
                add("Frequency" to "${wifi.frequency} MHz")
                add("Link speed" to "${wifi.linkSpeed} Mbps")
            }
        }
    }
    return Report("Network", fields.ifEmpty { listOf("" to "No visible addresses") })
}

suspend fun Flux.applySetting(hit: Hit): Report {
    val restore = hit.cmd.action == Restore
    val op =
        if (restore) Setting.valueOf((hit.input as Input.Choice).key) else hit.cmd.action as Setting
    val key = "s:" + op.name
    bridge.call { service ->
        val prior =
            if (restore) requireNotNull(recovery.getString(key, null)) { "No previous value saved" }
            else {
                val before =
                    if (op == Setting.DNS) service.readDns() else service.readDisplay(op.ordinal)
                before.getString("failure")?.let { error(it) }
                requireNotNull(before.getString("value"))
            }
        if (!restore) {
            // A durable journal must exist before a change crosses the Binder boundary.
            check(restorable(op, prior)) {
                "Current value cannot be safely restored. Use Android settings."
            }
            check(saveRecovery(key, prior)) { "Could not save previous value" }
        }
        if (op == Setting.DNS) {
            val (mode, host) =
                if (restore) prior.split('|')
                else
                    when (val value = (hit.input as Input.Choice).key) {
                        "automatic" -> listOf("opportunistic", "null")
                        "off" -> listOf("off", "null")
                        else -> listOf("hostname", value)
                    }
            service.setDns(mode, host)
        } else {
            val value =
                if (restore) prior.toInt()
                else
                    when (val arg = hit.input) {
                        is Input.Amount ->
                            if (op == Setting.BRIGHTNESS) (arg.value * 2.55).roundToInt()
                            else arg.value
                        is Input.Toggle -> if (arg.enabled) 1 else 0
                        else -> error("Missing value")
                    }
            service.let {
                when (op) {
                    Setting.BRIGHTNESS -> it.setBrightness(value)
                    Setting.TIMEOUT -> it.setTimeout(value)
                    Setting.ROTATE -> it.setRotation(value == 1)
                    Setting.ADAPTIVE -> it.setAdaptive(value == 1)
                    Setting.DARK -> it.setNight(value)
                    Setting.DNS -> error("Invalid value")
                }
            }
        }
    }
    if (restore) recovery.edit { remove(key) }
    return if (restore) Report(hit.cmd.name, "Previous value restored")
    else
        Report(hit.cmd.name, "Saved · verified in Android settings")
            .copy(undo = listOf("restore " + op.name.lowercase()))
}
