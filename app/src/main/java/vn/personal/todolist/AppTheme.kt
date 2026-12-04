package vn.personal.todolist

import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

internal enum class AppTheme(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

internal const val THEME_KEY = "theme"

internal fun Context.themePreferences(): SharedPreferences =
    getSharedPreferences("appearance", Context.MODE_PRIVATE)

internal fun SharedPreferences.readTheme(): AppTheme {
    val saved = getString(THEME_KEY, null)
    return AppTheme.entries.find { it.name == saved } ?: AppTheme.SYSTEM
}

internal fun Context.applyStartupTheme(theme: AppTheme) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mode = when (theme) {
            AppTheme.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            AppTheme.LIGHT -> UiModeManager.MODE_NIGHT_NO
            AppTheme.DARK -> UiModeManager.MODE_NIGHT_YES
        }
        getSystemService(UiModeManager::class.java).setApplicationNightMode(mode)
    }
}

internal fun Context.updateLauncherIcon(theme: AppTheme, configuration: Configuration = resources.configuration) {
    val dark = when (theme) {
        AppTheme.SYSTEM -> (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
    }
    val active = if (dark) "DarkLauncher" else "LightLauncher"
    val inactive = if (dark) "LightLauncher" else "DarkLauncher"
    val settings = listOf(
        ComponentName(packageName, "$packageName.$active") to PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        ComponentName(packageName, "$packageName.$inactive") to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
    ).filter { (component, state) -> packageManager.getComponentEnabledSetting(component) != state }
    if (settings.isEmpty()) return
    val flags = PackageManager.DONT_KILL_APP
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.setComponentEnabledSettings(settings.map { (component, state) ->
            PackageManager.ComponentEnabledSetting(component, state, flags)
        })
    } else {
        settings.forEach { (component, state) ->
            packageManager.setComponentEnabledSetting(component, state, flags)
        }
    }
}

internal fun monochromeColors(dark: Boolean): ColorScheme {
    val background = if (dark) Color.Black else Color.White
    val ink = if (dark) Color.White else Color.Black
    val panel = if (dark) Color(0xFF222222) else Color(0xFFF1F1F1)
    val muted = if (dark) Color(0xFFB8B8B8) else Color(0xFF515151)
    return lightColorScheme(
        primary = ink, onPrimary = background, primaryContainer = panel, onPrimaryContainer = ink,
        inversePrimary = background,
        secondary = ink, onSecondary = background, secondaryContainer = panel, onSecondaryContainer = ink,
        tertiary = ink, onTertiary = background, tertiaryContainer = panel, onTertiaryContainer = ink,
        background = background, onBackground = ink, surface = background, onSurface = ink,
        surfaceVariant = panel, onSurfaceVariant = muted, surfaceTint = ink,
        inverseSurface = ink, inverseOnSurface = background,
        error = ink, onError = background, errorContainer = panel, onErrorContainer = ink,
        outline = muted, outlineVariant = muted, scrim = Color.Black,
        surfaceBright = background, surfaceDim = panel, surfaceContainer = panel,
        surfaceContainerHigh = panel, surfaceContainerHighest = panel,
        surfaceContainerLow = panel, surfaceContainerLowest = background,
        primaryFixed = panel, primaryFixedDim = panel, onPrimaryFixed = ink, onPrimaryFixedVariant = muted,
        secondaryFixed = panel, secondaryFixedDim = panel, onSecondaryFixed = ink, onSecondaryFixedVariant = muted,
        tertiaryFixed = panel, tertiaryFixedDim = panel, onTertiaryFixed = ink, onTertiaryFixedVariant = muted,
    )
}
