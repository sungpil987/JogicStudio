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
internal fun renderTemplate(context: Context, draft: TemplateDraft, index: Int, width: Int = 1080, videoOverlay:Boolean = false,picksBodyOnly:Boolean=false): Bitmap {
    val bmp = Bitmap.createBitmap(width, width * 16 / 9, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bmp)
        val scale = width / 1080f
        canvas.scale(scale, scale)
        TemplatePainter(context,canvas).render(draft,index,videoOverlay,picksBodyOnly)
        return bmp
    } catch (e: Exception) { bmp.recycle(); throw e }
}

internal fun decodeTemplateImage(context:Context,uri:Uri):Bitmap {
    return if(android.os.Build.VERSION.SDK_INT>=28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)) { decoder, info, _ ->
                decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(max(1,(max(info.size.width,info.size.height)+1599)/1600))
            }
        } else {
            val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) }
            val sample=BitmapFactory.Options().apply {
                inSampleSize=1
                while(max(opts.outWidth,opts.outHeight)/inSampleSize>1600) inSampleSize*=2
            }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,sample) }
                ?: error("앨범 커버를 읽을 수 없어.")
        }
}

internal class TemplatePainter(val context: Context,val c: Canvas) {
    private var typography:Map<TextRole,TextLook> = emptyMap()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var mediaTextShadow=false
    private val white = 0xfff8f7f4.toInt()
    private val gray = 0xffa5a5a5.toInt()
    private val black = 0xff171717.toInt()
    private val cream = 0xffe8e0ce.toInt()
    private val ink = 0xff29231c.toInt()
    private val heavy = Typeface.create("sans-serif-condensed",Typeface.BOLD)
    private val serif = Typeface.create("serif",Typeface.BOLD)
    private fun rect(x:Float,y:Float,w:Float,h:Float,color:Int) { p.color=color; p.shader=null; c.drawRect(x,y,x+w,y+h,p) }
    private fun round(x:Float,y:Float,w:Float,h:Float,r:Float,color:Int) {
        p.color=color;p.shader=null;c.drawRoundRect(x,y,x+w,y+h,r,r,p)
    }
    private fun circle(x:Float,y:Float,r:Float,color:Int) {
        p.color=color;p.shader=null;c.drawCircle(x,y,r,p)
    }
    private fun line(x:Float,y:Float,w:Float,color:Int, h:Float=3f) = rect(x,y,w,h,color)
    private fun text(value:String,x:Float,y:Float,w:Int,size:Float,color:Int,
                     lines:Int=1,face:Typeface=Typeface.DEFAULT,center:Boolean=false,
                     role:TextRole?=null,maxHeight:Int=Int.MAX_VALUE,centerFraction:Float=0f,verticalCenterFraction:Float=0f):Float {
        if(value.isBlank()) return y
        val look=role?.let { typography[it] }
        val t=TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color=look?.color ?: color
            textSize=size*(look?.size ?: 100)/100f
            typeface=FontLibrary.typeface(context,look?.fontId) ?: face
            if(mediaTextShadow && role!=null) {
                val luminance=Color.red(this.color)*.299f+Color.green(this.color)*.587f+Color.blue(this.color)*.114f
                setShadowLayer(5f,0f,2f,if(luminance>128f)0xdd000000.toInt() else 0xddffffff.toInt())
            }
        }
        fun layout()=StaticLayout.Builder.obtain(value,0,value.length,t,w)
            .setAlignment(if(center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
        var l=layout()
        // Respect the template's reserved text area even when a larger size is requested.
        while(l.height>maxHeight && t.textSize>16f) { t.textSize*=0.95f; l=layout() }
        val contentWidth=(0 until l.lineCount).maxOfOrNull { l.getLineMax(it) } ?: 0f
        c.save(); c.translate(x+(w-contentWidth).coerceAtLeast(0f)*centerFraction/2f,y-l.height*verticalCenterFraction/2f)
        c.clipRect(0f,0f,w.toFloat(),maxHeight.toFloat()); l.draw(c); c.restore()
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
        val image = decodeTemplateImage(context,Uri.parse(uri))
        try {
            val ratio=max(w/image.width,h/image.height)
            val sw=(w/ratio).toInt().coerceIn(1,image.width)
            val sh=(h/ratio).toInt().coerceIn(1,image.height)
            val left=(image.width-sw)/2; val top=(image.height-sh)/2
            c.drawBitmap(image,Rect(left,top,left+sw,top+sh),RectF(x,y,x+w,y+h),p)
        } finally { image.recycle() }
    }
    fun picksTitle(d:TemplateDraft,progress:Float) {
        typography=d.typography
        mediaTextShadow=d.cards.any { it.mediaArea!=null } || (d.style.isCustom && d.custom.layers.containsKey(if(d.style.isVideo)CustomLayer.VIDEO else CustomLayer.COVER))
        val t=progress.coerceIn(0f,1f)
        val hasHeader=if(d.style==TemplateStyle.VINYL)d.vinylRenderedText(0,TextRole.BRAND).isNotBlank()
            else d.renderedSlot(0,TextSlot.BRAND).isNotBlank() || d.renderedSlot(0,TextSlot.HEADER_META).isNotBlank()
        val box=if(d.style.isCustom)d.custom.box(CustomLayer.TITLE) else null
        val endX=box?.left ?: 65f
        val endY=box?.top ?: if(hasHeader) when(d.style) {
            TemplateStyle.VS->220f
            TemplateStyle.VINYL->228f
            TemplateStyle.VIDEO,TemplateStyle.VIDEO_CINEMA->238f
            else->235f
        } else 115f
        val endWidth=box?.width ?: if(d.style.isVideo)950f else 840f
        val endSize=when(d.style) {
            TemplateStyle.VS->110f
            TemplateStyle.VINYL->100f
            TemplateStyle.COLLECTION->78f
            TemplateStyle.VIDEO,TemplateStyle.VIDEO_CINEMA->90f
            else->92f
        }
        val color=when(d.style) {
            TemplateStyle.VINYL->0xff30241e.toInt()
            TemplateStyle.VIDEO_CINEMA->ink
            TemplateStyle.CUSTOM,TemplateStyle.VIDEO_CUSTOM->d.custom.foreground
            else->white
        }
        val face=if(d.style==TemplateStyle.VINYL || d.style==TemplateStyle.VIDEO_CINEMA)serif else heavy
        val width=(950f+(endWidth-950f)*t).toInt().coerceAtLeast(1)
        val y=960f+(endY-960f)*t
        val x=65f+(endX-65f)*t
        val align=if(box?.centered==true)1f else 1f-t
        text(d.motionTitleText(),x,y,width,110f+(endSize-110f)*t,color,if(box!=null)4 else 2,face,
            role=TextRole.TITLE,maxHeight=box?.height?.toInt() ?: if(d.style==TemplateStyle.COLLECTION && t>.99f)155 else 230,centerFraction=align,verticalCenterFraction=1f-t)
    }
    private fun videoHole(x:Float,y:Float,w:Float,h:Float) {
        c.drawRect(x,y,x+w,y+h,Paint().apply { xfermode=PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
    }
    private fun motionCover(card:TemplateCard,x:Float,y:Float,w:Float,h:Float,tint:Int,motion:Boolean) {
        if(motion && card.coverVideo.isNotBlank()) videoHole(x,y,w,h) else cover(card.cover,x,y,w,h,tint)
    }
    private fun vinylOpening(d:TemplateDraft,i:Int) {
        val geo=d.vinylGeometry(i)
        c.save()
        if(d.vinylSleeve)c.clipRect(geo.visibleDiscLeft,0f,1080f,1920f)
        c.drawCircle(geo.centerX,geo.centerY,geo.radius*356f/360f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode=PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        c.restore()
    }
    fun render(d:TemplateDraft,i:Int,videoOverlay:Boolean = false,picksBodyOnly:Boolean=false) {
        typography=d.typography
        mediaTextShadow=d.cards.any { it.mediaArea!=null } || (d.style.isCustom && d.custom.layers.containsKey(if(d.style.isVideo)CustomLayer.VIDEO else CustomLayer.COVER))
        val a=d.cards[i]
        val tint=d.style.accent
        when(d.style) {
            TemplateStyle.VIDEO, TemplateStyle.VIDEO_CINEMA -> {
                val light=d.style==TemplateStyle.VIDEO_CINEMA
                val bg=if(light)cream else 0xff101010.toInt()
                val fg=if(light)ink else white
                val muted=if(light)0xff665c50.toInt() else gray
                c.drawColor(bg)
                val w=VideoGeometry.window(d)
                rect(w.left,w.top,w.width,w.height,Color.BLACK)
                if(videoOverlay) {
                    videoHole(w.left,w.top,w.width,w.height)
                } else if(a.video.isBlank()) {
                    val radius=minOf(48f,minOf(w.width,w.height)*.18f)
                    circle(w.centerX,w.centerY,radius,tint)
                    p.color=Color.BLACK
                    val triangle=Path().apply { moveTo(w.centerX-radius*.25f,w.centerY-radius*.5f);lineTo(w.centerX+radius*.5f,w.centerY);lineTo(w.centerX-radius*.25f,w.centerY+radius*.5f);close() }
                    c.drawPath(triangle,p)
                }
                text(d.renderedSlot(i,TextSlot.BRAND),65f,100f,950,42f,fg,face=heavy,role=TextRole.BRAND,maxHeight=85)
                if(d.renderedSlot(i,TextSlot.BRAND).isNotBlank()) line(65f,198f,950f,tint,4f)
                if(!picksBodyOnly) picksTitle(d,1f)
                line(65f,1430f,950f,tint,3f)
                text(d.renderedSlot(i,TextSlot.TRACK),65f,1460f,950,68f,fg,2,if(light)serif else heavy,role=TextRole.TRACK,maxHeight=134)
                text(d.renderedSlot(i,TextSlot.ARTIST),65f,1600f,950,38f,muted,role=TextRole.ARTIST,maxHeight=62)
                text(d.renderedSlot(i,TextSlot.DETAIL),65f,1670f,950,34f,fg,3,role=TextRole.DETAIL,maxHeight=125)
                text(d.renderedSlot(i,TextSlot.FOOTER),65f,1830f,950,25f,muted,role=TextRole.META,maxHeight=35)
            }
            TemplateStyle.PICKS,TemplateStyle.VINYL_PICKS,TemplateStyle.COLLECTION -> {
                c.drawColor(PicksMotion.BACKGROUND)
                if(d.style.hasVinylDisc) {
                    // Keep the moving disc behind the stationary cover and foreground text.
                    if(picksBodyOnly) vinylOpening(d,i)
                    else {
                        val disc=loadVinylDisc(context,a,d.vinylArt)
                        try { VinylDiscPainter(d.vinylSleeve).draw(c,disc,0L,d.vinylGeometry(i)) }
                        finally { disc.recycle() }
                    }
                }
                d.coverWindow(i)?.let { w->motionCover(a,w.left,w.top,w.width,w.height,tint,picksBodyOnly) }
                text(d.renderedSlot(i,TextSlot.BRAND),65f,105f,440,58f,white,face=heavy,role=TextRole.BRAND,maxHeight=80)
                text(d.renderedSlot(i,TextSlot.HEADER_META),590f,122f,310,32f,gray,face=heavy,role=TextRole.META,maxHeight=60)
                if(d.renderedSlot(i,TextSlot.BRAND).isNotBlank() || d.renderedSlot(i,TextSlot.HEADER_META).isNotBlank())
                    line(65f,190f,840f,0xff555555.toInt())
                if(!picksBodyOnly) picksTitle(d,1f)
                if(d.style==TemplateStyle.COLLECTION) {
                    // Series number is deliberately independent from track rank and changes with each card.
                    text(d.renderedSlot(i,TextSlot.MARK),65f,403f,950,145f,tint,face=heavy,center=true,role=TextRole.ACCENT,maxHeight=178)
                    line(65f,1240f,950f,0xff555555.toInt())
                    text(d.renderedSlot(i,TextSlot.TRACK),65f,1280f,950,76f,white,2,heavy,role=TextRole.TRACK,maxHeight=175)
                    text(d.renderedSlot(i,TextSlot.ARTIST),65f,1465f,950,45f,gray,2,role=TextRole.ARTIST,maxHeight=100)
                } else {
                text(d.renderedSlot(i,TextSlot.MARK),65f,1365f,240,126f*minOf(1f,3f/(maxOf(2,d.cards.size.toString().length)+1)),white,face=heavy,role=TextRole.ACCENT,maxHeight=195)
                text(d.renderedSlot(i,TextSlot.TRACK),310f,1375f,595,63f,white,2,heavy,role=TextRole.TRACK,maxHeight=120)
                text(d.renderedSlot(i,TextSlot.ARTIST),310f,1500f,595,39f,gray,1,role=TextRole.ARTIST,maxHeight=70)
                }
                text(d.renderedSlot(i,TextSlot.DETAIL),65f,1580f,840,35f,gray,2,role=TextRole.DETAIL,maxHeight=95)
                if(!picksBodyOnly) {
                    d.progressWindow()?.let { w->
                        round(w.left,w.top,w.width,w.height,4f,0xff484848.toInt())
                        circle(w.left,w.centerY,8f,tint)
                    }
                }
                text(d.renderedSlot(i,TextSlot.FOOTER),65f,1715f,840,32f,gray,role=TextRole.META,maxHeight=100)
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
                for(j in d.mediaDrawOrder(i)) {
                    val w=d.coverWindow(j) ?: continue
                    val active=i==j
                    rect(w.left-7f,w.top-7f,w.width+14f,w.height+14f,if(active)tint else 0xff555555.toInt())
                    motionCover(d.cards[j],w.left,w.top,w.width,w.height,tint,picksBodyOnly)
                }
                text(d.renderedSlot(i,TextSlot.BRAND),65f,105f,600,59f,tint,face=heavy,role=TextRole.BRAND,maxHeight=105)
                text(d.renderedSlot(i,TextSlot.HEADER_META),685f,125f,220,30f,white,face=heavy,role=TextRole.META,maxHeight=85)
                if(!picksBodyOnly) picksTitle(d,1f)
                d.cards.take(2).forEachIndexed { j,_ ->
                    val active=i==j
                    val x=113.5f + j*440f
                    text(d.renderedSlot(j,TextSlot.MARK),x,1015f,413,100f,if(active)tint else gray,face=heavy,role=TextRole.ACCENT,maxHeight=120)
                    text(d.renderedSlot(j,TextSlot.TRACK),x,1140f,413,56f,white,3,heavy,role=TextRole.TRACK,maxHeight=190)
                    text(d.renderedSlot(j,TextSlot.ARTIST),x,1335f,413,38f,gray,2,role=TextRole.ARTIST,maxHeight=100)
                    text(d.renderedSlot(j,TextSlot.DETAIL),x,1440f,413,32f,gray,2,role=TextRole.DETAIL,maxHeight=215)
                }
                if(d.renderedSlot(i,TextSlot.CENTER).isNotBlank()) rect(445f,710f,190f,120f,black)
                text(d.renderedSlot(i,TextSlot.CENTER),445f,710f,190,100f,tint,face=heavy,center=true,role=TextRole.ACCENT,maxHeight=120)
                text(d.renderedSlot(i,TextSlot.PROMPT),65f,1665f,840,66f,tint,face=heavy,role=TextRole.ACCENT,maxHeight=105)
            }

            TemplateStyle.VINYL -> {
                val paper=0xffeedcc3.toInt(); val dark=0xff30241e.toInt()
                c.drawColor(paper)
                if(picksBodyOnly) {
                    // Transparent disc opening lets the rotating record sit behind ALL text.
                    vinylOpening(d,i)
                }
                d.coverWindow(i)?.let { w->
                    rect(w.left+5f,w.top+8f,w.width,w.height,0xffc6ad8f.toInt())
                    motionCover(a,w.left,w.top,w.width,w.height,tint,picksBodyOnly)
                }
                text(d.vinylRenderedText(i,TextRole.BRAND),65f,98f,840,42f,dark,face=heavy,role=TextRole.BRAND,maxHeight=80)
                if(d.vinylRenderedText(i,TextRole.BRAND).isNotBlank()) line(65f,193f,840f,dark,4f)
                if(!picksBodyOnly) picksTitle(d,1f)
                line(65f,1220f,840f,dark,3f)
                text(d.vinylRenderedText(i,TextRole.ACCENT),65f,1240f,840,34f,dark,face=heavy,role=TextRole.ACCENT,maxHeight=65)
                text(d.vinylRenderedText(i,TextRole.TRACK),65f,1320f,840,75f,dark,2,serif,role=TextRole.TRACK,maxHeight=160)
                text(d.vinylRenderedText(i,TextRole.ARTIST),65f,1485f,840,43f,dark,face=heavy,role=TextRole.ARTIST,maxHeight=75)
                text(d.vinylRenderedText(i,TextRole.DETAIL),65f,1575f,840,40f,dark,3,role=TextRole.DETAIL,maxHeight=if(d.waveform && a.audio.isNotBlank())VinylWaveLayout.DETAIL_MAX_HEIGHT else 150)
                line(65f,VinylWaveLayout.BASELINE,840f,dark,3f)
                text(d.vinylRenderedText(i,TextRole.META),65f,1754f,840,30f,dark,face=heavy,role=TextRole.META,maxHeight=65)
            }
            TemplateStyle.NIGHT -> {
                val base=0xff100e21.toInt()
                c.drawColor(base)
                if(a.cover.isNotBlank()) cover(a.cover,0f,0f,1080f,1920f,tint)
                p.color=Color.WHITE
                p.shader=LinearGradient(0f,0f,0f,1920f,intArrayOf(0xe5100e21.toInt(),0xa6100e21.toInt(),0xff100e21.toInt()),floatArrayOf(0f,.40f,1f),Shader.TileMode.CLAMP)
                c.drawRect(0f,0f,1080f,1920f,p);p.shader=null
                text("JOGIC AFTER HOURS",65f,100f,840,42f,tint,face=heavy,center=true,role=TextRole.BRAND,maxHeight=80)
                text("NIGHT SERIES  /  ${d.episode}",65f,177f,840,30f,white,center=true,role=TextRole.META,maxHeight=60)
                text(d.title.ifBlank { "AFTER MIDNIGHT" },65f,270f,840,90f,white,2,serif,true,role=TextRole.TITLE,maxHeight=235)
                for(j in 12 downTo 1) round(120f-j*2,560f-j*2,730f+j*4,730f+j*4,30f,((9+j) shl 24) or (tint and 0xffffff))
                round(120f,560f,730f,730f,18f,tint)
                cover(a.cover,127f,567f,716f,716f,tint)
                text(a.title.ifBlank { "NOW PLAYING" },65f,1350f,840,70f,white,2,heavy,true,role=TextRole.TRACK,maxHeight=155)
                text(a.artist,65f,1508f,840,42f,tint,center=true,role=TextRole.ARTIST,maxHeight=75)
                text(a.detail.ifBlank { "LISTEN CLOSELY." },65f,1600f,840,40f,white,3,Typeface.DEFAULT,true,role=TextRole.DETAIL,maxHeight=150)
                line(340f,1770f,290f,tint,4f)
                text("• ON AIR •",65f,1790f,840,28f,tint,face=heavy,center=true,role=TextRole.ACCENT,maxHeight=35)
            }
            TemplateStyle.TAPE -> {
                val paper=0xffe2cbb6.toInt(); val dark=0xff352c29.toInt(); val shell=0xff54423c.toInt()
                c.drawColor(paper)
                round(40f,78f,920f,1718f,24f,dark)
                text("JOGIC MIXTAPE",80f,117f,820,42f,tint,face=heavy,role=TextRole.BRAND,maxHeight=76)
                text(d.title.ifBlank { "HIDDEN GEMS" },80f,230f,820,92f,paper,2,heavy,role=TextRole.TITLE,maxHeight=220)
                round(76f,502f,856f,805f,30f,shell)
                round(105f,531f,798f,485f,14f,paper)
                cover(a.cover,128f,555f,437f,437f,tint)
                text("SIDE",590f,570f,280,48f,dark,face=heavy,center=true,role=TextRole.META,maxHeight=80)
                text("${(i+1).toString().padStart(2,'0')}",590f,660f,280,150f,dark,face=heavy,center=true,role=TextRole.ACCENT,maxHeight=170)
                line(595f,890f,272f,dark,4f)
                round(150f,1054f,710f,192f,22f,0xff151515.toInt())
                for(x in listOf(304f,708f)) {
                    circle(x,1150f,78f,paper);circle(x,1150f,49f,dark)
                    for(j in 0..5) {
                        val theta=j*Math.PI/3
                        circle(x+(kotlin.math.cos(theta)*30).toFloat(),1150f+(kotlin.math.sin(theta)*30).toFloat(),8f,paper)
                    }
                    circle(x,1150f,13f,tint)
                }
                line(382f,1147f,248f,tint,6f)
                text(a.title.ifBlank { "TRACK NAME" },80f,1340f,820,70f,paper,2,heavy,role=TextRole.TRACK,maxHeight=155)
                text(a.artist,80f,1497f,820,40f,tint,face=heavy,role=TextRole.ARTIST,maxHeight=70)
                text(a.detail,80f,1580f,820,40f,paper,3,role=TextRole.DETAIL,maxHeight=155)
                text("TAPE ${d.episode}  /  PRESS PLAY",80f,1740f,820,32f,tint,face=heavy,role=TextRole.META,maxHeight=55)
            }
            TemplateStyle.CHART -> {
                val base=0xff0d1919.toInt();val muted=0xff79a3a0.toInt()
                c.drawColor(base)
                for(x in 65..905 step 70) rect(x.toFloat(),90f,1f,1700f,0xff203332.toInt())
                for(y in 100..1800 step 100) line(65f,y.toFloat(),840f,0xff203332.toInt(),1f)
                text("JOGIC CHARTS",65f,100f,840,54f,tint,face=heavy,role=TextRole.BRAND,maxHeight=85)
                text("THE RANKING / ${d.episode}",65f,185f,840,34f,muted,face=heavy,role=TextRole.META,maxHeight=55)
                text(d.title.ifBlank { "TOP 3 TRACKS" },65f,290f,840,104f,white,2,heavy,role=TextRole.TITLE,maxHeight=235)
                val rank=(d.cards.size-i).toString().padStart(2,'0')
                rect(65f,553f,840f,122f,tint)
                text("#$rank",88f,558f,370,101f,base,face=heavy,role=TextRole.ACCENT,maxHeight=110)
                text("RANK / ${d.cards.size}",530f,588f,350,41f,base,face=heavy,center=true,role=TextRole.META,maxHeight=60)
                cover(a.cover,65f,695f,560f,560f,tint)
                for(j in 0 until minOf(d.cards.size,8)) {
                    val y=716f+j*64f
                    rect(655f,y,250f,45f,if(j==i)tint else 0xff263d3c.toInt())
                    text("${(d.cards.size-j).toString().padStart(2,'0')}  /  TRACK",669f,y+5,222,29f,if(j==i)base else muted,face=heavy,role=TextRole.META,maxHeight=38)
                }
                text(a.title.ifBlank { "TRACK NAME" },65f,1300f,840,82f,white,2,heavy,role=TextRole.TRACK,maxHeight=170)
                text(a.artist,65f,1480f,840,44f,tint,face=heavy,role=TextRole.ARTIST,maxHeight=75)
                text(a.detail,65f,1570f,840,40f,muted,3,role=TextRole.DETAIL,maxHeight=160)
                line(65f,1755f,840f,tint,5f)
                text("RANKED BY JOGIC",65f,1772f,840,32f,tint,face=heavy,role=TextRole.META,maxHeight=53)
            }
            TemplateStyle.CUSTOM, TemplateStyle.VIDEO_CUSTOM -> {
                val l=d.custom
                c.drawColor(l.background)
                if(l.backgroundImage.isNotBlank()) cover(l.backgroundImage,0f,0f,1080f,1920f,l.accent)
                if(d.style.isVideo) {
                    val b=l.box(CustomLayer.VIDEO)
                    val w=VideoGeometry.window(b)
                    if(b.visible) {
                        if(videoOverlay)videoHole(w.left,w.top,w.width,w.height)
                        else {
                            rect(w.left,w.top,w.width,w.height,Color.BLACK)
                            if(a.video.isBlank()) text("VIDEO CLIP",w.left,w.top+w.height*.45f,w.width.toInt(),35f,gray,center=true,maxHeight=(w.height*.45f).toInt())
                        }
                    }
                } else {
                    d.coverWindow(i)?.let { w->motionCover(a,w.left,w.top,w.width,w.height,l.accent,picksBodyOnly) }
                }
                fun layer(type:CustomLayer,value:String,role:TextRole,size:Float,color:Int,lines:Int=1,face:Typeface=heavy) {
                    val b=l.box(type)
                    if(b.visible) text(value,b.left,b.top,b.width.toInt(),size,color,lines,face,b.centered,role,b.height.toInt())
                }
                layer(CustomLayer.BRAND,d.renderedSlot(i,TextSlot.BRAND),TextRole.BRAND,55f,l.accent)
                if(!picksBodyOnly) picksTitle(d,1f)
                layer(CustomLayer.TRACK,d.renderedSlot(i,TextSlot.TRACK),TextRole.TRACK,70f,l.foreground,3)
                layer(CustomLayer.ARTIST,d.renderedSlot(i,TextSlot.ARTIST),TextRole.ARTIST,42f,l.foreground,2)
                layer(CustomLayer.DETAIL,d.renderedSlot(i,TextSlot.DETAIL),TextRole.DETAIL,42f,l.foreground,8,Typeface.DEFAULT)
                layer(CustomLayer.BADGE,d.renderedSlot(i,TextSlot.BADGE),TextRole.ACCENT,46f,l.accent,2)
                layer(CustomLayer.META,d.renderedSlot(i,TextSlot.FOOTER),TextRole.META,30f,l.foreground,2)
            }
        }
    }
}
