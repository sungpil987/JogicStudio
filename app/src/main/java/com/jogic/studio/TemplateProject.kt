package com.jogic.studio

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal enum class TemplateStyle(val label: String, val description: String, val accent: Int) {
    PICKS("미니멀 매거진", "TOP 3 · 음악 추천", 0xffef4444.toInt()),
    DECODED("감성 시네마틱", "가사 · 음악 속 이야기", 0xffa9c4d4.toInt()),
    ARCHIVE("빈티지 매거진", "힙합 역사 · 앨범 소개", 0xffb34835.toInt()),
    VS("스트리트 대결", "두 곡 · 앨범 비교", 0xffd1fc47.toInt()),
    VINYL("레코드 컬렉션", "LP · 좋아하는 앨범", 0xffefab75.toInt()),
    NIGHT("네온 시네마", "새벽 감성 · 분위기 추천", 0xffb8a1ff.toInt()),
    TAPE("카세트 믹스테이프", "레트로 · 숨은 명곡", 0xffec734f.toInt()),
    CHART("스트리트 차트", "순위 · TOP 3", 0xff75e2d1.toInt()),
    CUSTOM("나만의 디자인", "배치 · 색상 · 파형 자유 편집", 0xffd4ff4a.toInt()),
    VINYL_PICKS("바이닐 미니멀 매거진", "TOP 3 · 회전하는 LP", 0xffef4444.toInt()),
    COLLECTION("명곡 수집 시리즈", "1/100 · LP와 함께 곡 모으기", 0xffe9b673.toInt()),
    VIDEO("미니멀 영상", "동영상 · 검정 배경", 0xffd4ff4a.toInt()),
    VIDEO_CINEMA("영상 매거진", "동영상 · 아이보리 매거진", 0xffb34835.toInt()),
    VIDEO_CUSTOM("나만의 영상 디자인", "동영상 · 배치와 크기 자유 편집", 0xffd4ff4a.toInt());
    val isPicks get() = this == PICKS || this == VINYL_PICKS
    val hasVinylDisc get() = this == VINYL || this == VINYL_PICKS || this == COLLECTION
    val isVideo get() = this == VIDEO || this == VIDEO_CINEMA || this == VIDEO_CUSTOM
    val isCustom get() = this == CUSTOM || this == VIDEO_CUSTOM
    val availableForNew get() = this != NIGHT && this != TAPE && this != CHART && this != ARCHIVE && this != DECODED
}

