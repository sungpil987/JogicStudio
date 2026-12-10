package com.jogic.studio

import org.json.JSONObject

internal enum class TextRole(val label:String) {
    TITLE("메인 제목"), TRACK("곡·앨범 이름"), ARTIST("아티스트·연도"),
    DETAIL("설명·가사"), BRAND("JOGIC 로고"), ACCENT("순위·VS·포인트"), META("회차·보조 문구")
}
internal data class TextLook(val size:Int=100,val color:Int?=null,val fontId:String?=null) {
    fun json()=JSONObject().put("size",size).apply { if(color!=null) put("color",color); if(fontId!=null) put("fontId",fontId) }
    companion object {
        fun read(j:JSONObject)=TextLook(j.optInt("size",100).coerceIn(50,180),if(j.has("color")&&!j.isNull("color"))j.optInt("color") else null,
            j.optString("fontId","").takeIf { it.isNotBlank() })
    }
}
internal fun readTypography(j:JSONObject?):Map<TextRole,TextLook> =
    TextRole.entries.mapNotNull { role -> j?.optJSONObject(role.name)?.let { role to TextLook.read(it) } }.toMap()
internal fun writeTypography(styles:Map<TextRole,TextLook>)=JSONObject().apply {
    styles.forEach { (role,look)->put(role.name,look.json()) }
}
