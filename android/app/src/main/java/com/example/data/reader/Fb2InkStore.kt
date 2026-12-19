package com.example.data.reader

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Coordinates are fractions of a stable FB2 text fragment, not screen pixels. */
/** Notes remain on this Android device, private to each edition of an FB2 book. */
class Fb2InkStore(context: Context) {
    private val directory = File(context.applicationContext.filesDir, "fb2_ink").apply { mkdirs() }
    private fun file(bookId: String): File = File(directory,
        bookId.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".json")

    companion object {
        fun fingerprint(text: String): String = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun read(bookId: String, fingerprint: String): Map<Int, List<InkStroke>> {
        val file = file(bookId)
        if (!file.isFile || file.length() !in 1..5_000_000L) return emptyMap()
        return runCatching {
            val json = JSONObject(AtomicFile(file).openRead().bufferedReader().use { it.readText() })
            if (json.optInt("version") != 1 || json.optString("fingerprint") != fingerprint) return emptyMap()
            val result = mutableMapOf<Int, List<InkStroke>>()
            val pages = json.getJSONArray("pages")
            for (p in 0 until pages.length().coerceAtMost(4000)) {
                val item = pages.optJSONObject(p) ?: continue
                val index = item.optInt("index", -1)
                if (index < 0) continue
                val strokes = item.optJSONArray("strokes") ?: continue
                val parsed = ArrayList<InkStroke>()
                for (s in 0 until strokes.length().coerceAtMost(800)) {
                    val entry = strokes.optJSONObject(s) ?: continue
                    val pts = entry.optJSONArray("points") ?: continue
                    val points = ArrayList<InkPoint>()
                    for (n in 0 until pts.length().coerceAtMost(5000)) {
                        val pair = pts.optJSONArray(n) ?: continue
                        val x = pair.optDouble(0, -1.0).toFloat()
                        val y = pair.optDouble(1, -1.0).toFloat()
                        if (x.isFinite() && y.isFinite() && x in 0f..1f && y in 0f..1f) points.add(InkPoint(x, y))
                    }
                    if (points.isNotEmpty()) parsed.add(InkStroke(entry.optInt("color"),
                        entry.optDouble("width", 0.006).toFloat().coerceIn(0.001f, 0.05f), points))
                }
                if (parsed.isNotEmpty()) result[index] = parsed
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun write(bookId: String, fingerprint: String, data: Map<Int, List<InkStroke>>) {
        val root = JSONObject().put("version", 1).put("fingerprint", fingerprint)
        val pages = JSONArray()
        data.toSortedMap().forEach { (pageIndex, strokes) ->
            if (pageIndex < 0 || strokes.isEmpty()) return@forEach
            val entries = JSONArray()
            strokes.take(800).forEach { stroke ->
                val positions = JSONArray()
                stroke.points.take(5000).forEach { point ->
                    positions.put(JSONArray().put(point.x.coerceIn(0f,1f).toDouble())
                        .put(point.y.coerceIn(0f,1f).toDouble()))
                }
                entries.put(JSONObject().put("color", stroke.color)
                    .put("width", stroke.width.coerceIn(0.001f, 0.05f).toDouble()).put("points", positions))
            }
            pages.put(JSONObject().put("index", pageIndex).put("strokes", entries))
        }
        root.put("pages", pages)
        val bytes = root.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= 5_000_000) { "Too many ink annotations" }
        val atomic = AtomicFile(file(bookId))
        val output = atomic.startWrite()
        try { output.write(bytes); atomic.finishWrite(output) }
        catch (e: Exception) { atomic.failWrite(output); throw e }
    }
}
