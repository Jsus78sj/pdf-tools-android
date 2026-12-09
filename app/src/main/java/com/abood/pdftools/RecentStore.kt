package com.abood.pdftools

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class RecentItem(val uri: String, val name: String, val fav: Boolean, val time: Long, val lastPage: Int, val bookmarks: List<Int>)

object RecentStore {
    private const val KEY = "recent_files"
    private fun prefs(c: Context) = c.getSharedPreferences("pdf_tools_prefs", Context.MODE_PRIVATE)

    fun list(c: Context): MutableList<RecentItem> {
        val out = ArrayList<RecentItem>()
        try {
            val a = JSONArray(prefs(c).getString(KEY, "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val bm = ArrayList<Int>()
                val ba = o.optJSONArray("bm")
                if (ba != null) for (j in 0 until ba.length()) bm.add(ba.getInt(j))
                out.add(RecentItem(o.getString("u"), o.optString("n", "file.pdf"), o.optBoolean("f"), o.optLong("t"), o.optInt("p"), bm))
            }
        } catch (_: Exception) { }
        return out
    }

    private fun save(c: Context, l: List<RecentItem>) {
        val a = JSONArray()
        for (r in l) a.put(JSONObject().put("u", r.uri).put("n", r.name).put("f", r.fav).put("t", r.time).put("p", r.lastPage).put("bm", JSONArray(r.bookmarks)))
        prefs(c).edit().putString(KEY, a.toString()).apply()
    }

    private fun update(c: Context, uri: Uri, name: String?, f: (RecentItem) -> RecentItem) {
        val l = list(c)
        val i = l.indexOfFirst { it.uri == uri.toString() }
        val cur = if (i >= 0) l.removeAt(i) else RecentItem(uri.toString(), name ?: "file.pdf", false, 0, 0, emptyList())
        l.add(0, f(cur))
        // keep favorites always, plus the 30 newest others
        val favs = l.filter { it.fav }
        val rest = l.filter { !it.fav }.take(30)
        save(c, (favs + rest).sortedByDescending { it.time })
    }

    fun touch(c: Context, uri: Uri, name: String) = update(c, uri, name) { it.copy(name = name, time = System.currentTimeMillis()) }
    fun setPage(c: Context, uri: Uri, page: Int) = update(c, uri, null) { it.copy(lastPage = page) }
    fun toggleFav(c: Context, uri: Uri): Boolean { var r = false; update(c, uri, null) { r = !it.fav; it.copy(fav = r) }; return r }
    fun toggleBookmark(c: Context, uri: Uri, page: Int): Boolean {
        var added = false
        update(c, uri, null) { val b = it.bookmarks.toMutableList(); if (b.contains(page)) b.remove(page) else { b.add(page); added = true }; it.copy(bookmarks = b.sorted()) }
        return added
    }
    fun get(c: Context, uri: Uri): RecentItem? = list(c).firstOrNull { it.uri == uri.toString() }
    fun remove(c: Context, uri: String) { save(c, list(c).filter { it.uri != uri }) }
}
