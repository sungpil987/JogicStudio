package com.jogic.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageFormat
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import kotlin.math.max

/** Visual-only square cover videos, looped to the audio card's duration. */
internal object CoverVideoClock {
    fun position(localMs:Long,lengthMs:Long):Long =
        if(lengthMs>0) localMs.coerceAtLeast(0L)%lengthMs else 0L
    fun progress(localMs:Long,cardMs:Long):Float =
        (localMs.toDouble()/cardMs.coerceAtLeast(1)).coerceIn(0.0,1.0).toFloat()
}

/** Forward decoding avoids repeatedly seeking to a keyframe for every exported frame.
 *  The retriever fallback covers devices whose decoder doesn't expose flexible YUV images. */
internal class CoverVideoFrames(private val context:Context,private val uri:Uri,private val lengthMs:Long,private val side:Int=480):AutoCloseable {
    private var extractor:MediaExtractor?=null
    private var codec:MediaCodec?=null
    private var retriever:MediaMetadataRetriever?=null
    private var fallback=false
    private var rotation=0
    private var inputEnded=false
    private var outputEnded=false
    private var lastTarget=-1L
    private var lastPts=-1L
    private var latest:Bitmap?=null
    private val pixels=IntArray(side*side)
    private val info=MediaCodec.BufferInfo()

    private fun openDecoder() {
        val e=MediaExtractor()
        extractor=e
        e.setDataSource(context,uri,null)
        val track=(0 until e.trackCount).first { e.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true }
        val f=e.getTrackFormat(track)
        rotation=if(f.containsKey(MediaFormat.KEY_ROTATION)) f.getInteger(MediaFormat.KEY_ROTATION) else 0
        val mime=requireNotNull(f.getString(MediaFormat.KEY_MIME))
        e.selectTrack(track)
        val c=MediaCodec.createDecoderByType(mime)
        codec=c
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        if(f.containsKey(MediaFormat.KEY_ROTATION)) f.setInteger(MediaFormat.KEY_ROTATION,0)
        c.configure(f,null,null,0)
        c.start()
    }
    private fun reset(target:Long) {
        val e=requireNotNull(extractor)
        val c=requireNotNull(codec)
        c.flush()
        e.seekTo(target,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        inputEnded=false;outputEnded=false;lastPts=-1L
    }
    fun frame(localMs:Long):Bitmap? {
        val target=CoverVideoClock.position(localMs,lengthMs)*1000L
        if(fallback) return fallbackFrame(target)
        return try {
            if(codec==null) { openDecoder();if(target>0)reset(target) }
            if(lastTarget>=0 && (target<lastTarget || target-lastTarget>750000L)) reset(target)
            lastTarget=target
            if(lastPts>=target || outputEnded) return latest
            val c=requireNotNull(codec)
            val e=requireNotNull(extractor)
            val deadline=SystemClock.elapsedRealtime()+5000
            while(!outputEnded && lastPts<target) {
                check(SystemClock.elapsedRealtime()<deadline) { "동영상 프레임을 읽을 수 없어." }
                if(!inputEnded) {
                    val i=c.dequeueInputBuffer(2000)
                    if(i>=0) {
                        val b=requireNotNull(c.getInputBuffer(i));b.clear()
                        val n=e.readSampleData(b,0)
                        if(n<0) { c.queueInputBuffer(i,0,0,0L,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnded=true }
                        else { c.queueInputBuffer(i,0,n,e.sampleTime,0);e.advance() }
                    }
                }
                val output=c.dequeueOutputBuffer(info,2000)
                if(output>=0) {
                    try {
                        if(info.size>0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0) {
                            val pts=info.presentationTimeUs
                            // Skip RGB conversion for frames well before the requested time.
                            if(pts>=target || latest==null || target-pts<=50000L) {
                                val image=requireNotNull(c.getOutputImage(output))
                                image.use { decodeSquare(it) }
                            }
                            lastPts=pts
                        }
                        outputEnded=(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0
                    } finally { c.releaseOutputBuffer(output,false) }
                }
            }
            latest
        } catch(e:Exception) {
            releaseDecoder()
            fallback=true
            lastTarget=-1L
            fallbackFrame(target)
        }
    }
    private fun decodeSquare(image:Image) {
        require(image.format==ImageFormat.YUV_420_888 && image.planes.size>=3)
        val crop=image.cropRect
        val square=minOf(crop.width(),crop.height())
        val left=crop.left+(crop.width()-square)/2
        val top=crop.top+(crop.height()-square)/2
        val yp=image.planes[0];val up=image.planes[1];val vp=image.planes[2]
        val yb=yp.buffer;val ub=up.buffer;val vb=vp.buffer
        fun at(p:Image.Plane,b:java.nio.ByteBuffer,x:Int,y:Int)=b.get(b.position()+y*p.rowStride+x*p.pixelStride).toInt() and 255
        for(y in 0 until side) for(x in 0 until side) {
            val a=x*square/side;val b=y*square/side
            val sx=left+when(rotation) {90->b;180->square-1-a;270->square-1-b;else->a}
            val sy=top+when(rotation) {90->square-1-a;180->square-1-b;270->a;else->b}
            val l=max(0,at(yp,yb,sx,sy)-16)*298
            val u=at(up,ub,sx/2,sy/2)-128
            val v=at(vp,vb,sx/2,sy/2)-128
            val r=((l+409*v+128) shr 8).coerceIn(0,255)
            val g=((l-100*u-208*v+128) shr 8).coerceIn(0,255)
            val blue=((l+516*u+128) shr 8).coerceIn(0,255)
            pixels[y*side+x]=0xff000000.toInt() or (r shl 16) or (g shl 8) or blue
        }
        // Immutable frames may still be drawn by Compose while the decoder advances.
        latest=Bitmap.createBitmap(pixels,side,side,Bitmap.Config.ARGB_8888)
    }
    private fun fallbackFrame(target:Long):Bitmap? {
        if(lastTarget==target && latest!=null) return latest
        lastTarget=target
        val m=retriever ?: MediaMetadataRetriever().also { it.setDataSource(context,uri);retriever=it }
        val source=if(Build.VERSION.SDK_INT>=27) {
            val w=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?:side
            val h=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?:side
            val scale=minOf(1f,side*2f/max(w,h).coerceAtLeast(1))
            m.getScaledFrameAtTime(target,MediaMetadataRetriever.OPTION_CLOSEST,(w*scale).toInt().coerceAtLeast(1),(h*scale).toInt().coerceAtLeast(1))
        } else m.getFrameAtTime(target,MediaMetadataRetriever.OPTION_CLOSEST)
        if(source!=null) {
            val n=minOf(source.width,source.height)
            val x=(source.width-n)/2;val y=(source.height-n)/2
            latest=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888).also {
                Canvas(it).drawBitmap(source,Rect(x,y,x+n,y+n),RectF(0f,0f,side.toFloat(),side.toFloat()),Paint(Paint.FILTER_BITMAP_FLAG))
            }
            source.recycle()
        }
        return latest
    }
    private fun releaseDecoder() {
        codec?.let { runCatching { it.stop() };runCatching { it.release() } };codec=null
        extractor?.let { runCatching { it.release() } };extractor=null
    }
    override fun close() { releaseDecoder();retriever?.release();retriever=null;latest=null }
}
