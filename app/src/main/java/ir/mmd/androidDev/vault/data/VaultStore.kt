package ir.mmd.androidDev.vault.data

import android.util.AtomicFile
import java.io.File
import java.security.GeneralSecurityException

/** The vault file on this phone. It is always encrypted with a key that only this phone has. */
class VaultStore(private val directory: File, private val keys: VaultKeys = DeviceKeys) {
	private val file = File(directory, "vault.enc")
	private val legacyFile = File(directory, "ir.mmd.androidDev.vault.MainActivity.items")
	private val header = "VLT1".toByteArray()
	
	/** Throws if a vault exists but can't be read. The file is left alone in that case. */
	fun load(): List<VaultItem> {
		val stored = read()
		if (stored != null) {
			legacyFile.delete()
			return stored
		}
		
		if (!legacyFile.exists()) return emptyList()
		
		val items = LegacyFormat.readItems(legacyFile.inputStream())
		save(items)
		// Only drop the old plain text file after the encrypted one proves to be readable.
		check(read() == items)
		legacyFile.delete()
		return items
	}
	
	private fun read(): List<VaultItem>? {
		// AtomicFile also restores its own backup if the app died in the middle of a write.
		if (!file.exists() && !File(directory, "${file.name}.bak").exists()) return null
		val bytes = AtomicFile(file).readFully()
		if (bytes.size < header.size || !bytes.copyOf(header.size).contentEquals(header)) {
			throw GeneralSecurityException("Not a vault")
		}
		val key = keys.find() ?: throw GeneralSecurityException("The key is missing")
		return decodeItems(open(key, header, bytes.copyOfRange(header.size, bytes.size)))
	}
	
	fun save(items: List<VaultItem>) {
		val sealed = header + seal(keys.findOrCreate(), header, items.encode())
		val atomicFile = AtomicFile(file)
		val stream = atomicFile.startWrite()
		try {
			stream.write(sealed)
			atomicFile.finishWrite(stream)
		} catch (e: Exception) {
			atomicFile.failWrite(stream)
			throw e
		}
	}
	
	/** Moves a vault that can't be read out of the way instead of deleting it. */
	fun setAside() {
		val suffix = ".unreadable-${System.currentTimeMillis()}"
		listOf(file, legacyFile).filter { it.exists() }.forEach { it.renameTo(File(directory, it.name + suffix)) }
	}
}
