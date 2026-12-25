package ir.mmd.androidDev.vault.data

/**
 * Groups content for reading, such as a card number with `####-####-####-####`. `#` stands for a digit,
 * `A` for a letter and `*` for any character. Everything else is shown as it is. Only what is on the
 * screen changes: copying always gives the content itself.
 */
object ContentFormat {
	private fun Char.isPlaceholder() = this == '#' || this == 'A' || this == '*'
	
	fun isValid(format: String) = format.isEmpty() || format.any { it.isPlaceholder() }
	
	fun matches(format: String, content: String): Boolean {
		val placeholders = format.filter { it.isPlaceholder() }
		return placeholders.length == content.length && placeholders.zip(content).all { (placeholder, char) ->
			when (placeholder) {
				'#' -> char.isDigit()
				'A' -> char.isLetter()
				else -> true
			}
		}
	}
	
	/** Returns [content] unchanged if it doesn't fit the [format]. */
	fun apply(format: String, content: String): String {
		if (format.isEmpty() || !matches(format, content)) return content
		val characters = content.iterator()
		return format.map { if (it.isPlaceholder()) characters.next() else it }.joinToString("")
	}
}
