package ir.mmd.androidDev.vault.data

import java.io.DataInputStream
import java.io.InputStream
import java.io.InvalidClassException
import java.io.ObjectInputStream
import java.io.ObjectStreamClass
import java.io.StreamCorruptedException

/** Reads what Vault 2.7 and older wrote with Java serialization. */
object LegacyFormat {
	private val allowedClasses = setOf("java.util.LinkedHashMap", "java.util.HashMap")
	
	fun isLegacy(bytes: ByteArray) = bytes.size > 4 && bytes[0] == 0xAC.toByte() && bytes[1] == 0xED.toByte()
	
	/** Backups can come from anywhere, so nothing but a plain map of strings is ever deserialized. */
	fun readItems(input: InputStream): List<VaultItem> {
		val stream = object : ObjectInputStream(input) {
			override fun resolveClass(desc: ObjectStreamClass): Class<*> {
				if (desc.name !in allowedClasses) throw InvalidClassException(desc.name, "Not allowed in a vault")
				return super.resolveClass(desc)
			}
		}
		
		val map = stream.use { it.readObject() } as? Map<*, *> ?: throw StreamCorruptedException("Not a vault")
		return map.map { (key, content) ->
			if (key !is String || content !is String) throw StreamCorruptedException("Not a vault")
			VaultItem(title = key, content = content)
		}
	}
	
	class Settings(
		val authenticationEnabled: Boolean,
		val authenticationExpiresOnPause: Boolean,
		val closePreviewAfterCopy: Boolean,
		val theme: String?
	)
	
	/**
	 * Release builds obfuscated the settings class differently each time (`y3.b` in 2.6.0), which rules
	 * out normal deserialization. The layout is the same in all of them though: three booleans in a
	 * fixed order, then the theme, whose name was never obfuscated.
	 */
	fun readSettings(bytes: ByteArray): Settings {
		val input = DataInputStream(bytes.inputStream())
		fun expect(vararg values: Int) = values.forEach {
			if (input.readUnsignedByte() != it) throw StreamCorruptedException("Not a settings file")
		}
		
		expect(0xAC, 0xED, 0x00, 0x05, 0x73, 0x72) // stream header, new object, new class
		input.readUTF() // class name
		input.readLong() // serialVersionUID
		input.readUnsignedByte() // flags
		val booleans = (0 until input.readUnsignedShort()).count {
			val type = input.readUnsignedByte().toChar()
			input.readUTF() // field name
			if (type == 'L') {
				expect(0x74)
				input.readUTF() // field class
			}
			type == 'Z'
		}
		if (booleans != 3) throw StreamCorruptedException("Not a settings file")
		expect(0x78, 0x70) // end of annotations, no superclass
		
		val values = List(3) { input.readBoolean() }
		val rest = String(input.readBytes(), Charsets.ISO_8859_1)
		return Settings(
			values[0], values[1], values[2],
			theme = listOf("SystemDefault", "Light", "Dark").find { "\u0074\u0000${it.length.toChar()}$it" in rest }
		)
	}
}
