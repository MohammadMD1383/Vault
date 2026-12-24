package ir.mmd.androidDev.vault.data

import ir.mmd.androidDev.vault.data.Passwords.CharacterSet
import ir.mmd.androidDev.vault.data.Passwords.Strength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ToolsTest {
	private val sha1Key = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
	
	@Test
	fun `makes the codes from RFC 6238`() {
		val sha1 = Totp.parse("otpauth://totp/Test?secret=$sha1Key&digits=8")!!
		assertEquals("94287082", sha1.code(59_000))
		assertEquals("07081804", sha1.code(1_111_111_109_000))
		assertEquals("65353130", sha1.code(20_000_000_000_000))
		
		val sha256 = Totp.parse("otpauth://totp/Test?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZA====&algorithm=SHA256&digits=8")!!
		assertEquals("46119246", sha256.code(59_000))
	}
	
	@Test
	fun `accepts setup keys the way websites show them`() {
		assertEquals("287082", Totp.parse("gezd gnbv gy3t qojq-GEZD GNBV GY3T QOJQ ")!!.code(59_000))
		listOf("", "hello world", "123456", "otpauth://hotp/Test?secret=$sha1Key", "otpauth://totp/Test", "otpauth:x", "otpauth://totp/T?secret=$sha1Key&digits=99")
			.forEach { assertNull(it, Totp.parse(it)) }
	}
	
	@Test
	fun `copies the code of an authenticator, not its key`() {
		val item = VaultItem(title = "GitHub", content = sha1Key, category = Category.Authenticator)
		assertTrue(item.contentToCopy().matches(Regex("\\d{6}")))
		assertEquals(sha1Key, item.copy(category = Category.Other).contentToCopy())
	}
	
	@Test
	fun `formats only what fits`() {
		val card = "####-####-####-####"
		assertEquals("6037-9912-3456-7890", ContentFormat.apply(card, "6037991234567890"))
		assertEquals("6037", ContentFormat.apply(card, "6037"))
		assertEquals("AB 12?", ContentFormat.apply("AA ##*", "AB12?"))
		assertFalse(ContentFormat.matches("AA##", "12AB"))
		assertFalse(ContentFormat.isValid("---"))
	}
	
	@Test
	fun `generates passwords with every chosen kind of character`() {
		repeat(200) {
			val password = Passwords.generate(8, CharacterSet.entries.toSet())
			assertEquals(8, password.length)
			CharacterSet.entries.forEach { set -> assertNotNull(password.find { it in set.characters }) }
		}
		assertTrue(Passwords.generate(30, setOf(CharacterSet.Digits)).all { it in CharacterSet.Digits.characters })
	}
	
	@Test
	fun `rates passwords`() {
		listOf("", "password", "12345678901234567890", "aaaaaaaaaaaaaaaaaaaaaaaa").forEach { assertEquals(it, Strength.Weak, Passwords.strength(it)) }
		assertEquals(Strength.Strong, Passwords.strength("k9#Vt!mQ2x-Lp7Zw"))
	}
}
