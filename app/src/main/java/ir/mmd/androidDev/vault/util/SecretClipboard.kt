package ir.mmd.androidDev.vault.util

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.widget.Toast
import ir.mmd.androidDev.vault.R
import ir.mmd.androidDev.vault.model.AppSettings

object SecretClipboard {
	private const val CLEAR_DELAY = 30_000L
	private const val LABEL = "Vault"
	private val handler = Handler(Looper.getMainLooper())
	
	fun copy(context: Context, content: String) {
		val clipboard = context.applicationContext.getSystemService(ClipboardManager::class.java)
		clipboard.setPrimaryClip(ClipData.newPlainText(LABEL, content).apply {
			// Keeps the content out of the system's clipboard preview.
			description.extras = PersistableBundle().apply {
				putBoolean(
					if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE",
					true
				)
			}
		})
		
		// Newer versions already show their own confirmation.
		if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, R.string.text_copied, Toast.LENGTH_SHORT).show()
		
		handler.removeCallbacksAndMessages(null)
		if (AppSettings.clearClipboard) handler.postDelayed({ clear(clipboard) }, CLEAR_DELAY)
	}
	
	private fun clear(clipboard: ClipboardManager) {
		// In the background Android doesn't let apps see what is on the clipboard, so this can only check sometimes.
		val label = clipboard.primaryClipDescription?.label
		if (label != null && label != LABEL) return
		
		if (Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip()
		else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
	}
}
