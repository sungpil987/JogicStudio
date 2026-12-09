package com.jogic.studio

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal enum class Series(val category: String, val accent: Color, val initialTracks: Int) {
    PICKS("음악 추천", Color(0xFFD4FF4A), 1),
    DECODED("가사 분석", Color(0xFFF3A991), 1),
    ARCHIVE("앨범 소개", Color(0xFF9CB9F2), 1),
    VS("음악 대결", Color(0xFFFF6671), 2)
}

internal data class Track(
    val title: String = "",
    val artist: String = "",
    val cover: String = "",
    val detail: String = ""
) {
    fun toJson() = JSONObject()
        .put("title", title).put("artist", artist).put("cover", cover).put("detail", detail)

    companion object {
        fun fromJson(json: JSONObject) = Track(
            json.optString("title"), json.optString("artist"),
            json.optString("cover"), json.optString("detail")
        )
    }
}

internal data class Project(
    val id: String = UUID.randomUUID().toString(),
    val series: Series,
    val title: String = "",
    val episode: String = "",
    val english: String = "",
    val korean: String = "",
    val commentary: String = "",
    val closing: String = "",
    val archived: Boolean = false,
    val tracks: List<Track> = List(series.initialTracks) { Track() }
) {
    fun toJson() = JSONObject().put("id", id).put("series", series.name)
        .put("title", title).put("episode", episode).put("english", english)
        .put("korean", korean).put("commentary", commentary).put("closing", closing)
        .put("archived", archived).put("tracks", JSONArray(tracks.map { it.toJson() }))

    companion object {
        fun fromJson(json: JSONObject): Project {
            val series = Series.valueOf(json.getString("series"))
            val entries = json.getJSONArray("tracks")
            val tracks = List(entries.length()) { Track.fromJson(entries.getJSONObject(it)) }
            return Project(
                id = json.getString("id"), series = series,
                title = json.optString("title"), episode = json.optString("episode"),
                english = json.optString("english"), korean = json.optString("korean"),
                commentary = json.optString("commentary"), closing = json.optString("closing"),
                archived = json.optBoolean("archived"),
                tracks = tracks.ifEmpty { List(series.initialTracks) { Track() } }
            )
        }
    }
}

internal class ProjectStore(context: Context) {
    private val preferences = context.getSharedPreferences("jogic-studio", Context.MODE_PRIVATE)

    fun load(): List<Project> {
        val data = JSONArray(preferences.getString("projects", "[]") ?: "[]")
        return List(data.length()) { Project.fromJson(data.getJSONObject(it)) }
    }

    fun save(projects: List<Project>) {
        preferences.edit().putString("projects", JSONArray(projects.map { it.toJson() }).toString()).apply()
    }

    fun loadIdeas(): String = preferences.getString("ideas", "") ?: ""

    fun saveIdeas(text: String) {
        preferences.edit().putString("ideas", text).apply()
    }
}
