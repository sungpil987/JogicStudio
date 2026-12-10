package com.jogic.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import java.io.File

/** Composes the same title and horizontal page motion for preview and export. */
internal class PicksMotionPainter(private val context:Context,private val draft:TemplateDraft) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val wave=WavePainter(draft)
    private val durations=draft.cards.map { it.durationMs }
    fun draw(canvas:Canvas,index:Int,localMs:Long,body:(Int)->Bitmap?,samples:(Int)->WaveSamples?) {
        val frame=PicksMotion.frame(durations,index,localMs)
        canvas.drawColor(PicksMotion.BACKGROUND)
        fun page(which:Int,x:Float,time:Long) {
            val image=body(which) ?: return
            canvas.save()
            canvas.translate(x,0f)
            canvas.drawBitmap(image,null,RectF(0f,0f,1080f,1920f),paint)
            if(draft.waveform) samples(which)?.let { wave.draw(canvas,it,time,draft.cards[which],draft.fade,draft.volume) }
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
internal class PicksMotionOverlay(context:Context,private val draft:TemplateDraft,private val files:List<File>,private val waves:List<WaveSamples>):BitmapOverlay() {
    private val clock=PreviewTimeline(draft.cards.map { it.durationMs })
    private val painter=PicksMotionPainter(context,draft)
    private val cache=linkedMapOf<Int,Bitmap>()
    private var buffers:Array<Bitmap>?=null
    private var slot=0
    private var last=Long.MIN_VALUE
    private fun body(index:Int):Bitmap {
        cache[index]?.let { return it }
        while(cache.size>=2) { val entry=cache.entries.first();entry.value.recycle();cache.remove(entry.key) }
        return requireNotNull(BitmapFactory.decodeFile(files[index].absolutePath)).also { cache[index]=it }
    }
    override fun getBitmap(presentationTimeUs:Long):Bitmap {
        val frames=buffers ?: Array(2) { Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888) }.also { buffers=it }
        if(presentationTimeUs==last)return frames[slot]
        slot=1-slot
        last=presentationTimeUs
        val point=clock.locate(presentationTimeUs/1000L)
        painter.draw(Canvas(frames[slot]),point.index,point.localMs,::body){ waves.getOrNull(it) }
        return frames[slot]
    }
    fun close() {
        cache.values.forEach { it.recycle() };cache.clear()
        buffers?.forEach { it.recycle() };buffers=null
    }
}
