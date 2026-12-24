package ir.mmd.androidDev.vault

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.mmd.androidDev.vault.data.Backup
import ir.mmd.androidDev.vault.data.Category
import ir.mmd.androidDev.vault.data.LegacyFormat
import ir.mmd.androidDev.vault.data.VaultItem
import ir.mmd.androidDev.vault.data.VaultStore
import ir.mmd.androidDev.vault.data.mergedWith
import ir.mmd.androidDev.vault.model.AppSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException

/** What the editor holds until it is saved. It lives here so that leaving the app doesn't lose it. */
class Draft(val original: VaultItem?, category: Category) {
	val title = TextFieldState(original?.title.orEmpty())
	val content = TextFieldState(original?.content.orEmpty())
	val format = TextFieldState(original?.format.orEmpty())
	var category by mutableStateOf(category)
	
	/** Only for categories where it makes sense. The text is kept, in case the category changes back. */
	val activeFormat get() = if (category.hasFormat) format.text.trim().toString() else ""
	
	val hasChanges
		get() = title.text.toString() != original?.title.orEmpty() ||
			content.text.toString() != original?.content.orEmpty() ||
			format.text.toString() != original?.format.orEmpty() ||
			(original != null && category != original.category)
}

val Category.hasFormat get() = this == Category.Card || this == Category.Key || this == Category.Other

class Message(@param:StringRes val text: Int, val argument: Any? = null, val undo: (() -> Unit)? = null)

