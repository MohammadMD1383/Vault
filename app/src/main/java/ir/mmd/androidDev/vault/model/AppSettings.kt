package ir.mmd.androidDev.vault.model

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import ir.mmd.androidDev.vault.data.LegacyFormat
import java.io.File
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Settings are saved as soon as they change, and composables that read them update by themselves. */
object AppSettings {
	enum class Theme { SystemDefault, Light, Dark }
	enum class Palette { Wallpaper, Lagoon, Iris, Ember }
	enum class SortOrder { Name, Newest }
	
	private const val LEGACY_FILE = "ir.mmd.androidDev.vault.model.AppSettings"
	
	private var preferences: SharedPreferences? = null
	private val settings = mutableListOf<Setting<*>>()
	
	var authenticationEnabled by boolean("authenticationEnabled", false)
	var lockOnLeave by boolean("lockOnLeave", false)
	
	/** Whether someone who already used the lock was asked to choose a password for it. */
	var passwordOffered by boolean("passwordOffered", false)
	var hideInRecents by boolean("hideInRecents", true)
	var concealContent by boolean("concealContent", true)
	var clearClipboard by boolean("clearClipboard", true)
	var closeAfterCopy by boolean("closeAfterCopy", true)
	var theme by enum("theme", Theme.SystemDefault)
	var palette by enum("palette", Palette.Wallpaper)
	var sortOrder by enum("sortOrder", SortOrder.Name)
	
	/** Epoch millis of the last exported backup, or 0 if there is none. */
	var lastBackupAt by Setting(0L, { getLong("lastBackupAt", it) }, { putLong("lastBackupAt", it) })
	
	fun load(context: Context) {
		val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
		this.preferences = preferences
		settings.forEach { it.load(preferences) }
		importLegacySettings(File(context.filesDir, LEGACY_FILE))
	}
	
	private fun importLegacySettings(file: File) {
		if (!file.exists()) return
		
		try {
			val legacy = LegacyFormat.readSettings(file.readBytes())
			authenticationEnabled = legacy.authenticationEnabled
			lockOnLeave = legacy.authenticationExpiresOnPause
			closeAfterCopy = legacy.closePreviewAfterCopy
			theme = Theme.entries.find { it.name == legacy.theme } ?: Theme.SystemDefault
		} catch (e: Exception) {
			// The vault may have been locked, and nobody should get in just because this file is damaged.
			Log.w("AppSettings", "Could not read the old settings", e)
			authenticationEnabled = true
		}
		
		file.delete()
	}
	
	private fun boolean(key: String, default: Boolean) =
		Setting(default, { getBoolean(key, it) }, { putBoolean(key, it) })
	
	private inline fun <reified T : Enum<T>> enum(key: String, default: T) = Setting(
		default,
		{ fallback -> enumValues<T>().find { it.name == getString(key, null) } ?: fallback },
		{ putString(key, it.name) }
	)
	
	private class Setting<T>(
		private val default: T,
		private val read: SharedPreferences.(default: T) -> T,
		private val write: SharedPreferences.Editor.(T) -> Unit
	) : ReadWriteProperty<AppSettings, T> {
		private var value by mutableStateOf(default)
		
		init {
			settings += this
		}
		
		fun load(preferences: SharedPreferences) {
			value = preferences.read(default)
		}
		
		override fun getValue(thisRef: AppSettings, property: KProperty<*>) = value
		
		override fun setValue(thisRef: AppSettings, property: KProperty<*>, value: T) {
			this.value = value
			preferences?.edit { write(value) }
		}
	}
}
