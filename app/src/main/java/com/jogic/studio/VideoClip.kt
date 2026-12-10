package com.jogic.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import kotlinx.coroutines.Dispatchers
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

/** Map input NDC directly into the safe rectangle of the fixed 1080x1920 output. */
@OptIn(UnstableApi::class)
internal class CenterVideoTransformation(private val percent:Int):MatrixTransformation {
    private val matrix=Matrix()
    override fun configure(inputWidth:Int,inputHeight:Int):Size {
        val fit=VideoGeometry.fit(inputWidth,inputHeight,percent)
        matrix.setScale(fit.width/1080f,fit.height/1920f)
        return Size(1080,1920)
    }
    override fun getMatrix(presentationTimeUs:Long):Matrix = matrix
}

@Composable
internal fun VideoClipPreview(card:TemplateCard,playing:Boolean,onDone:()->Unit,onError:()->Unit) {
    if(card.video.isBlank() || card.videoWidth<=0 || card.videoHeight<=0) return
    val context=LocalContext.current
    val done by rememberUpdatedState(onDone)
    val error by rememberUpdatedState(onError)
    var poster by remember(card.video) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(card.video) {
        poster=withContext(Dispatchers.IO) {
            runCatching {
                val m=MediaMetadataRetriever()
                try {
                    m.setDataSource(context,Uri.parse(card.video))
                    if(Build.VERSION.SDK_INT>=27) {
                        val scale=minOf(1f,720f/maxOf(card.videoWidth,card.videoHeight))
                        m.getScaledFrameAtTime(0L,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            (card.videoWidth*scale).toInt().coerceAtLeast(1),(card.videoHeight*scale).toInt().coerceAtLeast(1))
                    } else m.getFrameAtTime(0L,MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally { m.release() }
            }.getOrNull()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val frameWidth=minOf(maxWidth,maxHeight*(9f/16f))
        val fit=VideoGeometry.fit(card.videoWidth,card.videoHeight,card.videoSize)
        val clipModifier=Modifier.size(frameWidth*(fit.width/1080f),frameWidth*(fit.height/1080f))
        poster?.let { Image(it.asImageBitmap(),contentDescription="동영상 첫 장면",modifier=clipModifier,contentScale=ContentScale.Fit) }
        if(playing) key(card.video) {
            AndroidView(factory={ ctx ->
                VideoView(ctx).apply {
                    setOnPreparedListener { player -> player.isLooping=false; start() }
                    setOnCompletionListener { done() }
                    setOnErrorListener { _,_,_-> error();true }
                    setVideoURI(Uri.parse(card.video))
                }
            },modifier=clipModifier,onReset=null,onRelease={ it.stopPlayback() })
        }
    }
}