class VaultViewModel(
	application: Application,
	private val store: VaultStore,
	ioDispatcher: CoroutineDispatcher
) : AndroidViewModel(application) {
	@Suppress("unused") // called by the framework
	constructor(application: Application) : this(application, VaultStore(application.filesDir), Dispatchers.IO.limitedParallelism(1))
	
	enum class LoadState { Loading, Ready, Failed }
	
	// Saves run one at a time, and outlive the view model so that closing the app can't cancel them.
	private val storage = CoroutineScope(SupervisorJob() + ioDispatcher)
	private val storageDispatcher = ioDispatcher
	
	var loadState by mutableStateOf(LoadState.Loading)
		private set
	var items by mutableStateOf(emptyList<VaultItem>())
		private set
	
	var locked by mutableStateOf(AppSettings.authenticationEnabled)
		private set
	
	/** Whether the lock screen should open the system prompt by itself, which it does once per lock. */
	var promptPending = true
	var authenticating by mutableStateOf(false)
	
	var draft by mutableStateOf<Draft?>(null)
		private set
	val search = TextFieldState()
	
	/** An encrypted file that was picked for importing and still needs its password. */
	var importPending by mutableStateOf<ByteArray?>(null)
		private set
	var importPasswordWrong by mutableStateOf(false)
		private set
	
	/** True while a backup is being written or read, which takes a moment by design. */
	var working by mutableStateOf(false)
		private set
	private var preparedExport: ByteArray? = null
	private val exportReadyChannel = Channel<Unit>(Channel.CONFLATED)
	
	/** Emits when it is time to ask the user where to save the backup. */
	val exportReady = exportReadyChannel.receiveAsFlow()
	
	private val messageChannel = Channel<Message>(Channel.BUFFERED)
	val messages = messageChannel.receiveAsFlow()
	
	init {
		load()
	}
	
	fun show(message: Message) {
		messageChannel.trySend(message)
	}
	
	// region locking
	
	fun onLeave() {
		if (!AppSettings.authenticationEnabled || !AppSettings.lockOnLeave) return
		// On old Android versions the PIN prompt is a screen of its own, which also counts as leaving.
		if (locked && authenticating) return
		locked = true
		promptPending = true
	}
	
	fun unlock() {
		locked = false
	}
	
	// endregion
	
	// region items
	
	fun load() {
		loadState = LoadState.Loading
		viewModelScope.launch {
			try {
				items = withContext(storageDispatcher) { store.load() }
				loadState = LoadState.Ready
			} catch (e: Exception) {
				Log.e("Vault", "Could not open the vault", e)
				loadState = LoadState.Failed
			}
		}
	}
	
	fun startOver() {
		storage.launch { store.setAside() }
		load()
	}
	
	fun find(id: String?) = items.find { it.id == id }
	
	private fun update(newItems: List<VaultItem>) {
		// Saving over a vault that couldn't be read would destroy it.
		if (loadState != LoadState.Ready) return
		items = newItems
		storage.launch {
			try {
				store.save(newItems)
			} catch (e: Exception) {
				Log.e("Vault", "Could not save the vault", e)
				show(Message(R.string.error_save))
			}
		}
	}
	
	fun toggleFavorite(id: String) = update(items.map { if (it.id == id) it.copy(favorite = !it.favorite) else it })
	
	fun delete(id: String) {
		val item = find(id) ?: return
		update(items - item)
		show(Message(R.string.message_deleted, item.title) { if (find(id) == null) update(items + item) })
	}
	
	// endregion
	
	// region editing
	
	fun startDraft(category: Category) {
		draft = Draft(null, category)
	}
	
	fun startDraft(item: VaultItem) {
		draft = Draft(item, item.category)
	}
	
	fun discardDraft() {
		draft = null
	}
	
	fun saveDraft() {
		val draft = draft ?: return
		val now = System.currentTimeMillis()
		// Read the item again, because it may have changed since the draft was started.
		val current = draft.original?.let { find(it.id) ?: it }
		val saved = (current ?: VaultItem(title = "", content = "", createdAt = now)).copy(
			title = draft.title.text.trim().toString(),
			content = draft.content.text.toString(),
			category = draft.category,
			format = draft.activeFormat,
			updatedAt = now
		)
		update(items.filter { it.id != saved.id } + saved)
		if (current == null) search.clearText()
		this.draft = null
	}
	
	// endregion
	
	// region backups
	
	/**
	 * Encrypting takes a while, so it happens before the user picks a file. If the system closes the app
	 * in the meantime, there is no empty file that looks like a backup.
	 */
	fun prepareExport(password: CharArray) = work {
		preparedExport = withContext(Dispatchers.Default) { Backup.write(items, password) }
		exportReadyChannel.send(Unit)
	}
	
	fun export(uri: Uri?) {
		val bytes = preparedExport
		preparedExport = null
		uri ?: return
		
		work {
			try {
				bytes ?: throw IOException("The app was closed while picking a file")
				withContext(Dispatchers.IO) {
					val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException("No stream")
					stream.use { it.write(bytes) }
				}
				AppSettings.lastBackupAt = System.currentTimeMillis()
				show(Message(R.string.message_exported))
			} catch (e: Exception) {
				Log.e("Vault", "Could not export", e)
				show(Message(R.string.error_export))
			}
		}
	}
	
	fun import(uri: Uri?) {
		uri ?: return
		work {
			try {
				val bytes = withContext(Dispatchers.IO) {
					val stream = resolver.openInputStream(uri) ?: throw IOException("No stream")
					stream.use { it.readBytes() }
				}
				when {
					Backup.isEncrypted(bytes) -> {
						importPasswordWrong = false
						importPending = bytes
					}
					
					LegacyFormat.isLegacy(bytes) -> addImported(LegacyFormat.readItems(bytes.inputStream()))
					else -> show(Message(R.string.error_not_a_backup))
				}
			} catch (e: Exception) {
				Log.e("Vault", "Could not import", e)
				show(Message(R.string.error_not_a_backup))
			}
		}
	}
	
	fun finishImport(password: CharArray) {
		val bytes = importPending ?: return
		work {
			try {
				val imported = withContext(Dispatchers.Default) { Backup.read(bytes, password) }
				importPending = null
				addImported(imported)
			} catch (_: GeneralSecurityException) {
				importPasswordWrong = true
			}
		}
	}
	
	fun cancelImport() {
		importPending = null
	}
	
	private fun addImported(imported: List<VaultItem>) {
		if (loadState != LoadState.Ready) return
		val before = items
		val merged = before.mergedWith(imported)
		val added = merged.size - before.size
		if (added > 0) update(merged)
		show(Message(if (added > 0) R.string.message_imported else R.string.message_nothing_imported, added))
	}
	
	private val resolver get() = getApplication<Application>().contentResolver
	
	private fun work(block: suspend () -> Unit) {
		if (working) return
		working = true
		viewModelScope.launch {
			try {
				block()
			} finally {
				working = false
			}
		}
	}
	
	// endregion
}
