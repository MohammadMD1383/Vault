package ir.mmd.androidDev.vault.data

import androidx.core.net.toUri
import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Makes the codes for two-factor logins, as described in RFC 6238. */
class Totp private constructor(private val key: ByteArray, private val algorithm: String, private val digits: Int, private val period: Int) {
	fun code(time: Long = System.currentTimeMillis()): String {
		val hash = Mac.getInstance(algorithm).run {
			init(SecretKeySpec(key, algorithm))
			doFinal(ByteBuffer.allocate(8).putLong(time / 1000 / period).array())
		}
		val offset = hash.last().toInt() and 0xF
		val number = ByteBuffer.wrap(hash, offset, 4).getInt() and Int.MAX_VALUE
		return number.toString().padStart(10, '0').takeLast(digits)
	}
	
	/** How much of the current code's lifetime is left, from 1 to 0. */
	fun remaining(time: Long = System.currentTimeMillis()) = 1 - (time % (period * 1000L)) / (period * 1000f)
	
	companion object {
		private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
		
		/** Accepts a setup key or an `otpauth://totp` link. Returns null for anything else. */
		fun parse(text: String): Totp? {
			val trimmed = text.trim()
			if (!trimmed.startsWith("otpauth:", ignoreCase = true)) return decode(trimmed)?.let { Totp(it, "HmacSHA1", 6, 30) }
			
			val uri = trimmed.toUri()
			if (uri.isOpaque || !uri.host.equals("totp", ignoreCase = true)) return null
			val key = decode(uri.getQueryParameter("secret").orEmpty()) ?: return null
			val algorithm = when (uri.getQueryParameter("algorithm")?.uppercase()) {
				null, "SHA1" -> "HmacSHA1"
				"SHA256" -> "HmacSHA256"
				"SHA512" -> "HmacSHA512"
				else -> return null
			}
			fun number(name: String, default: Int, range: IntRange) =
				uri.getQueryParameter(name).let { if (it == null) default else it.toIntOrNull()?.takeIf(range::contains) }
			
			return Totp(
				key,
				algorithm,
				number("digits", 6, 6..8) ?: return null,
				number("period", 30, 1..3600) ?: return null
			)
		}
		
		private fun decode(secret: String): ByteArray? {
			val values = secret.uppercase().filterNot { it == ' ' || it == '-' }.trimEnd('=').map { BASE32.indexOf(it) }
			if (values.size < 16 || -1 in values) return null
			
			val result = ByteArray(values.size * 5 / 8)
			var buffer = 0
			var bits = 0
			var index = 0
			values.forEach {
				buffer = (buffer shl 5 or it) and 0xFFFF
				bits += 5
				if (bits >= 8) {
					bits -= 8
					result[index++] = (buffer shr bits).toByte()
				}
			}
			return result
		}
	}
}
