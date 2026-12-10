package com.jogic.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal data class VideoInfo(val width:Int,val height:Int,val durationMs:Long,val hasAudio:Boolean)
internal fun videoInfo(context:Context,uri:Uri):VideoInfo {
    val m=MediaMetadataRetriever()
    try {
        m.setDataSource(context,uri)
        require(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)=="yes") { "동영상 파일을 골라줘." }
        fun number(key:Int)=m.extractMetadata(key)?.toIntOrNull()?:0
        val w=number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        val h=number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        val r=number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
        val duration=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L
        require(w>0 && h>0 && duration in 1000..MAX_VIDEO_MS) { "1초~3분 길이의 동영상을 골라줘." }
        val rotated=r==90||r==270
        return VideoInfo(if(rotated)h else w,if(rotated)w else h,duration,
            m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes")
    } finally { m.release() }
}

/** Zoom around the center; the opaque template overlay masks all pixels outside the safe window. */
@OptIn(UnstableApi::class)
internal class CenterVideoTransformation(private val percent:Int,private val window:VideoGeometry.Window=VideoGeometry.DEFAULT):MatrixTransformation {
    private val matrix=Matrix()
    override fun configure(inputWidth:Int,inputHeight:Int):Size {
        val fit=VideoGeometry.fit(inputWidth,inputHeight,percent,window)
        matrix.setScale(fit.width/1080f,fit.height/1920f)
        matrix.postTranslate(window.ndcX,window.ndcY)
        return Size(1080,1920)
    }
    override fun getMatrix(presentationTimeUs:Long):Matrix = matrix
}

@Composable
internal fun VideoClipPreview(card:TemplateCard,window:VideoGeometry.Window,playing:Boolean,positionMs:Long,startMs:Long,generation:Int,onPosition:(Long)->Unit,onDone:()->Unit,onError:()->Unit) {
    if(card.video.isBlank() || card.videoWidth<=0 || card.videoHeight<=0) return
    val context=LocalContext.current
    val position by rememberUpdatedState(onPosition)
    val done by rememberUpdatedState(onDone)
    val error by rememberUpdatedState(onError)
    var poster by remember(card.video) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(card.video,card.videoTrimStartMs,if(playing) null else positionMs) {
        if(playing) return@LaunchedEffect
        delay(80)
        val frameUs=(card.videoTrimStartMs+positionMs.coerceIn(0L,(card.durationMs-1).coerceAtLeast(0L)))*1000
        poster=withContext(Dispatchers.IO) {
            runCatching {
                val m=MediaMetadataRetriever()
                try {
                    m.setDataSource(context,Uri.parse(card.video))
                    if(Build.VERSION.SDK_INT>=27) {
                        val scale=minOf(1f,720f/maxOf(card.videoWidth,card.videoHeight))
                        m.getScaledFrameAtTime(frameUs,MediaMetadataRetriever.OPTION_CLOSEST,
                            (card.videoWidth*scale).toInt().coerceAtLeast(1),(card.videoHeight*scale).toInt().coerceAtLeast(1))
                    } else m.getFrameAtTime(frameUs,MediaMetadataRetriever.OPTION_CLOSEST)
                } finally { m.release() }
            }.getOrNull()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val frameWidth=minOf(maxWidth,maxHeight*(9f/16f))
        val fit=VideoGeometry.fit(card.videoWidth,card.videoHeight,card.videoSize,window)
        val viewport=Modifier.offset(x=frameWidth*((window.centerX-540f)/1080f),y=frameWidth*((window.centerY-960f)/1080f))
            .size(frameWidth*(window.width/1080f),frameWidth*(window.height/1080f)).clipToBounds().background(Color.Black)
        // Both the still and live video use the same center-crop viewport.
        Box(viewport,contentAlignment=Alignment.Center) {
            poster?.let { bitmap ->
                Canvas(Modifier.fillMaxSize()) {
                    val w=(size.width*fit.width/window.width).roundToInt().coerceAtLeast(1)
                    val h=(size.height*fit.height/window.height).roundToInt().coerceAtLeast(1)
                    clipRect {
                        drawImage(bitmap.asImageBitmap(),dstOffset=IntOffset(((size.width-w)/2f).roundToInt(),((size.height-h)/2f).roundToInt()),
                            dstSize=IntSize(w,h))
                    }
                }
            }
            if(playing) key(card.video,generation) {
                AndroidView(factory={ ctx ->
                    CroppedVideoView(ctx,Uri.parse(card.video),fit.width/window.width,fit.height/window.height,
                        card.videoTrimStartMs+startMs,card.videoTrimStartMs,card.durationMs,{ position(it) },{ done() },{ error() })
                },modifier=Modifier.fillMaxSize(),update={ view ->
                    view.setZoom(fit.width/window.width,fit.height/window.height)
                },onReset=null,onRelease={ it.releaseVideo() })
            }
        }
    }
}

/** A TextureView is clipped by its own viewport (unlike a SurfaceView). */
private class CroppedVideoView(
    context:Context,private val uri:Uri,private var sx:Float,private var sy:Float,
    private val startMs:Long,private val trimStartMs:Long,private val trimDurationMs:Long,private val position:(Long)->Unit,private val done:()->Unit,private val failed:()->Unit
):TextureView(context),TextureView.SurfaceTextureListener {
    private var player:MediaPlayer?=null
    private var surface:Surface?=null
    private val handler=Handler(Looper.getMainLooper())
    private val tick=object:Runnable {
        override fun run() {
            val p=player ?: return
            try {
                val local=(p.currentPosition.toLong()-trimStartMs).coerceIn(0L,trimDurationMs)
                position(local)
                if(local>=trimDurationMs) { p.pause();done();return }
                if(player===p) handler.postDelayed(this,50)
            } catch(e:Exception) { if(player===p) failed() }
        }
    }
    private fun begin(p:MediaPlayer) {
        if(player!==p) return
        p.start()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }
    init { surfaceTextureListener=this }
    fun setZoom(x:Float,y:Float) {
        sx=x;sy=y
        if(width>0 && height>0) setTransform(Matrix().apply { setScale(sx,sy,width/2f,height/2f) })
    }
    override fun onSurfaceTextureAvailable(texture:SurfaceTexture,w:Int,h:Int) {
        setZoom(sx,sy)
        try {
            val target=Surface(texture)
            surface=target
            val p=MediaPlayer()
            player=p
            p.setDataSource(context,uri)
            p.setSurface(target)
            p.setOnPreparedListener { mp ->
                if(player===mp) {
                    val seek=startMs.coerceIn(0L,(mp.duration.toLong()-1).coerceAtLeast(0L))
                    if(seek>0L) mp.seekTo(seek,MediaPlayer.SEEK_CLOSEST) else begin(mp)
                }
            }
            p.setOnSeekCompleteListener { begin(it) }
            p.setOnCompletionListener { if(player===it) { handler.removeCallbacks(tick);done() } }
            p.setOnErrorListener { mp,_,_-> if(player===mp) { handler.removeCallbacks(tick);failed() };true }
            p.prepareAsync()
        } catch(e:Exception) { releaseVideo();failed() }
    }
    override fun onSurfaceTextureSizeChanged(texture:SurfaceTexture,w:Int,h:Int) { setZoom(sx,sy) }
    override fun onSurfaceTextureUpdated(texture:SurfaceTexture) {}
    override fun onSurfaceTextureDestroyed(texture:SurfaceTexture):Boolean { releaseVideo();return true }
    fun releaseVideo() {
        handler.removeCallbacks(tick)
        val p=player;player=null
        p?.release()
        surface?.release();surface=null
    }
}
