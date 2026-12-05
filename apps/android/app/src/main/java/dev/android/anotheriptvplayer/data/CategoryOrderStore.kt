package dev.android.anotheriptvplayer.data

import android.content.Context
import dev.android.anotheriptvplayer.data.local.CategoryEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

/**
 * The user's preferred category order, saved per playlist as a list of
 * category *names*.
 *
 * Names (not server ids) are stored so the order is applied on top of
 * whatever a channel refresh brings back: the list is re-sorted at display
 * time, never rewritten by a sync. The cost is that a category the provider
 * renames no longer matches its saved name; it falls to the end of the list
 * and the sort screen shows the old name as "not found" so it can be fixed
 * by hand.
 */
class CategoryOrderStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val flows = HashMap<String, MutableStateFlow<List<String>>>()

    fun order(playlistId: String, type: String = TYPE_LIVE): StateFlow<List<String>> =
        flowFor(key(playlistId, type))

    fun setOrder(playlistId: String, names: List<String>, type: String = TYPE_LIVE) {
        val key = key(playlistId, type)
        prefs.edit().putString(key, JSONArray(names).toString()).apply()
        flowFor(key).value = names
    }

    fun clear(playlistId: String, type: String = TYPE_LIVE) {
        val key = key(playlistId, type)
        prefs.edit().remove(key).apply()
        flowFor(key).value = emptyList()
    }

    @Synchronized
    private fun flowFor(key: String): MutableStateFlow<List<String>> =
        flows.getOrPut(key) { MutableStateFlow(load(key)) }

    private fun load(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { array.getString(it) }
        }.getOrDefault(emptyList())
    }

    private fun key(playlistId: String, type: String) = "$type:$playlistId"

    companion object {
        private const val PREFS_NAME = "categoryOrder"
        const val TYPE_LIVE = "live"
    }
}

/** Names match ignoring case and surrounding spaces. */
fun String.sameCategoryName(other: String): Boolean =
    trim().equals(other.trim(), ignoreCase = true)

/**
 * Puts categories whose name is in [order] first, in that order; everything
 * else keeps its original order after them.
 */
fun List<CategoryEntity>.applyOrder(order: List<String>): List<CategoryEntity> {
    if (order.isEmpty()) return this
    fun rankOf(category: CategoryEntity): Int =
        order.indexOfFirst { it.sameCategoryName(category.name) }
    val (ranked, rest) = partition { rankOf(it) >= 0 }
    return ranked.sortedBy { rankOf(it) } + rest
}
