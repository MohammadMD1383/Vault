package ir.mmd.androidDev.vault.data

import java.security.SecureRandom
import kotlin.math.log2

object Passwords {
	enum class CharacterSet(val characters: String) {
		// Without the ones that are easy to mix up when reading: I, O, l, 0 and 1.
		Lowercase("abcdefghijkmnopqrstuvwxyz"),
		Uppercase("ABCDEFGHJKLMNPQRSTUVWXYZ"),
		Digits("23456789"),
		Symbols("!@#$%^&*-_=+?")
	}
	
	val LENGTHS = 8..48
	private val random = SecureRandom()
	
	/** Always contains at least one character of each of the [sets]. */
	fun generate(length: Int, sets: Set<CharacterSet>): String {
		require(sets.isNotEmpty() && length >= sets.size)
		fun String.pick() = this[random.nextInt(this.length)]
		
		val all = sets.joinToString("") { it.characters }
		val result = sets.map { it.characters.pick() } + List(length - sets.size) { all.pick() }
		return result.shuffled(random).joinToString("")
	}
	
	enum class Strength { Weak, Fair, Good, Strong }
	
	/** A rough guess that can't recognize words, so it only ever says how hard brute force would be. */
	fun strength(password: String): Strength {
		var pool = 0
		if (password.any { it in 'a'..'z' }) pool += 26
		if (password.any { it in 'A'..'Z' }) pool += 26
		if (password.any { it in '0'..'9' }) pool += 10
		if (password.any { it !in 'a'..'z' && it !in 'A'..'Z' && it !in '0'..'9' }) pool += 32
		
		// Characters that repeat or continue the previous one, as in "aaaa" or "1234", add next to nothing.
		val length = password.indices.count { it == 0 || password[it] - password[it - 1] !in -1..1 }
		val bits = if (pool == 0) 0.0 else length * log2(pool.toDouble())
		return when {
			bits < 40 -> Strength.Weak
			bits < 60 -> Strength.Fair
			bits < 80 -> Strength.Good
			else -> Strength.Strong
		}
	}
}
