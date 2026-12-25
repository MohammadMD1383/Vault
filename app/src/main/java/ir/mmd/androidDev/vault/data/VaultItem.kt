package ir.mmd.androidDev.vault.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class Category {
	Login, Authenticator, Card, Note, Key, Other;
	
	companion object {
		/** Unknown names come from newer versions of the app, so they must not break loading. */
		fun of(name: String) = entries.find { it.name == name } ?: Other
	}
}

/**
 * @property format how to show the content, see [ContentFormat], or empty to show it as it is
 * @property createdAt epoch millis, or 0 for items saved before Vault kept dates
 * @property updatedAt epoch millis, or 0 for items saved before Vault kept dates
 */
data class VaultItem(
	val id: String = UUID.randomUUID().toString(),
	val title: String,
	val content: String,
	val category: Category = Category.Other,
	val favorite: Boolean = false,
	val format: String = "",
	val createdAt: Long = 0,
	val updatedAt: Long = 0
) {
	/** What the user needs to have on the clipboard. For an authenticator, that is the current code. */
	fun contentToCopy() = if (category == Category.Authenticator) Totp.parse(content)?.code() ?: content else content
	
	fun toJson(): JSONObject = JSONObject()
		.put("id", id)
		.put("title", title)
		.put("content", content)
		.put("category", category.name)
		.put("favorite", favorite)
		.put("format", format)
		.put("createdAt", createdAt)
		.put("updatedAt", updatedAt)
	
	companion object {
		fun fromJson(json: JSONObject) = VaultItem(
			id = json.getString("id"),
			title = json.getString("title"),
			content = json.getString("content"),
			category = Category.of(json.optString("category")),
			favorite = json.optBoolean("favorite"),
			format = json.optString("format"),
			createdAt = json.optLong("createdAt"),
			updatedAt = json.optLong("updatedAt")
		)
	}
}

fun List<VaultItem>.encode(): ByteArray = JSONObject()
	.put("version", 1)
	.put("items", JSONArray(map { it.toJson() }))
	.toString()
	.toByteArray()

fun decodeItems(bytes: ByteArray): List<VaultItem> {
	val array = JSONObject(String(bytes)).getJSONArray("items")
	return List(array.length()) { VaultItem.fromJson(array.getJSONObject(it)) }
}

/**
 * Adds [imported] without ever losing something that is already here. Exact duplicates are skipped,
 * and an item whose title is taken by different content is kept next to it under a numbered title.
 */
fun List<VaultItem>.mergedWith(imported: List<VaultItem>): List<VaultItem> {
	val result = toMutableList()
	val contentsByTitle = groupBy({ it.title }, { it.content }).mapValuesTo(HashMap()) { it.value.toMutableSet() }
	val ids = mapTo(HashSet()) { it.id }
	
	imported.forEach { item ->
		if (item.content in contentsByTitle[item.title].orEmpty()) return@forEach
		
		val title = generateSequence(1) { it + 1 }
			.map { if (it == 1) item.title else "${item.title} ($it)" }
			.first { it !in contentsByTitle || item.content in contentsByTitle.getValue(it) }
		if (title in contentsByTitle) return@forEach
		
		contentsByTitle[title] = mutableSetOf(item.content)
		result += item.copy(id = if (ids.add(item.id)) item.id else UUID.randomUUID().toString(), title = title)
	}
	
	return result
}
