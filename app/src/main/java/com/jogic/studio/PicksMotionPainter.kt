package com.jogic.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Color
import android.graphics.PorterDuff
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import java.io.File

/** Composes the same title and horizontal page motion for preview and export. */
internal class PicksMotionPainter(private val context:Context,private val draft:TemplateDraft) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val wave=WavePainter(draft)
    private val progress=DesignProgressPainter(draft)
    private val vinyl=VinylDiscPainter(draft.vinylSleeve)
    fun draw(canvas:Canvas,index:Int,localMs:Long,body:(Int)->Bitmap?,video:(Int,Long)->Bitmap?,disc:(Int)->Bitmap?,samples:(Int)->WaveSamples?) {
        val frame=draft.motionFrame(index,localMs)
        canvas.drawColor(draft.motionBackground())
        fun page(which:Int,x:Float,time:Long) {
            val image=body(which) ?: return
            canvas.save()
            canvas.translate(x,0f)
            canvas.clipRect(0f,0f,1080f,1920f)
            paint.color=draft.motionBackground()
            canvas.drawRect(0f,0f,1080f,1920f,paint)
            val covers=if(draft.style==TemplateStyle.VS)draft.cards.indices.toList() else listOf(which)
            for(n in covers) {
                val w=draft.coverWindow(n) ?: continue
                val v=video(n,if(n==which) time else 0L) ?: continue
                val fit=VideoGeometry.fit(v.width,v.height,draft.cards[n].coverVideoSize,w)
                canvas.save()
                canvas.clipRect(w.left,w.top,w.left+w.width,w.top+w.height)
                paint.color=Color.BLACK
                canvas.drawRect(w.left,w.top,w.left+w.width,w.top+w.height,paint)
                canvas.drawBitmap(v,null,RectF(w.centerX-fit.width/2,w.centerY-fit.height/2,w.centerX+fit.width/2,w.centerY+fit.height/2),paint)
                canvas.restore()
            }
            canvas.drawBitmap(image,null,RectF(0f,0f,1080f,1920f),paint)
            if(draft.style==TemplateStyle.VINYL)disc(which)?.let { vinyl.draw(canvas,it,time) }
            val card=draft.cards[which]
            if(draft.waveform && card.audio.isNotBlank()) wave.draw(canvas,samples(which) ?: WaveSamples.EMPTY,time,card,draft.fade,draft.volume)
            progress.draw(canvas,time,card.durationMs)
            canvas.restore()
        }
        if(frame.reveal>0f) {
            val offset=1080f*(1-frame.reveal)
            page(index,offset-1080f*frame.swipe,frame.localMs)
            if(frame.swipe>0f && index<draft.cards.lastIndex) page(index+1,1080f*(1-frame.swipe),0L)
        }
        TemplatePainter(context,canvas).picksTitle(draft,frame.titleProgress)
    }
}

@OptIn(UnstableApi::class)
internal class PicksMotionOverlay(private val context:Context,private val draft:TemplateDraft,private val files:List<File>,private val waves:List<WaveSamples>):BitmapOverlay() {
    private val clock=PreviewTimeline(draft.cards.map { it.durationMs })
    private val painter=PicksMotionPainter(context,draft)
    private val cache=linkedMapOf<Int,Bitmap>()
    private val discs=linkedMapOf<Int,Bitmap>()
    private var buffers:Array<Bitmap>?=null
    private val videoReaders=linkedMapOf<Int,CoverVideoFrames>()
    private var slot=0
    private var last=Long.MIN_VALUE
    private fun body(index:Int):Bitmap {
        cache[index]?.let { return it }
        while(cache.size>=2) { val entry=cache.entries.first();entry.value.recycle();cache.remove(entry.key) }
        return requireNotNull(BitmapFactory.decodeFile(files[index].absolutePath)).also { cache[index]=it }
    }
    private fun coverVideo(index:Int,time:Long):Bitmap? {
        val card=draft.cards[index]
        if(card.coverVideo.isBlank())return null
        val reader=videoReaders[index] ?: run {
            while(videoReaders.size>=2) { val entry=videoReaders.entries.first();entry.value.close();videoReaders.remove(entry.key) }
            CoverVideoFrames(context,Uri.parse(card.coverVideo),card.coverVideoMs,startMs=card.coverVideoStartMs).also { videoReaders[index]=it }
        }
        return requireNotNull(reader.frame(time)) { "카드 ${index+1} 동영상 프레임을 읽을 수 없어." }
    }
    private fun disc(index:Int):Bitmap? {
        if(draft.style!=TemplateStyle.VINYL)return null
        discs[index]?.let { return it }
        while(discs.size>=2) { val e=discs.entries.first();e.value.recycle();discs.remove(e.key) }
        return loadVinylDisc(context,draft.cards[index],draft.vinylArt).also { discs[index]=it }
    }
    override fun getBitmap(presentationTimeUs:Long):Bitmap {
        val frames=buffers ?: Array(2) { Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888) }.also { buffers=it }
        if(presentationTimeUs==last)return frames[slot]
        slot=1-slot
        last=presentationTimeUs
        val point=clock.locate(presentationTimeUs/1000L)
        painter.draw(Canvas(frames[slot]),point.index,point.localMs,::body,::coverVideo,::disc){ waves.getOrNull(it) }
        return frames[slot]
    }
    fun close() {
        cache.values.forEach { it.recycle() };cache.clear()
        discs.values.forEach { it.recycle() };discs.clear()
        videoReaders.values.forEach { it.close() };videoReaders.clear()
        buffers?.forEach { it.recycle() };buffers=null
    }
}

