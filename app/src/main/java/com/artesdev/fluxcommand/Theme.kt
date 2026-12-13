package com.artesdev.fluxcommand

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import flux.*

val mono = FontFamily.Monospace
val colors
    @Composable get() = MaterialTheme.colorScheme

@Composable
fun FluxTheme(c: Config, content: @Composable () -> Unit) {
    val dark =
        when (c.theme) {
            "System" -> isSystemInDarkTheme()
            "Light" -> false
            else -> true
        }
    val tint =
        when (c.accent) {
            "Mint" -> if (dark) Color(0xff64d5a0) else Color(0xff007452)
            "Amber" -> if (dark) Color(0xfff1b96b) else Color(0xff905300)
            else -> if (dark) Color(0xff8b9dff) else Color(0xff4656bd)
        }
    val black = c.theme == "OLED"
    val scheme =
        if (dark)
            darkColorScheme(
                primary = tint,
                onPrimary = Color(0xff101113),
                background = if (black) Color.Black else Color(0xff101113),
                surface = if (black) Color.Black else Color(0xff1a1c20),
                surfaceContainer = if (black) Color(0xff141517) else Color(0xff24272d),
                onSurface = Color(0xfff4f5f7),
                onSurfaceVariant = Color(0xff9399a5),
                outlineVariant = Color(0xff33363c),
                error = Color(0xffff7777),
            )
        else
            lightColorScheme(
                primary = tint,
                background = Color(0xfff2f3f6),
                surface = Color.White,
                surfaceContainer = Color(0xffeef0f5),
                onSurface = Color(0xff171922),
                onSurfaceVariant = Color(0xff5d6271),
                outlineVariant = Color(0xffe2e4ed),
            )
    MaterialTheme(
        colorScheme =
            scheme.copy(
                surfaceContainerHigh = scheme.surfaceContainer,
                secondaryContainer = tint.copy(alpha = .18f),
                onSecondaryContainer = tint,
            ),
        content = content,
    )
}

fun glyph(icon: Symbol) =
    with(Icons.Outlined) {
        when (icon) {
            Symbol.CALC -> Calculate
            Symbol.APP -> Apps
            Symbol.BATTERY -> BatteryChargingFull
            Symbol.WIFI -> Wifi
            Symbol.BLUETOOTH -> Bluetooth
            Symbol.KEY -> Keyboard
            Symbol.NETWORK -> Language
            Symbol.SOUND -> Icons.AutoMirrored.Outlined.VolumeUp
            Symbol.SCREEN -> Smartphone
            Symbol.STORAGE -> Storage
            Symbol.SECURITY -> Shield
            Symbol.CODE -> Code
            Symbol.INFO -> Info
            Symbol.SEARCH -> Search
            Symbol.TIME -> Schedule
            Symbol.MACRO -> Layers
            Symbol.STAR -> Star
            Symbol.POWER -> PowerSettingsNew
            Symbol.COPY -> ContentCopy
            Symbol.SETTINGS -> Settings
        }
    }
