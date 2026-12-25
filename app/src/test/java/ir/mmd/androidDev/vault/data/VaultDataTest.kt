package ir.mmd.androidDev.vault.data

import ir.mmd.androidDev.vault.FakeFingerprintKeys
import ir.mmd.androidDev.vault.FakeKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InvalidClassException
import java.io.ObjectOutputStream
import java.security.GeneralSecurityException

@RunWith(RobolectricTestRunner::class)
class VaultDataTest {
	@get:Rule
	val folder = TemporaryFolder()
	
	private val keys = FakeKeys()
	private val fingerprintKeys = FakeFingerprintKeys()
	private val password get() = "correct horse".toCharArray()
	private lateinit var store: VaultStore
	private val vaultFile get() = File(folder.root, "vault.enc")
	private val legacyFile get() = File(folder.root, "ir.mmd.androidDev.vault.MainActivity.items")
	private val items = listOf(
		VaultItem(title = "Mail", content = "s3cret-value", category = Category.Login, favorite = true, createdAt = 1, updatedAt = 2),
		VaultItem(title = "یادداشت", content = "خط یک\nline 2", category = Category.Note)
	)
	
	private fun resource(name: String) = javaClass.getResourceAsStream("/$name")!!.readBytes()
	
	/** Like opening the app again: the same files and keys, but nothing in memory. */
	private fun newStore() = VaultStore(folder.root, keys, fingerprintKeys, iterations = 1000)
	
	@Before
	fun setUp() {
		store = newStore()
	}
	
	@Test
	fun `saves items encrypted and loads them back`() {
		store.save(items)
		assertEquals(items, store.load())
		assertFalse("s3cret-value" in String(vaultFile.readBytes(), Charsets.ISO_8859_1))
	}
	
	@Test
	fun `a new vault is empty`() = assertEquals(emptyList<VaultItem>(), store.load())
	
	@Test
	fun `moves a 2_6_0 vault into the encrypted file`() {
		legacyFile.writeBytes(resource("items-2.6.0.bin"))
		val migrated = store.load()
		assertEquals(listOf("Bank" to "1234567890123456", "ایمیل" to "پسورد ۱۲۳\nline 2"), migrated.map { it.title to it.content })
		assertFalse(legacyFile.exists())
		assertEquals(migrated, store.load())
	}
	
	@Test
	fun `never touches a file it cannot read`() {
		store.save(items)
		val bytes = vaultFile.readBytes()
		assertThrows(GeneralSecurityException::class.java) { VaultStore(folder.root, FakeKeys()).load() }
		
		vaultFile.writeBytes(bytes.also { it[it.size - 1]++ })
		assertThrows(GeneralSecurityException::class.java) { store.load() }
		assertTrue(vaultFile.readBytes().contentEquals(bytes))
		
		store.setAside()
		assertEquals(emptyList<VaultItem>(), store.load())
		assertTrue(folder.root.listFiles()!!.any { it.readBytes().contentEquals(bytes) })
	}
	
	@Test
	fun `keeps a damaged old vault`() {
		legacyFile.writeBytes(resource("items-2.6.0.bin").copyOf(60))
		assertThrows(Exception::class.java) { store.load() }
		assertTrue(legacyFile.exists())
	}
	
	@Test
	fun `backup opens with its password only`() {
		val backup = Backup.write(items, "correct horse".toCharArray(), iterations = 1000)
		assertTrue(Backup.isEncrypted(backup))
		assertEquals(items, Backup.read(backup, "correct horse".toCharArray()))
		assertThrows(GeneralSecurityException::class.java) { Backup.read(backup, "wrong".toCharArray()) }
		assertThrows(GeneralSecurityException::class.java) { Backup.read(backup.copyOf(20), "correct horse".toCharArray()) }
	}
	