internal data class TemplateCard(
    val title: String = "", val artist: String = "", val detail: String = "",
    val cover: String = "", val audio: String = "", val audioName: String = "",
    val sourceMs: Long = 0, val startMs: Long = 0, val durationMs: Long = 15000,
    val fadeInMs: Long = 500, val fadeOutMs: Long = 800,
    val video: String = "", val videoName: String = "",
    val videoWidth: Int = 0, val videoHeight: Int = 0,
    val videoHasAudio: Boolean = false, val videoSize: Int = 100,
    val vinylText: VinylTextSettings = VinylTextSettings(),
    val textSlots: SlotSettings = SlotSettings(),
    val coverVideo:String="",val coverVideoName:String="",val coverVideoMs:Long=0L,
    val coverVideoSize:Int=100,val coverVideoStartMs:Long=0L,val videoTrimStartMs:Long=0L,
    val mediaArea:MediaArea?=null
) {
    fun json() = JSONObject().put("title",title).put("artist",artist).put("detail",detail)
        .put("cover",cover).put("audio",audio).put("audioName",audioName)
        .put("sourceMs",sourceMs).put("startMs",startMs).put("durationMs",durationMs)
        .put("fadeInMs",fadeInMs).put("fadeOutMs",fadeOutMs)
        .put("video",video).put("videoName",videoName).put("videoWidth",videoWidth).put("videoHeight",videoHeight)
        .put("videoHasAudio",videoHasAudio).put("videoSize",videoSize).put("vinylText",vinylText.json()).put("textSlots",textSlots.json()).put("coverVideo",coverVideo).put("coverVideoName",coverVideoName).put("coverVideoMs",coverVideoMs).put("coverVideoSize",coverVideoSize).put("coverVideoStartMs",coverVideoStartMs).put("videoTrimStartMs",videoTrimStartMs).put("mediaArea",mediaArea?.json())
    companion object {
        fun read(j: JSONObject) = TemplateCard(j.optString("title"),j.optString("artist"),
            j.optString("detail"),j.optString("cover"),j.optString("audio"),j.optString("audioName"),
            j.optLong("sourceMs"),j.optLong("startMs").coerceAtLeast(0),
            j.optLong("durationMs",15000).coerceIn(1000,if(j.optString("video").isNotBlank()) MAX_VIDEO_MS else 59000L),
            j.optLong("fadeInMs",500).coerceIn(0,3000),
            j.optLong("fadeOutMs",800).coerceIn(0,3000),
            j.optString("video"),j.optString("videoName"),j.optInt("videoWidth"),j.optInt("videoHeight"),
            j.optBoolean("videoHasAudio"),j.optInt("videoSize",100).coerceIn(VideoGeometry.MIN_ZOOM,VideoGeometry.MAX_ZOOM),VinylTextSettings.read(j.optJSONObject("vinylText")),SlotSettings.read(j.optJSONObject("textSlots")),j.optString("coverVideo"),j.optString("coverVideoName"),j.optLong("coverVideoMs").coerceAtLeast(0L),j.optInt("coverVideoSize",100).coerceIn(VideoGeometry.MIN_ZOOM,VideoGeometry.MAX_ZOOM),j.optLong("coverVideoStartMs").coerceAtLeast(0L),j.optLong("videoTrimStartMs").coerceAtLeast(0L),MediaArea.read(j.optJSONObject("mediaArea")))
    }
}
internal data class TemplateDraft(
    val id: String = UUID.randomUUID().toString(), val style: TemplateStyle,
    val title: String = "", val episode: String = "001",
    val cards: List<TemplateCard> = defaults(style),
    val fade: Boolean = true, val volume: Float = 1f,
    val typography: Map<TextRole,TextLook> = emptyMap(),
    val waveform: Boolean = true,
    val custom: CustomLayout = CustomLayout(),
    val vinylSleeve:Boolean = true,
    val vinylArt:VinylArt = VinylArt.LABEL,
    val waveColor:Int? = null,
    val vinylText:VinylTextSettings = VinylTextSettings(),
    val textSlots:SlotSettings = SlotSettings(),
    val collection:CollectionSeries = CollectionSeries()
) {
    val totalMs get() = cards.sumOf { it.durationMs }
    val resolvedWaveColor get()=if(style.isCustom) custom.waveColor else waveColor ?: defaultWaveColor(style)

    fun json() = JSONObject().put("id",id).put("style",style.name).put("title",title)
        .put("episode",episode).put("indicatorLayoutVersion",1).put("cards",JSONArray(cards.map { it.json() }))
        .put("fade",fade).put("volume",volume.toDouble()).put("typography",writeTypography(typography)).put("waveform",waveform).put("custom",custom.json()).put("vinylSleeve",vinylSleeve).put("vinylArt",vinylArt.name).put("waveColor",waveColor).put("vinylText",vinylText.json()).put("textSlots",textSlots.json()).put("collectionStart",collection.start).put("collectionTotal",collection.total)
    fun validate() {
        if(style.isVideo) {
            require(cards.size==1) { "영상 디자인은 동영상 한 개를 넣어줘." }
            val c=cards.single()
            require(c.video.isNotBlank()) { "먼저 동영상을 선택해줘." }
            require(c.videoWidth>0 && c.videoHeight>0 && c.durationMs in 1000..MAX_VIDEO_MS) { "1초~3분 길이의 영상을 골라줘." }
            require(c.videoTrimStartMs>=0 && c.videoTrimStartMs+c.durationMs<=c.videoSourceMs) { "동영상 재생 구간을 확인해줘." }
            return
        }
        require(cards.isNotEmpty()) { "곡을 한 개 이상 추가해줘." }
        require(style.isPicks || totalMs <= 59000) { "전체 영상 길이를 59초 이하로 맞춰줘." }
        require(style != TemplateStyle.VS || cards.size == 2) { "VS는 두 곡을 넣어줘." }
        if(style==TemplateStyle.COLLECTION)require(collection.isValid(cards.size)) { "수집 번호와 목표 곡 수를 확인해줘." }
        cards.forEachIndexed { i,c ->
            require(c.durationMs in 1000..59000) { "${i+1}번 카드 길이를 확인해줘." }
            if(style.usesPageMotion && c.coverVideo.isNotBlank()) require(c.coverVideoMs>=1000 && c.coverVideoStartMs in 0..VideoTrim.maxStart(c.coverVideoMs)) { "${i+1}번 커버 영상을 다시 골라줘." }
            require(c.audio.isBlank() || c.startMs + c.durationMs <= c.sourceMs) {
                "${i+1}번 음원 구간이 음악 길이를 초과했어."
            }
        }
    }
    companion object {
        fun defaults(style: TemplateStyle): List<TemplateCard> = when(style) {
            TemplateStyle.PICKS, TemplateStyle.VINYL_PICKS, TemplateStyle.CHART -> List(3) { TemplateCard(durationMs = 18000) }
            TemplateStyle.VS -> List(2) { TemplateCard(durationMs = 25000) }
            else -> listOf(TemplateCard(durationMs = 30000))
        }
        fun read(j: JSONObject): TemplateDraft {
            val style = TemplateStyle.valueOf(j.getString("style"))
            val a = j.optJSONArray("cards") ?: JSONArray()
            return TemplateDraft(j.getString("id"),style,j.optString("title"),j.optString("episode","001"),
                List(a.length()) { TemplateCard.read(a.getJSONObject(it)) }.ifEmpty { defaults(style) },
                j.optBoolean("fade",true),j.optDouble("volume",1.0).toFloat().coerceIn(0f,1f),
                readTypography(j.optJSONObject("typography")),j.optBoolean("waveform",true),CustomLayout.read(j.optJSONObject("custom")),
                j.optBoolean("vinylSleeve",true),runCatching { VinylArt.valueOf(j.optString("vinylArt","LABEL")) }.getOrDefault(VinylArt.LABEL),
                if(j.has("waveColor")&&!j.isNull("waveColor"))j.optInt("waveColor") else null,VinylTextSettings.read(j.optJSONObject("vinylText")),SlotSettings.read(j.optJSONObject("textSlots")),
                CollectionSeries(j.optInt("collectionStart",1),j.optInt("collectionTotal",100)).fit(a.length().coerceAtLeast(1))).let { if(j.optInt("indicatorLayoutVersion",0)==0)it.migrateIndicatorPlacement() else it }
        }
    }
}
internal class TemplateStore(context: Context) {
    private val p = context.getSharedPreferences("jogic-templates",Context.MODE_PRIVATE)
    fun load(): List<TemplateDraft> = runCatching {
        val a = JSONArray(p.getString("drafts","[]"))
        List(a.length()) { TemplateDraft.read(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())
    fun save(drafts: List<TemplateDraft>) {
        p.edit().putString("drafts",JSONArray(drafts.map { it.json() }).toString()).apply()
    }
}
