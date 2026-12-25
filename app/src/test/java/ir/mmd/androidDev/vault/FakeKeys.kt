package ir.mmd.androidDev.vault

import ir.mmd.androidDev.vault.data.VaultKeys
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** The real key store only exists on devices. */
class FakeKeys : VaultKeys {
	private var key: SecretKey? = null
	override fun find() = key
	override fun findOrCreate() = key ?: KeyGenerator.getInstance("AES").generateKey().also { key = it }
}