	@Test
	fun `refuses to deserialize anything but a map of strings`() {
		fun serialize(value: Any) = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(value) }.toByteArray()
		assertThrows(InvalidClassException::class.java) { LegacyFormat.readItems(serialize(java.util.Date()).inputStream()) }
		assertThrows(Exception::class.java) { LegacyFormat.readItems(serialize(hashMapOf("a" to 1)).inputStream()) }
	}
	
	@Test
	fun `reads the obfuscated settings of 2_6_0`() {
		val settings = LegacyFormat.readSettings(resource("settings-2.6.0.bin"))
		assertTrue(settings.authenticationEnabled)
		assertFalse(settings.authenticationExpiresOnPause)
		assertTrue(settings.closePreviewAfterCopy)
		assertEquals("Dark", settings.theme)
		assertThrows(Exception::class.java) { LegacyFormat.readSettings(byteArrayOf(1, 2, 3)) }
	}
	
	@Test
	fun `importing keeps both versions of a conflicting item and skips duplicates`() {
		val current = listOf(VaultItem(title = "Mail", content = "new"))
		val imported = listOf(VaultItem(title = "Mail", content = "old"), VaultItem(title = "Mail", content = "new"), VaultItem(title = "Wifi", content = "x"))
		val merged = current.mergedWith(imported)
		assertEquals(listOf("Mail" to "new", "Mail (2)" to "old", "Wifi" to "x"), merged.map { it.title to it.content })
		assertEquals(merged, merged.mergedWith(imported))
	}
	
	@Test
	fun `a password encrypts an existing vault`() {
		store.save(items)
		assertFalse(store.hasPassword)
		store.setPassword(password, items)
		store.save(items + items[0].copy(id = "new"))
		
		store = newStore()
		assertTrue(store.hasPassword)
		assertThrows(GeneralSecurityException::class.java) { store.load() }
		assertThrows(WrongPasswordException::class.java) { store.unlock("wrong".toCharArray()) }
		assertEquals(3, store.unlock(password).size)
		assertFalse("s3cret-value" in String(vaultFile.readBytes(), Charsets.ISO_8859_1))
	}
	
	@Test
	fun `a locked vault cannot be overwritten`() {
		store.setPassword(password, items)
		store.lock()
		val bytes = vaultFile.readBytes()
		assertThrows(GeneralSecurityException::class.java) { store.save(emptyList()) }
		assertThrows(GeneralSecurityException::class.java) { store.setPassword("another".toCharArray(), emptyList()) }
		assertThrows(GeneralSecurityException::class.java) { store.removePassword(emptyList()) }
		assertTrue(vaultFile.readBytes().contentEquals(bytes))
		assertEquals(items, store.unlock(password))
	}
	
	@Test
	fun `the password alone does not open the vault on another phone`() {
		store.setPassword(password, items)
		val elsewhere = VaultStore(folder.root, FakeKeys().apply { findOrCreate() }, FakeFingerprintKeys())
		val error = assertThrows(GeneralSecurityException::class.java) { elsewhere.unlock(password) }
		assertFalse(error is WrongPasswordException)
	}
	
	@Test
	fun `a fingerprint opens the vault and survives a new password`() {
		store.setPassword(password, items)
		store.addFingerprint(store.fingerprintSetupCipher())
		store.setPassword("another one".toCharArray(), items)
		
		store = newStore()
		assertTrue(store.hasFingerprint)
		assertEquals(items, store.unlock(store.fingerprintUnlockCipher()))
		store.save(items.take(1))
		assertThrows(WrongPasswordException::class.java) { newStore().unlock(password) }
		assertEquals(items.take(1), newStore().unlock("another one".toCharArray()))
	}
	
	@Test
	fun `removing the password also removes the fingerprint`() {
		store.setPassword(password, items)
		store.addFingerprint(store.fingerprintSetupCipher())
		store.removePassword(items)
		
		store = newStore()
		assertFalse(store.hasPassword)
		assertFalse(store.hasFingerprint)
		assertEquals(items, store.load())
	}
}
