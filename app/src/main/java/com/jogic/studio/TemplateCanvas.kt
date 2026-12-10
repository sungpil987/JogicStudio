package com.jogic.studio

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.max

/** All previews and exports use the same 1080x1920 layout, scaled to the requested size. */
internal fun renderTemplate(context: Context, draft: TemplateDraft, index: Int, width: Int = 1080): Bitmap {
    val bmp = Bitmap.createBitmap(width, width * 16 / 9, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bmp)
        val scale = width / 1080f
        canvas.scale(scale, scale)
        TemplatePainter(context,canvas).render(draft,index)
        return bmp
    } catch (e: Exception) { bmp.recycle(); throw e }
}

private class TemplatePainter(val context: Context,val c: Canvas) {
    private var typography:Map<TextRole,TextLook> = emptyMap()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val white = 0xfff8f7f4.toInt()
    private val gray = 0xffa5a5a5.toInt()
    private val black = 0xff171717.toInt()
    private val cream = 0xffe8e0ce.toInt()
    private val ink = 0xff29231c.toInt()
    private val heavy = Typeface.create("sans-serif-condensed",Typeface.BOLD)
    private val serif = Typeface.create("serif",Typeface.BOLD)
    private fun rect(x:Float,y:Float,w:Float,h:Float,color:Int) { p.color=color; p.shader=null; c.drawRect(x,y,x+w,y+h,p) }
    private fun line(x:Float,y:Float,w:Float,color:Int, h:Float=3f) = rect(x,y,w,h,color)
    private fun text(value:String,x:Float,y:Float,w:Int,size:Float,color:Int,
                     lines:Int=1,face:Typeface=Typeface.DEFAULT,center:Boolean=false,
                     role:TextRole?=null,maxHeight:Int=Int.MAX_VALUE):Float {
        if(value.isBlank()) return y
        val look=role?.let { typography[it] }
        val t=TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color=look?.color ?: color
            textSize=size*(look?.size ?: 100)/100f
            typeface=FontLibrary.typeface(context,look?.fontId) ?: face
        }
        fun layout()=StaticLayout.Builder.obtain(value,0,value.length,t,w)
            .setAlignment(if(center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
        var l=layout()
        // Respect the template's reserved text area even when a larger size is requested.
        while(l.height>maxHeight && t.textSize>16f) { t.textSize*=0.95f; l=layout() }
        c.save(); c.translate(x,y); c.clipRect(0f,0f,w.toFloat(),maxHeight.toFloat()); l.draw(c); c.restore()
        return y+l.height
    }
    private fun cover(uri:String,x:Float,y:Float,w:Float,h:Float,tint:Int) {
        rect(x,y,w,h,0xff303030.toInt())
        if(uri.isBlank()) {
            p.color=0xff202020.toInt(); c.drawCircle(x+w/2,y+h/2,minOf(w,h)*.39f,p)
            p.color=tint; c.drawCircle(x+w/2,y+h/2,minOf(w,h)*.12f,p)
            text("ALBUM ART",x,y+h*.84f,w.toInt(),30f,white,center=true)
            return
        }
        val image = if(android.os.Build.VERSION.SDK_INT>=28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,Uri.parse(uri))) { decoder, info, _ ->
                decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(max(1,(max(info.size.width,info.size.height)+1599)/1600))
            }
        } else {
            val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it,null,opts) }
            val sample=BitmapFactory.Options().apply {
                inSampleSize=1
                while(max(opts.outWidth,opts.outHeight)/inSampleSize>1600) inSampleSize*=2
            }
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it,null,sample) }
                ?: error("앨범 커버를 읽을 수 없어.")
        }
        try {
            val ratio=max(w/image.width,h/image.height)
            val sw=(w/ratio).toInt().coerceIn(1,image.width)
            val sh=(h/ratio).toInt().coerceIn(1,image.height)
            val left=(image.width-sw)/2; val top=(image.height-sh)/2
            c.drawBitmap(image,Rect(left,top,left+sw,top+sh),RectF(x,y,x+w,y+h),p)
        } finally { image.recycle() }
    }
    fun render(d:TemplateDraft,i:Int) {
        typography=d.typography
        val a=d.cards[i]
        val tint=d.style.accent
        when(d.style) {
            TemplateStyle.PICKS -> {
                c.drawColor(0xff141414.toInt())
                text("JOGIC.",65f,105f,440,58f,white,face=heavy,role=TextRole.BRAND,maxHeight=80)
                text("PICKS / ${d.episode}",590f,122f,310,32f,gray,face=heavy,role=TextRole.META,maxHeight=60)
                line(65f,190f,840f,0xff555555.toInt())
                text(d.title.ifBlank { "BEST BEATS." },65f,235f,840,92f,white,2,heavy,role=TextRole.TITLE,maxHeight=230)
                cover(a.cover,65f,480f,840f,840f,tint)
                val rank=(d.cards.size-i).toString().padStart(2,'0')
                text("$rank.",65f,1365f,240,126f,white,face=heavy,role=TextRole.ACCENT,maxHeight=195)
                text(a.title.ifBlank { "곡 제목" },310f,1375f,595,63f,white,2,heavy,role=TextRole.TRACK,maxHeight=120)
                text(a.artist,310f,1500f,595,39f,gray,1,role=TextRole.ARTIST,maxHeight=70)
                text(a.detail,65f,1580f,840,35f,gray,2,role=TextRole.DETAIL,maxHeight=95)
                line(65f,1680f,840f,0xff555555.toInt())
                line(65f,1680f,840f*(i+1)/d.cards.size,tint,8f)
                text("CURATED BY JOGIC",65f,1715f,840,32f,gray,role=TextRole.META,maxHeight=100)
            }
            TemplateStyle.DECODED -> {
                c.drawColor(0xff101416.toInt())
                text("JOGIC DECODED / ${d.episode}",65f,105f,840,35f,tint,center=true,role=TextRole.BRAND,maxHeight=90)
                text(d.title.ifBlank { "THE STORY BEHIND THE SONG" },65f,205f,840,67f,white,2,serif,true,role=TextRole.TITLE,maxHeight=205)
                cover(a.cover,0f,420f,1080f,940f,tint)
                p.shader=LinearGradient(0f,800f,0f,1360f,intArrayOf(0x00101416,0xff101416.toInt()),null,Shader.TileMode.CLAMP)
                c.drawRect(0f,800f,1080f,1360f,p); p.shader=null
                text(a.detail.ifBlank { "가사와 이야기를 입력해 줘." },85f,1150f,820,52f,white,5,Typeface.DEFAULT,true,role=TextRole.DETAIL,maxHeight=350)
                text(a.title,65f,1510f,840,56f,white,2,serif,true,role=TextRole.TRACK,maxHeight=135)
                text(a.artist,65f,1650f,840,35f,tint,center=true,role=TextRole.ARTIST,maxHeight=75)
                line(270f,1730f,430f,tint,3f)
            }
            TemplateStyle.ARCHIVE -> {
                c.drawColor(cream)
                text("THE MUSIC ARCHIVE",65f,85f,840,33f,ink,face=heavy,role=TextRole.META,maxHeight=39)
                text("JOGIC",52f,125f,880,242f,ink,face=serif,role=TextRole.BRAND,maxHeight=260)
                line(65f,390f,840f,ink); line(65f,402f,840f,ink)
                text("VOL. ${d.episode}",65f,430f,840,32f,ink,role=TextRole.META,maxHeight=60)
                cover(a.cover,65f,495f,840f,790f,tint)
                rect(655f,518f,230f,62f,tint)
                text("ARCHIVE",666f,527f,205,34f,cream,face=heavy,center=true,role=TextRole.ACCENT,maxHeight=48)
                text(d.title.ifBlank { a.title.ifBlank { "HIP HOP HISTORY" } },65f,1320f,840,69f,ink,2,serif,role=if(d.title.isBlank())TextRole.TRACK else TextRole.TITLE,maxHeight=150)
                text(a.artist,65f,1475f,840,43f,ink,1,heavy,role=TextRole.ARTIST,maxHeight=65)
                text(a.detail,65f,1545f,840,40f,ink,3,role=TextRole.DETAIL,maxHeight=160)
                line(65f,1710f,840f,ink)
                text("MUSIC. CULTURE. HISTORY.",65f,1740f,840,30f,ink,role=TextRole.META,maxHeight=90)
            }
            TemplateStyle.VS -> {
                c.drawColor(black)
                text("JOGIC VS",65f,105f,600,59f,tint,face=heavy,role=TextRole.BRAND,maxHeight=105)
                text("ISSUE ${d.episode}",685f,125f,220,30f,white,face=heavy,role=TextRole.META,maxHeight=85)
                text(d.title.ifBlank { "WHICH ONE?" },65f,220f,840,110f,white,2,heavy,role=TextRole.TITLE,maxHeight=320)
                d.cards.take(2).forEachIndexed { j,card ->
                    val active=i==j
                    val x=65f + j*440f
                    rect(x-7,550f,427f,427f,if(active) tint else 0xff555555.toInt())
                    cover(card.cover,x,557f,413f,413f,tint)
                    text(if(j==0) "A." else "B.",x,1015f,413,100f,if(active)tint else gray,face=heavy,role=TextRole.ACCENT,maxHeight=120)
                    text(card.title,x,1140f,413,56f,white,3,heavy,role=TextRole.TRACK,maxHeight=190)
                    text(card.artist,x,1335f,413,38f,gray,2,role=TextRole.ARTIST,maxHeight=100)
                    text(card.detail,x,1440f,413,32f,gray,2,role=TextRole.DETAIL,maxHeight=215)
                }
                rect(390f,710f,190f,120f,black)
                text("VS",390f,710f,190,100f,tint,face=heavy,center=true,role=TextRole.ACCENT,maxHeight=120)
                text("YOUR PICK?",65f,1665f,840,66f,tint,face=heavy,role=TextRole.ACCENT,maxHeight=160)
            }
        }
    }
}
