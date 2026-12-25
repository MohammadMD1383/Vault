package ir.mmd.androidDev.vault.ui.theme

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import ir.mmd.androidDev.vault.model.AppSettings
import ir.mmd.androidDev.vault.model.AppSettings.Palette

val supportsWallpaperColors = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun colorSchemeOf(palette: Palette, dark: Boolean): ColorScheme = when (palette) {
	Palette.Wallpaper -> if (supportsWallpaperColors) {
		val context = LocalContext.current
		if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
	} else {
		if (dark) LagoonDark else LagoonLight
	}
	
	Palette.Lagoon -> if (dark) LagoonDark else LagoonLight
	Palette.Iris -> if (dark) IrisDark else IrisLight
	Palette.Ember -> if (dark) EmberDark else EmberLight
}

@Composable
fun isVaultDark() = when (AppSettings.theme) {
	AppSettings.Theme.Dark -> true
	AppSettings.Theme.Light -> false
	AppSettings.Theme.SystemDefault -> isSystemInDarkTheme()
}

@Composable
fun VaultTheme(
	darkTheme: Boolean = isVaultDark(),
	palette: Palette = AppSettings.palette,
	content: @Composable () -> Unit
) {
	val window = LocalActivity.current?.window
	val view = LocalView.current
	if (window != null) SideEffect {
		WindowCompat.getInsetsController(window, view).apply {
			isAppearanceLightStatusBars = !darkTheme
			isAppearanceLightNavigationBars = !darkTheme
		}
	}
	
	MaterialExpressiveTheme(
		colorScheme = colorSchemeOf(palette, darkTheme),
		motionScheme = MotionScheme.expressive(),
		typography = Typography,
		content = content
	)
}
