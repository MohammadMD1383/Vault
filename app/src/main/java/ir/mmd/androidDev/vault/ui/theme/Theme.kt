package ir.mmd.androidDev.vault.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import ir.mmd.androidDev.vault.model.AppSettings

private val darkColorScheme = darkColorScheme()
private val lightColorScheme = lightColorScheme()

@Composable
fun VaultTheme(
	darkTheme: Boolean = isSystemInDarkTheme(),
	dynamicColor: Boolean = true,
	content: @Composable () -> Unit
) {
	val context = LocalContext.current
	val dynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
	val dark = if (dynamic) dynamicDarkColorScheme(context) else darkColorScheme
	val light = if (dynamic) dynamicLightColorScheme(context) else lightColorScheme
	val isDark = when (AppSettings.theme) {
		AppSettings.Theme.Dark -> true
		AppSettings.Theme.Light -> false
		AppSettings.Theme.SystemDefault -> darkTheme
	}
	val colorScheme = if (isDark) dark else light
	
	val view = LocalView.current
	if (!view.isInEditMode) {
		SideEffect {
			val window = (view.context as Activity).window
			WindowCompat.getInsetsController(window, view).apply {
				isAppearanceLightStatusBars = !isDark
				isAppearanceLightNavigationBars = !isDark
			}
		}
	}
	
	MaterialExpressiveTheme(
		colorScheme = colorScheme,
		content = content
	)
}