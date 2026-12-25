package ir.mmd.androidDev.vault

import ir.mmd.androidDev.vault.data.FingerprintKeys
import ir.mmd.androidDev.vault.data.VaultKeys
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The real key store only exists on devices. */
class FakeKeys : VaultKeys {
	private var key: SecretKey? = null
	override fun find() = key
	override fun findOrCreate() = key ?: KeyGenerator.getInstance("AES").generateKey().also { key = it }
}

/** Behaves as if every prompt was approved. */
class FakeFingerprintKeys : FingerprintKeys {
	private var key: SecretKey? = null
	
	override fun newEncryptCipher(): Cipher {
		key = KeyGenerator.getInstance("AES").generateKey()
		return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
	}
	
	override fun decryptCipher(iv: ByteArray): Cipher {
		val key = key ?: throw UnrecoverableKeyException()
		return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv)) }
	}
	
	override fun delete() {
		key = null
	}
}
