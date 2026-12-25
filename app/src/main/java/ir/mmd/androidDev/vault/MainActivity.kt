package ir.mmd.androidDev.vault

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import ir.mmd.androidDev.vault.model.AppSettings
import ir.mmd.androidDev.vault.ui.VaultActions
import ir.mmd.androidDev.vault.ui.VaultApp
import ir.mmd.androidDev.vault.ui.theme.VaultTheme

class MainActivity : FragmentActivity() {
	private val viewModel by viewModels<VaultViewModel>()
	
	private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
		viewModel.export(it)
	}
	
	private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) {
		viewModel.import(it)
	}
	
	// Android 9 and 10 can't combine strong biometrics with the screen lock.
	private val authenticators = when (Build.VERSION.SDK_INT) {
		28, 29 -> BIOMETRIC_WEAK or DEVICE_CREDENTIAL
		else -> BIOMETRIC_STRONG or DEVICE_CREDENTIAL
	}
	
	private lateinit var biometricPrompt: BiometricPrompt
	
	private val actions = object : VaultActions {
		override fun authenticate() = this@MainActivity.authenticate()
		
		override fun setAuthenticationEnabled(enabled: Boolean) {
			when {
				!enabled -> AppSettings.authenticationEnabled = false
				canAuthenticate() -> authenticate()
				else -> viewModel.show(Message(R.string.error_no_screen_lock))
			}
		}
		
		override fun export() = exportLauncher.launch("vault.bak")
		override fun import() = importLauncher.launch(arrayOf("*/*"))
	}
	
	override fun onCreate(savedInstanceState: Bundle?) {
		installSplashScreen()
		AppSettings.load(this)
		super.onCreate(savedInstanceState)
		enableEdgeToEdge()
		if (AppSettings.hideInRecents) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
		
		// Has to be created every time, so that a prompt that is still open after a rotation reports back here.
		biometricPrompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
			override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
				viewModel.authenticating = false
				// If the vault isn't locked, the prompt came from the switch in the settings.
				if (viewModel.locked) viewModel.unlock() else AppSettings.authenticationEnabled = true
			}
			
			override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
				viewModel.authenticating = false
			}
		})
		
		setContent {
			LaunchedEffect(AppSettings.hideInRecents) {
				if (AppSettings.hideInRecents) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
				else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
			}
			
			VaultTheme {
				VaultApp(viewModel, actions)
			}
		}
	}
	
	override fun onStop() {
		super.onStop()
		if (!isChangingConfigurations) viewModel.onLeave()
	}
	
	private fun canAuthenticate() = when (BiometricManager.from(this).canAuthenticate(authenticators)) {
		BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
		BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
		BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED -> false
		
		else -> true
	}
	
	private fun authenticate() {
		if (!canAuthenticate()) {
			// Whoever removed the screen lock had to pass it first, and the vault would be stuck otherwise.
			AppSettings.authenticationEnabled = false
			viewModel.unlock()
			viewModel.show(Message(R.string.error_no_screen_lock))
			return
		}
		
		viewModel.authenticating = true
		biometricPrompt.authenticate(
			BiometricPrompt.PromptInfo.Builder()
				.setTitle(getString(R.string.auth_title))
				.setSubtitle(getString(R.string.auth_sub_title))
				.setAllowedAuthenticators(authenticators)
				.build()
		)
	}
}