internal class DesignProgressPainter(private val draft:TemplateDraft) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    fun draw(canvas:Canvas,time:Long,duration:Long) {
        val w=draft.progressWindow() ?: return
        val tip=w.left+w.width*CoverVideoClock.progress(time,duration)
        val r=w.height/2f
        paint.color=if(draft.style==TemplateStyle.VINYL || draft.style==TemplateStyle.VIDEO_CINEMA)0xffaa9988.toInt() else 0xff626262.toInt()
        canvas.drawRoundRect(w.left,w.top,w.left+w.width,w.top+w.height,r,r,paint)
        paint.color=if(draft.style.isCustom)draft.custom.accent else if(draft.style==TemplateStyle.VINYL)0xff30241e.toInt() else draft.style.accent
        if(tip>w.left) canvas.drawRoundRect(w.left,w.top,tip,w.top+w.height,r,r,paint)
        canvas.drawCircle(tip,w.top+r,8f,paint)
    }
}
internal class SingleVideoMotionPainter(private val context:Context,private val draft:TemplateDraft) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val wave=WavePainter(draft)
    private val progress=DesignProgressPainter(draft)
    fun draw(canvas:Canvas,localMs:Long,body:Bitmap?,samples:WaveSamples?) {
        val frame=draft.motionFrame(0,localMs)
        if(frame.reveal>0f) body?.let {
            paint.alpha=255
            canvas.drawBitmap(it,null,RectF(0f,0f,1080f,1920f),paint)
            val card=draft.waveCard(0)
            if(draft.waveform && card.audio.isNotBlank())wave.draw(canvas,samples ?: WaveSamples.EMPTY,localMs,card,false,1f)
            progress.draw(canvas,localMs,card.durationMs)
        }
        if(frame.reveal<1f) {
            paint.color=draft.motionBackground()
            paint.alpha=((1f-frame.reveal)*255).toInt()
            canvas.drawRect(0f,0f,1080f,1920f,paint)
            paint.alpha=255
        }
        TemplatePainter(context,canvas).picksTitle(draft,frame.titleProgress)
    }
}
@OptIn(UnstableApi::class)
internal class SingleVideoMotionOverlay(context:Context,draft:TemplateDraft,private val body:Bitmap,private val samples:WaveSamples?):BitmapOverlay() {
    private val painter=SingleVideoMotionPainter(context,draft)
    private val frames=Array(2) { Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888) }
    private var slot=0
    private var last=Long.MIN_VALUE
    override fun getBitmap(presentationTimeUs:Long):Bitmap {
        if(last==presentationTimeUs)return frames[slot]
        last=presentationTimeUs;slot=1-slot
        val c=Canvas(frames[slot])
        c.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR)
        painter.draw(c,presentationTimeUs/1000L,body,samples)
        return frames[slot]
    }
    fun close() { frames.forEach { it.recycle() } }
}
