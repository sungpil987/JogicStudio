package com.jogic.studio

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

internal data class ImportedFont(val id:String,val name:String)

internal object FontLibrary {
    private const val MAX_BYTES=64L*1024*1024
    private val validId=Regex("[a-f0-9]{64}")
    private val cache=LruCache<String,Typeface>(24)
    private fun dir(context:Context)=File(context.filesDir,"imported-fonts").apply { mkdirs() }
    private fun file(context:Context,id:String):File? =
        if(validId.matches(id)) File(dir(context),"$id.font").takeIf { it.isFile } else null

    fun list(context:Context):List<ImportedFont> = dir(context).listFiles().orEmpty()
        .filter { it.extension=="json" && validId.matches(it.nameWithoutExtension) }
        .mapNotNull { f -> runCatching {
            val id=f.nameWithoutExtension
            if(file(context,id)==null) null else ImportedFont(id,JSONObject(f.readText()).getString("name"))
        }.getOrNull() }.sortedBy { it.name.lowercase(java.util.Locale.ROOT) }

    @Synchronized
    fun typeface(context:Context,id:String?):Typeface? {
        if(id==null) return null
        cache.get(id)?.let { return it }
        val source=file(context,id) ?: return null
        return runCatching { Typeface.createFromFile(source) }.getOrNull()?.also { cache.put(id,it) }
    }

    fun importFont(context:Context,uri:Uri):ImportedFont {
        val folder=dir(context)
        val display=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)
            ?.use { if(it.moveToFirst()) it.getString(0) else null } ?: "내 폰트"
        val temp=File.createTempFile("font-",".tmp",folder)
        try {
            val digest=MessageDigest.getInstance("SHA-256")
            var bytes=0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { out ->
                    val buf=ByteArray(32768)
                    while(true) {
                        val n=input.read(buf); if(n<0)break
                        bytes+=n; require(bytes<=MAX_BYTES) { "폰트 파일은 64MB 이하로 골라줘." }
                        out.write(buf,0,n);digest.update(buf,0,n)
                    }
                }
            } ?: error("폰트 파일을 열 수 없어.")
            require(bytes>=12) { "올바른 폰트 파일이 아니야." }
            val header=temp.inputStream().use { stream ->
                val h=ByteArray(4); require(stream.read(h)==4); h
            }
            val signature=header.joinToString("") { "%02x".format(it.toInt() and 255) }
            require(signature in setOf("00010000","4f54544f","74746366","74727565")) {
                "TTF 또는 OTF 폰트 파일을 선택해 줘. ZIP은 먼저 압축을 풀어야 해."
            }
            // Construct the exact face now, so invalid or damaged fonts are rejected before saving.
            val face=try { Typeface.createFromFile(temp) } catch(_:Exception) { error("이 폰트를 읽지 못했어. 다른 TTF 또는 OTF 파일을 골라줘.") }
            val id=digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
            val dest=File(folder,"$id.font")
            if(!dest.isFile) {
                check(temp.renameTo(dest)) { "폰트 저장에 실패했어." }
            }
            val name=display.take(120).ifBlank { "내 폰트" }
            File(folder,"$id.json").writeText(JSONObject().put("name",name).toString())
            synchronized(this) { cache.put(id,face) }
            return ImportedFont(id,name)
        } finally { temp.delete() }
    }
}
