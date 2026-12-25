package ir.mmd.androidDev.vault

import android.app.Application
import android.net.Uri
import android.security.keystore.KeyPermanentlyInvalidatedException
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
import ir.mmd.androidDev.vault.data.WrongPasswordException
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
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher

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
	
	/** A vault with a password stays in [Loading] while it is locked. */
	enum class LoadState { Loading, Ready, Failed }
	
	// Saves run one at a time, and outlive the view model so that closing the app can't cancel them.
	private val storage = CoroutineScope(SupervisorJob() + ioDispatcher)
	private val storageDispatcher = ioDispatcher
	
	var loadState by mutableStateOf(LoadState.Loading)
		private set
	var items by mutableStateOf(emptyList<VaultItem>())
		private set
	
	/** Without one, the lock is only a screen in front of the vault and the phone alone can decrypt it. */
	var hasPassword by mutableStateOf(
		// If the file can't be read, loading it reports that.
		try {
			store.hasPassword
		} catch (_: IOException) {
			false
		}
	)
		private set
	var hasFingerprint by mutableStateOf(store.hasFingerprint)
		private set
	
	var locked by mutableStateOf(hasPassword || AppSettings.authenticationEnabled)
		private set
	
	/** Why the last attempt to unlock didn't work. */
	var unlockError by mutableStateOf<Int?>(null)
		private set
	private var leaves = 0
	
	/** Whether the user is being asked for a new password for the vault. */
	var choosingPassword by mutableStateOf(false)
	private val passwordSetChannel = Channel<Unit>(Channel.CONFLATED)
	
	/** Emits when the vault just got its first password. */
	val passwordSet = passwordSetChannel.receiveAsFlow()
	
	/** Whether the lock screen should open the system prompt by itself, which it does once per lock. */
	var promptPending = true
	var authenticating by mutableStateOf(false)
	
	/** Whether the prompt is there to add a fingerprint, and not to unlock. */
	var addingFingerprint = false
	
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
	
	/** What was read from a backup while the vault was locked. */
	private var importWaiting: List<VaultItem>? = null
	private var preparedExport: ByteArray? = null
	private val exportReadyChannel = Channel<Unit>(Channel.CONFLATED)
	
	/** Emits when it is time to ask the user where to save the backup. */
	val exportReady = exportReadyChannel.receiveAsFlow()
	
	private val messageChannel = Channel<Message>(Channel.BUFFERED)
	val messages = messageChannel.receiveAsFlow()
	
	init {
		// The file decides, in case the settings were lost.
		if (hasPassword) AppSettings.authenticationEnabled = true else load()
	}
	
	fun show(message: Message) {
		messageChannel.trySend(message)
	}
	
	// region locking
	
	fun onLeave() {
		if (!AppSettings.authenticationEnabled || !AppSettings.lockOnLeave) return
		// On old Android versions the PIN prompt is a screen of its own, which also counts as leaving.
		if (locked && authenticating && !hasPassword) return
		lock()
	}
	
	private fun lock() {
		leaves++
		locked = true
		promptPending = true
		unlockError = null
		choosingPassword = false
		if (!hasPassword) return
		items = emptyList()
		loadState = LoadState.Loading
		storage.launch { store.lock() }
	}
	
	/** For a lock without a password. */
	fun unlock() {
		if (!hasPassword) locked = false
	}
	
	fun unlock(password: CharArray) = unlockWith { store.unlock(password) }
	
	/** [cipher] comes from [fingerprintCipher], after the prompt succeeded. */
	fun unlock(cipher: Cipher) = unlockWith { store.unlock(cipher) }
	
	private fun unlockWith(open: () -> List<VaultItem>) = work {
		unlockError = null
		val leavesBefore = leaves
		try {
			val opened = withContext(storageDispatcher) { open() }
			// If the user left in the meantime, the vault has been locked again.
			if (leaves != leavesBefore) return@work
			items = opened
			loadState = LoadState.Ready
			locked = false
			importWaiting?.let(::addImported)
			importWaiting = null
		} catch (_: WrongPasswordException) {
			unlockError = R.string.error_wrong_vault_password
		} catch (e: Exception) {
			Log.e("Vault", "Could not unlock the vault", e)
			unlockError = R.string.load_failed_title
		}
	}
	
	/** Encrypts the vault with [password], or with a new one if it already had one. */
	fun setPassword(password: CharArray) {
		if (loadState != LoadState.Ready) return
		val isFirst = !hasPassword
		work {
			val current = items
			try {
				withContext(storageDispatcher) { store.setPassword(password, current) }
				hasPassword = true
				AppSettings.authenticationEnabled = true
				if (locked) lock() // the user left in the meantime
				else if (isFirst) passwordSetChannel.send(Unit)
				show(Message(R.string.message_password_set))
			} catch (e: Exception) {
				Log.e("Vault", "Could not set the password", e)
				show(Message(R.string.error_password_not_set))
			}
			choosingPassword = false
		}
	}
	
	fun removeLock() {
		if (!hasPassword) {
			AppSettings.authenticationEnabled = false
			return
		}
		if (loadState != LoadState.Ready) return
		work {
			val current = items
			try {
				withContext(storageDispatcher) { store.removePassword(current) }
				hasPassword = false
				hasFingerprint = false
				AppSettings.authenticationEnabled = false
				if (locked) { // the user left in the meantime
					locked = false
					load()
				}
			} catch (e: Exception) {
				Log.e("Vault", "Could not remove the password", e)
				show(Message(R.string.error_save))
			}
		}
	}
	
	/** A cipher for the system prompt to approve, or null if there is no usable fingerprint key. */
	fun fingerprintCipher(): Cipher? = try {
		if (addingFingerprint) store.fingerprintSetupCipher() else store.fingerprintUnlockCipher()
	} catch (e: Exception) {
		Log.w("Vault", "Could not use the fingerprint key", e)
		if (addingFingerprint) show(Message(R.string.error_fingerprint))
		else {
			unlockError = R.string.error_fingerprint
			if (e is KeyPermanentlyInvalidatedException || e is UnrecoverableKeyException) {
				unlockError = R.string.error_fingerprint_changed
				removeFingerprint()
			}
		}
		null
	}
	
	fun addFingerprint(cipher: Cipher) {
		viewModelScope.launch {
			try {
				withContext(storageDispatcher) { store.addFingerprint(cipher) }
				hasFingerprint = true
			} catch (e: Exception) {
				Log.e("Vault", "Could not add the fingerprint", e)
				show(Message(R.string.error_fingerprint))
			}
		}
	}
	
	fun removeFingerprint() {
		hasFingerprint = false
		storage.launch { store.removeFingerprint() }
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
		if (hasPassword) {
			hasPassword = false
			hasFingerprint = false
			AppSettings.authenticationEnabled = false
			locked = false
			unlockError = null
		}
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
		val current = items
		preparedExport = withContext(Dispatchers.Default) { Backup.write(current, password) }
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
		if (locked && hasPassword) {
			importWaiting = imported
			return
		}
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
