package ir.mmd.androidDev.vault.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val IV_SIZE = 12
private const val TAG_BITS = 128

/** Seals [plain] as `iv + ciphertext`. [header] is authenticated too, but not included in the result. */
internal fun seal(key: SecretKey, header: ByteArray, plain: ByteArray): ByteArray {
	val cipher = Cipher.getInstance(TRANSFORMATION)
	cipher.init(Cipher.ENCRYPT_MODE, key)
	cipher.updateAAD(header)
	return cipher.iv + cipher.doFinal(plain)
}

internal fun open(key: SecretKey, header: ByteArray, sealed: ByteArray): ByteArray {
	if (sealed.size < IV_SIZE) throw GeneralSecurityException("Truncated data")
	val cipher = Cipher.getInstance(TRANSFORMATION)
	cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, 0, IV_SIZE))
	cipher.updateAAD(header)
	return cipher.doFinal(sealed, IV_SIZE, sealed.size - IV_SIZE)
}

interface VaultKeys {
	/** The key that the vault file was sealed with, or null if this device doesn't have one. */
	fun find(): SecretKey?
	fun findOrCreate(): SecretKey
}

/** Keeps the key in the device's secure hardware, so it can never leave this phone. */
object DeviceKeys : VaultKeys {
	private const val PROVIDER = "AndroidKeyStore"
	private const val ALIAS = "vault_items"
	
	override fun find(): SecretKey? = KeyStore.getInstance(PROVIDER)
		.apply { load(null) }
		.getKey(ALIAS, null) as SecretKey?
	
	override fun findOrCreate(): SecretKey = find() ?: KeyGenerator
		.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
		.apply {
			init(
				KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
					.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
					.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
					.setKeySize(256)
					.build()
			)
		}
		.generateKey()
}

/** Reads and writes backup files, which are sealed with a password so that they open on any phone. */
object Backup {
	const val MIN_PASSWORD_LENGTH = 8
	
	private val MAGIC = "VLTB".toByteArray()
	private const val VERSION: Byte = 1
	private const val SALT_SIZE = 16
	private const val HEADER_SIZE = 4 + 1 + 4 + SALT_SIZE
	private const val ITERATIONS = 600_000
	private const val MAX_ITERATIONS = 5_000_000
	
	fun isEncrypted(bytes: ByteArray) = bytes.size >= MAGIC.size && bytes.copyOf(MAGIC.size).contentEquals(MAGIC)
	
	fun write(items: List<VaultItem>, password: CharArray, iterations: Int = ITERATIONS): ByteArray {
		val salt = ByteArray(SALT_SIZE).also(SecureRandom()::nextBytes)
		val header = ByteBuffer.allocate(HEADER_SIZE).put(MAGIC).put(VERSION).putInt(iterations).put(salt).array()
		return header + seal(deriveKey(password, salt, iterations), header, items.encode())
	}
	
	/** @throws GeneralSecurityException if the password is wrong or the file is damaged */
	fun read(bytes: ByteArray, password: CharArray): List<VaultItem> {
		if (!isEncrypted(bytes) || bytes.size < HEADER_SIZE) throw GeneralSecurityException("Not a Vault backup")
		val header = bytes.copyOf(HEADER_SIZE)
		val buffer = ByteBuffer.wrap(header, MAGIC.size, HEADER_SIZE - MAGIC.size)
		val version = buffer.get()
		val iterations = buffer.getInt()
		val salt = ByteArray(SALT_SIZE).also { buffer.get(it) }
		if (version != VERSION || iterations !in 1..MAX_ITERATIONS) throw GeneralSecurityException("Unsupported backup")
		return decodeItems(open(deriveKey(password, salt, iterations), header, bytes.copyOfRange(HEADER_SIZE, bytes.size)))
	}
	
	private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
		val spec = PBEKeySpec(password, salt, iterations, 256)
		try {
			return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
		} finally {
			spec.clearPassword()
		}
	}
}
