package ir.mmd.androidDev.vault.data

import android.util.AtomicFile
import java.io.File
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

class WrongPasswordException : GeneralSecurityException()

/**
 * The vault file on this phone, which is always encrypted. There are two forms of it:
 *
 * - Without a password, the items are sealed with a key that only this phone has.
 * - With a password, the items are sealed with a random key. That key is in the file too, but sealed with
 *   the password first and then with the phone's key, so opening it takes both. A second copy of it,
 *   in a file of its own, can be opened with a fingerprint.
 *
 * Not safe for use from several threads at once.
 */
class VaultStore(
	private val directory: File,
	private val keys: VaultKeys = DeviceKeys,
	private val fingerprintKeys: FingerprintKeys = DeviceFingerprintKeys,
	private val iterations: Int = PASSWORD_ITERATIONS
) {
	/** What it takes to save a vault that has a password. [preamble] is everything in the file before the items. */
	private class Session(val preamble: ByteArray, val key: SecretKey)
	
	private val file = File(directory, "vault.enc")
	private val fingerprintFile = File(directory, "vault.fingerprint")
	private val legacyFile = File(directory, "ir.mmd.androidDev.vault.MainActivity.items")
	private var session: Session? = null
	
	// AtomicFile also restores its own backup if the app died in the middle of a write.
	private val exists get() = file.exists() || File(directory, "${file.name}.bak").exists()
	
	val hasPassword: Boolean
		get() = exists && ByteArray(MAGIC_SIZE).let { magic ->
			AtomicFile(file).openRead().use { it.read(magic) }
			magic.contentEquals(PASSWORD_MAGIC)
		}
	
	val hasFingerprint get() = fingerprintFile.exists()
	
	// region without a password
	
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
		if (!exists) return null
		val bytes = AtomicFile(file).readFully()
		if (!bytes.startsWith(DEVICE_MAGIC)) throw GeneralSecurityException("Not a vault, or it has a password")
		return decodeItems(open(deviceKey(), DEVICE_MAGIC, bytes.copyOfRange(MAGIC_SIZE, bytes.size)))
	}
	
	private fun deviceKey() = keys.find() ?: throw GeneralSecurityException("The key is missing")
	
	// endregion
	
	// region with a password
	
	/** @throws WrongPasswordException if only the password is the problem */
	fun unlock(password: CharArray): List<VaultItem> = openWith { header, slot ->
		val buffer = ByteBuffer.wrap(header, MAGIC_SIZE, header.size - MAGIC_SIZE)
		val iterations = buffer.getInt()
		val salt = ByteArray(SALT_SIZE).also { buffer.get(it) }
		if (iterations !in 1..MAX_ITERATIONS) throw GeneralSecurityException("Damaged vault")
		
		val sealedByPassword = open(deviceKey(), header, slot)
		try {
			open(deriveKey(password, salt, iterations), header, sealedByPassword)
		} catch (_: AEADBadTagException) {
			throw WrongPasswordException()
		}
	}
	
	/** [cipher] has to come from [fingerprintUnlockCipher] and be approved by the user's fingerprint. */
	fun unlock(cipher: Cipher): List<VaultItem> = openWith { _, _ ->
		val sealed = fingerprintFile.readBytes()
		cipher.doFinal(sealed, IV_SIZE, sealed.size - IV_SIZE)
	}
	
	private fun openWith(findKey: (header: ByteArray, slot: ByteArray) -> ByteArray): List<VaultItem> {
		val bytes = AtomicFile(file).readFully()
		if (!bytes.startsWith(PASSWORD_MAGIC) || bytes.size < PREAMBLE_SIZE) throw GeneralSecurityException("Not a vault with a password")
		val preamble = bytes.copyOf(PREAMBLE_SIZE)
		val key = SecretKeySpec(findKey(preamble.copyOf(HEADER_SIZE), preamble.copyOfRange(HEADER_SIZE, PREAMBLE_SIZE)), "AES")
		val items = decodeItems(open(key, preamble, bytes.copyOfRange(PREAMBLE_SIZE, bytes.size)))
		session = Session(preamble, key)
		return items
	}
	
	/** Forgets the key, so that the vault can't be read or saved until it is unlocked again. */
	fun lock() {
		session = null
	}
	
	/** Adds a password to the vault, or replaces the current one. A fingerprint keeps working. */
	fun setPassword(password: CharArray, items: List<VaultItem>) {
		if (session == null && hasPassword) throw GeneralSecurityException("The vault is locked")
		val key = session?.key ?: SecretKeySpec(randomBytes(KEY_SIZE), "AES")
		val header = ByteBuffer.allocate(HEADER_SIZE).put(PASSWORD_MAGIC).putInt(iterations).put(randomBytes(SALT_SIZE)).array()
		val salt = header.copyOfRange(HEADER_SIZE - SALT_SIZE, HEADER_SIZE)
		val slot = seal(keys.findOrCreate(), header, seal(deriveKey(password, salt, iterations), header, key.encoded))
		val new = Session(header + slot, key)
		check(new.preamble.size == PREAMBLE_SIZE)
		
		write(new.seal(items))
		session = new
	}
	
	/** Goes back to a vault that only needs this phone. */
	fun removePassword(items: List<VaultItem>) {
		if (session == null && hasPassword) throw GeneralSecurityException("The vault is locked")
		write(sealForDevice(items))
		session = null
		removeFingerprint()
	}
	
	private fun Session.seal(items: List<VaultItem>) = preamble + seal(key, preamble, items.encode())
	
	// endregion
	
	// region fingerprint
	
	fun fingerprintSetupCipher() = fingerprintKeys.newEncryptCipher()
	
	fun fingerprintUnlockCipher() = fingerprintKeys.decryptCipher(fingerprintFile.readBytes().copyOf(IV_SIZE))
	
	/** [cipher] has to come from [fingerprintSetupCipher] and be approved by the user's fingerprint. */
	fun addFingerprint(cipher: Cipher) {
		val key = session?.key ?: throw GeneralSecurityException("The vault is locked")
		write(cipher.iv + cipher.doFinal(key.encoded), fingerprintFile)
	}
	
	fun removeFingerprint() {
		fingerprintFile.delete()
		fingerprintKeys.delete()
	}
	
	// endregion
	
	fun save(items: List<VaultItem>) {
		val session = session
		// Never swap a vault that has a password for one that doesn't.
		if (session == null && hasPassword) throw GeneralSecurityException("The vault is locked")
		write(session?.seal(items) ?: sealForDevice(items))
	}
	
	private fun sealForDevice(items: List<VaultItem>) = DEVICE_MAGIC + seal(keys.findOrCreate(), DEVICE_MAGIC, items.encode())
	
	private fun write(bytes: ByteArray, to: File = file) {
		val atomicFile = AtomicFile(to)
		val stream = atomicFile.startWrite()
		try {
			stream.write(bytes)
			atomicFile.finishWrite(stream)
		} catch (e: Exception) {
			atomicFile.failWrite(stream)
			throw e
		}
	}
	
	/** Moves a vault that can't be read out of the way instead of deleting it. */
	fun setAside() {
		val suffix = ".unreadable-${System.currentTimeMillis()}"
		session = null
		listOf(file, legacyFile).filter { it.exists() }.forEach { it.renameTo(File(directory, it.name + suffix)) }
		if (hasFingerprint) removeFingerprint()
	}
	
	private companion object {
		const val MAGIC_SIZE = 4
		val DEVICE_MAGIC = "VLT1".toByteArray()
		val PASSWORD_MAGIC = "VLT2".toByteArray()
		
		const val MAX_ITERATIONS = 5_000_000
		const val KEY_SIZE = 32
		const val SEAL_OVERHEAD = IV_SIZE + 16
		const val HEADER_SIZE = MAGIC_SIZE + 4 + SALT_SIZE
		const val PREAMBLE_SIZE = HEADER_SIZE + KEY_SIZE + 2 * SEAL_OVERHEAD
		
		fun ByteArray.startsWith(magic: ByteArray) = size >= magic.size && copyOf(magic.size).contentEquals(magic)
	}
}
