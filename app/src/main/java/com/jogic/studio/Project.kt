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
    val video: VideoSettings = VideoSettings(),
    val tracks: List<Track> = List(series.initialTracks) { Track() }
) {
    fun toJson() = JSONObject().put("id", id).put("series", series.name)
        .put("title", title).put("episode", episode).put("english", english)
        .put("korean", korean).put("commentary", commentary).put("closing", closing)
        .put("archived", archived).put("video", video.toJson()).put("tracks", JSONArray(tracks.map { it.toJson() }))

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
                video = VideoSettings.fromJson(json.optJSONObject("video")),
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

internal data class VideoSettings(
    val audioUri: String = "",
    val audioName: String = "",
    val start: String = "0",
    val length: String = "20",
    val musicVolume: Float = 0.85f,
    val originalVolume: Float = 1f,
    val audioFadeIn: Boolean = false,
    val audioFadeOut: Boolean = false,
    val audioFadeInMs: Long = 1_000,
    val audioFadeOutMs: Long = 1_000,
    val fades: Boolean = true,
    val footage: Footage? = null,
    val clips: List<Footage> = emptyList()
) {
    val timelineClips: List<Footage> get() = clips.ifEmpty { listOfNotNull(footage) }

    fun toJson() = JSONObject().put("audioUri", audioUri).put("audioName", audioName)
        .put("start", start).put("length", length).put("musicVolume", musicVolume)
        .put("originalVolume", originalVolume).put("audioFadeIn", audioFadeIn)
        .put("audioFadeOut", audioFadeOut).put("audioFadeInMs", audioFadeInMs)
        .put("audioFadeOutMs", audioFadeOutMs).put("fades", fades)
        .put("footage", footage?.toJson()).put("clips", JSONArray(timelineClips.map { it.toJson() }))

    companion object {
        fun fromJson(json: JSONObject?) = if (json == null) VideoSettings() else VideoSettings(
            audioUri = json.optString("audioUri"), audioName = json.optString("audioName"),
            start = json.optString("start", "0"), length = json.optString("length", "20"),
            musicVolume = json.optDouble("musicVolume", 1.0).toFloat().coerceIn(0f, 1f),
            originalVolume = json.optDouble("originalVolume",
                if (json.optString("audioUri").isNotBlank()) 0.0 else 1.0).toFloat().coerceIn(0f, 1f),
            audioFadeIn = json.optBoolean("audioFadeIn", false),
            audioFadeOut = json.optBoolean("audioFadeOut", false),
            audioFadeInMs = json.optLong("audioFadeInMs", 1_000L).coerceIn(250L, 5_000L),
            audioFadeOutMs = json.optLong("audioFadeOutMs", 1_000L).coerceIn(250L, 5_000L),
            fades = json.optBoolean("fades", true), footage = Footage.fromJson(json.optJSONObject("footage")),
            clips = json.optJSONArray("clips")?.let { array ->
                List(array.length()) { Footage.fromJson(array.optJSONObject(it)) }.filterNotNull()
            }.orEmpty()
        )
    }
}

internal enum class Placement(val label: String) {
    BEFORE("카드 앞"), AFTER("카드 뒤"), ONLY("영상만")
}

internal data class Footage(
    val uri: String,
    val name: String,
    val startMs: Long,
    val endMs: Long,
    val placement: Placement = Placement.BEFORE,
    val crop: Boolean = false,
    val mute: Boolean = false
) {
    val durationMs get() = endMs - startMs

    fun toJson() = JSONObject().put("uri", uri).put("name", name)
        .put("startMs", startMs).put("endMs", endMs).put("placement", placement.name)
        .put("crop", crop).put("mute", mute)

    companion object {
        fun fromJson(json: JSONObject?): Footage? = json?.let {
            Footage(it.getString("uri"), it.optString("name"), it.getLong("startMs"), it.getLong("endMs"),
                Placement.valueOf(it.optString("placement", Placement.BEFORE.name)),
                it.optBoolean("crop"), it.optBoolean("mute"))
        }
    }
}
