package com.jogic.studio

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.collect
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToLong

@Composable
internal fun TemplateStudio() {
    val context=LocalContext.current
    val store=remember { TemplateStore(context) }
    var drafts by remember { mutableStateOf(store.load()) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    val current=drafts.find { it.id==selected }
    fun save(d:TemplateDraft) {
        drafts=listOf(d)+drafts.filterNot { it.id==d.id }
        store.save(drafts)
    }
    Scaffold(contentWindowInsets=WindowInsets.safeDrawing) { padding ->
        if(current!=null) key(current.id) {
            TemplateEditor(current,::save,{selected=null},Modifier.padding(padding).consumeWindowInsets(padding))
        } else Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Text("JOGIC.",fontSize=45.sp,fontWeight=FontWeight.Black,letterSpacing=(-2).sp)
            Text("TEMPLATE STUDIO",fontSize=15.sp,fontWeight=FontWeight.Bold,color=Muted,letterSpacing=2.sp)
            Text("음악 또는 동영상 디자인을 고르고 글과 미디어를 바꿔.",color=Muted)
            listOf(false,true).forEach { video ->
            Text(if(video) "동영상 디자인" else "음원 디자인",fontWeight=FontWeight.Bold,fontSize=20.sp)
            TemplateStyle.entries.filter { it.availableForNew && it.isVideo==video }.chunked(2).forEach { row ->
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    row.forEach { style ->
                        key(style) {
                            val sample=remember(style) { sampleDraft(style) }
                            Card(onClick={
                                val d=TemplateDraft(style=style,title="",episode=(drafts.count { it.style==style }+1).toString().padStart(3,'0'))
                                save(d);selected=d.id
                            },modifier=Modifier.weight(1f),shape=RoundedCornerShape(12.dp)) {
                                Column(Modifier.padding(9.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    TemplateImage(sample,0,Modifier.fillMaxWidth().aspectRatio(9f/16))
                                    Text(if(style==TemplateStyle.VINYL_PICKS)"VINYL PICKS" else style.name,fontWeight=FontWeight.Black,color=Color(style.accent))
                                    Text(style.label,fontSize=13.sp,fontWeight=FontWeight.Bold)
                                    Text(style.description,fontSize=11.sp,color=Muted)
                                }
                            }
                        }
                    }
                    if(row.size==1) Spacer(Modifier.weight(1f))
                }
            }
            }
            HorizontalDivider()
            Text("내 프로젝트  ·  ${drafts.size}",fontWeight=FontWeight.Bold,fontSize=20.sp)
            if(drafts.isEmpty()) Text("새 템플릿을 고르면 자동 저장돼.",color=Muted)
            drafts.forEach { d ->
                Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(10.dp)).padding(10.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(d.title.ifBlank { if(d.style==TemplateStyle.COLLECTION)d.slotValue(0,TextSlot.TITLE) else "제목 없는 ${d.style.name}" },fontWeight=FontWeight.Bold)
                        Text(if(d.style==TemplateStyle.COLLECTION)"COLLECTION · ${d.collection.range(d.cards.size)} · ${templateSeconds(d.totalMs)}초" else "${d.style.name} · ${templateSeconds(d.totalMs)}초",fontSize=12.sp,color=Muted)
                        if(d.style==TemplateStyle.COLLECTION && d.collection.canAppend(d.cards.size)) {
                            TextButton(onClick={
                                d.nextCollectionPart(java.util.UUID.randomUUID().toString(),(drafts.count { it.style==d.style }+1).toString().padStart(3,'0'))?.let { next->save(next);selected=next.id }
                            },contentPadding=PaddingValues(0.dp)) { Text("다음 편 만들기",fontSize=12.sp) }
                        }
                    }
                    TextButton(onClick={
                        val copy=d.copy(id=java.util.UUID.randomUUID().toString(),episode=(drafts.count { it.style==d.style }+1).toString().padStart(3,'0'))
                        save(copy);selected=copy.id
                    }) { Text("복제") }
                    TextButton(onClick={selected=d.id}) { Text("열기") }
                    TextButton(onClick={deleteId=d.id}) { Text("삭제",color=Muted) }
                }
            }
        }
    }
    if(deleteId!=null) AlertDialog(onDismissRequest={deleteId=null},title={Text("프로젝트 삭제?")},
        text={Text("이 템플릿의 편집 내용만 삭제돼. 원본 음악과 이미지는 그대로야.")},
        confirmButton={TextButton(onClick={drafts=drafts.filterNot { it.id==deleteId };store.save(drafts);deleteId=null}) { Text("삭제") }},
        dismissButton={TextButton(onClick={deleteId=null}) { Text("취소") }})
}
private fun sampleDraft(style:TemplateStyle):TemplateDraft {
    val d=TemplateDraft(style=style,title=when(style) {
        TemplateStyle.PICKS,TemplateStyle.VINYL_PICKS->"BEST BEATS."
        TemplateStyle.COLLECTION->"명곡 100곡 모으기"
        TemplateStyle.DECODED->"WHITE FERRARI"
        TemplateStyle.ARCHIVE->"MASK & MUSIC"
        TemplateStyle.VS->"WHICH ONE?"
        TemplateStyle.VINYL->"ON THE RECORD"
        TemplateStyle.NIGHT->"AFTER MIDNIGHT"
        TemplateStyle.TAPE->"HIDDEN GEMS"
        TemplateStyle.CHART->"TOP 3 TRACKS"
        TemplateStyle.CUSTOM->"YOUR DESIGN"
        TemplateStyle.VIDEO->"ON SCREEN"
        TemplateStyle.VIDEO_CINEMA->"MUSIC IN FRAME"
        TemplateStyle.VIDEO_CUSTOM->"YOUR VIDEO"
    })
    return d.copy(cards=d.cards.mapIndexed { i,c -> c.copy(title=when(style) {
        TemplateStyle.PICKS,TemplateStyle.VINYL_PICKS->"R.I.P."
        TemplateStyle.COLLECTION->"TRACK NAME"
        TemplateStyle.DECODED->"WHITE FERRARI"
        TemplateStyle.ARCHIVE->"MF DOOM"
        TemplateStyle.VS->if(i==0) "ALBUM A" else "ALBUM B"
        TemplateStyle.VINYL->"RECORD OF THE DAY"
        TemplateStyle.NIGHT->"LATE NIGHT DRIVE"
        TemplateStyle.TAPE->"UNDERRATED"
        TemplateStyle.CHART->"TRACK ${i+1}"
        TemplateStyle.CUSTOM->"TRACK NAME"
        TemplateStyle.VIDEO,TemplateStyle.VIDEO_CINEMA,TemplateStyle.VIDEO_CUSTOM->"VIDEO TITLE"
    },artist=if(style==TemplateStyle.DECODED) "FRANK OCEAN" else "JOGIC",detail=if(style==TemplateStyle.DECODED) "어떤 음악은 추억처럼 느껴진다." else "") })
}
@Composable
internal fun TemplateImage(draft:TemplateDraft,index:Int,modifier:Modifier=Modifier,renderWidth:Int=450,playheadMs:Long?=null,videoPlaying:Boolean=false,videoStartMs:Long=0L,videoGeneration:Int=0,onVideoPosition:(Long)->Unit={},onVideoDone:()->Unit={},onVideoError:()->Unit={}) {
    if(draft.style.usesPageMotion) {
        PicksMotionPreview(draft,index,playheadMs ?: if(index==0) PicksMotion.introEnd(draft.cards[0].durationMs) else 0L,modifier,renderWidth)
        return
    }
    if(draft.style.isVideo && draft.style.usesDesignMotion) {
        VideoMotionPreview(draft,modifier,renderWidth,playheadMs ?: PicksMotion.introEnd(draft.cards[0].durationMs),videoPlaying,videoStartMs,videoGeneration,onVideoPosition,onVideoDone,onVideoError)
        return
    }
    val context=LocalContext.current
    val card=draft.cards[index]
    val customVideo=draft.style==TemplateStyle.VIDEO_CUSTOM && card.video.isNotBlank()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(draft,index,renderWidth) {
        delay(90)
        bitmap = withContext(Dispatchers.IO) { runCatching { renderTemplate(context,draft,index,renderWidth,videoOverlay=customVideo) }.getOrNull() }
    }
    var wave by remember(card.audio,card.startMs,card.durationMs,draft.waveform) { mutableStateOf<WaveSamples?>(null) }
    LaunchedEffect(card.audio,card.startMs,card.durationMs,draft.waveform) {
        if(draft.waveform && card.audio.isNotBlank()) {
            try { wave=withContext(Dispatchers.IO) { WaveAnalyzer.read(context,card) } }
            catch(e:CancellationException) { throw e }
            catch(_:Exception) { wave=null }
        }
    }
    var disc by remember(draft.style,card.cover,draft.vinylArt) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(draft.style,card.cover,draft.vinylArt) {
        if(draft.style==TemplateStyle.VINYL) {
            disc=withContext(Dispatchers.IO) { runCatching { loadVinylDisc(context,card,draft.vinylArt) }.getOrNull() }
        }
    }
    val vinylPainter=remember(draft.vinylSleeve) { VinylDiscPainter(draft.vinylSleeve) }
    val painter=remember(draft.style,draft.custom,draft.waveColor) { WavePainter(draft) }
    Box(modifier.background(Color(0xff1b1b1b)),contentAlignment=Alignment.Center) {
        if(customVideo) VideoClipPreview(card,VideoGeometry.window(draft),videoPlaying,playheadMs ?: 0L,videoStartMs,videoGeneration,onVideoPosition,onVideoDone,onVideoError)
        bitmap?.let { Image(it.asImageBitmap(),contentDescription="템플릿 영상 미리보기",modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Fit) }
            ?: Text("미리보기",color=Muted,fontSize=12.sp)
        if(draft.style.isVideo && !customVideo) VideoClipPreview(card,VideoGeometry.window(draft),videoPlaying,playheadMs ?: 0L,videoStartMs,videoGeneration,onVideoPosition,onVideoDone,onVideoError)
        if(bitmap!=null && (disc!=null || (draft.waveform && wave!=null))) Canvas(Modifier.fillMaxSize()) {
            val c=drawContext.canvas.nativeCanvas
            val scale=minOf(size.width/1080f,size.height/1920f)
            c.save()
            c.translate((size.width-1080f*scale)/2f,(size.height-1920f*scale)/2f)
            c.scale(scale,scale)
            disc?.let { vinylPainter.draw(c,it,playheadMs ?: 0L) }
            if(draft.waveform) wave?.let { painter.draw(c,it,playheadMs ?: minOf(1200L,card.durationMs/2),card,draft.fade,draft.volume) }
            c.restore()
        }
    }
}
@Composable
private fun PicksMotionPreview(draft:TemplateDraft,index:Int,localMs:Long,modifier:Modifier,renderWidth:Int) {
    val context=LocalContext.current
    val width=renderWidth.coerceAtMost(720)
    var bodies by remember(draft,width) { mutableStateOf<Map<Int,Bitmap?>>(emptyMap()) }
    val audioKeys=draft.cards.map { Triple(it.audio,it.startMs,it.durationMs) }
    val videoKeys=draft.cards.map { Triple(it.coverVideo,it.coverVideoMs,it.coverVideoStartMs) }
    var waves by remember(audioKeys,draft.waveform) { mutableStateOf<Map<Int,WaveSamples>>(emptyMap()) }
    var videos by remember(videoKeys) { mutableStateOf<Map<Int,Bitmap>>(emptyMap()) }
    val currentIndex by rememberUpdatedState(index)
    val currentTime by rememberUpdatedState(localMs)
    val neighbors=draft.previewCardIndices(index)
    LaunchedEffect(draft,width,index) {
        bodies=bodies.filterKeys { it in neighbors }
        for(n in neighbors) if(n !in bodies) {
            val image=withContext(Dispatchers.IO) { runCatching { renderTemplate(context,draft,n,width,picksBodyOnly=true) }.getOrNull() }
            bodies=bodies+(n to image)
        }
    }
    LaunchedEffect(audioKeys,draft.waveform,index) {
        if(draft.waveform) {
            waves=waves.filterKeys { it in neighbors }
            for(n in neighbors) if(n !in waves) {
                try {
                    val samples=withContext(Dispatchers.IO) { WaveAnalyzer.read(context,draft.cards[n]) }
                    waves=waves+(n to samples)
                } catch(e:CancellationException) { throw e }
                catch(_:Exception) { waves=waves+(n to WaveSamples.EMPTY) }
            }
        }
    }
    LaunchedEffect(videoKeys) {
        if(videoKeys.none { it.first.isNotBlank() }) return@LaunchedEffect
        val readers=mutableMapOf<Int,CoverVideoFrames>()
        try {
            snapshotFlow { currentIndex to (currentTime/66L*66L) }.conflate().collect { (n,ms) ->
                val frames=withContext(Dispatchers.IO) {
                    val needed=(if(draft.style==TemplateStyle.VS)videoKeys.indices.toList() else listOf(n,n+1)).filter { it in videoKeys.indices && videoKeys[it].first.isNotBlank() }
                    readers.keys.filter { it !in needed }.forEach { readers.remove(it)?.close() }
                    needed.mapNotNull { which ->
                        val (uri,length,start)=videoKeys[which]
                        val reader=readers.getOrPut(which) { CoverVideoFrames(context,Uri.parse(uri),length,360,start) }
                        val frame=runCatching { reader.frame(if(which==n)ms else 0L) }.getOrNull()
                        frame?.let { which to it }
                    }.toMap()
                }
                videos=frames
            }
        } finally {
            withContext(NonCancellable+Dispatchers.IO) { readers.values.forEach { it.close() } }
        }
    }
    val discKeys=draft.cards.map { it.cover }
    var discs by remember(discKeys,draft.vinylArt,draft.style) { mutableStateOf<Map<Int,Bitmap?>>(emptyMap()) }
    LaunchedEffect(discKeys,draft.vinylArt,draft.style,index) {
        if(draft.style.hasVinylDisc) {
            discs=discs.filterKeys { it in neighbors }
            for(n in neighbors) if(n !in discs) {
                val image=withContext(Dispatchers.IO) { runCatching { loadVinylDisc(context,draft.cards[n],draft.vinylArt) }.getOrNull() }
                discs=discs+(n to image)
            }
        }
    }
    val painter=remember(draft) { PicksMotionPainter(context,draft) }
    Box(modifier.background(Color(draft.motionBackground())),contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c=drawContext.canvas.nativeCanvas
            val scale=minOf(size.width/1080f,size.height/1920f)
            c.save()
            c.translate((size.width-1080f*scale)/2f,(size.height-1920f*scale)/2f)
            c.scale(scale,scale)
            c.clipRect(0f,0f,1080f,1920f)
            painter.draw(c,index,localMs,{ bodies[it] },{ n,_->videos[n] },{ discs[it] }) { waves[it] }
            c.restore()
        }
    }
}

@Composable
private fun VideoMotionPreview(draft:TemplateDraft,modifier:Modifier,renderWidth:Int,localMs:Long,playing:Boolean,startMs:Long,generation:Int,onPosition:(Long)->Unit,onDone:()->Unit,onError:()->Unit) {
    val context=LocalContext.current
    val card=draft.cards[0]
    var body by remember(draft,renderWidth) { mutableStateOf<Bitmap?>(null) }
    var samples by remember(card.video,card.videoTrimStartMs,card.durationMs,draft.waveform) { mutableStateOf<WaveSamples?>(null) }
    LaunchedEffect(draft,renderWidth) {
        body=withContext(Dispatchers.IO) { runCatching { renderTemplate(context,draft,0,renderWidth,videoOverlay=card.video.isNotBlank(),picksBodyOnly=true) }.getOrNull() }
    }
    LaunchedEffect(card.video,card.videoTrimStartMs,card.durationMs,draft.waveform) {
        if(draft.waveform && card.videoHasAudio)try {
            delay(180)
            samples=withContext(Dispatchers.IO) { WaveAnalyzer.read(context,draft.waveCard(0)) }
        } catch(e:CancellationException) { throw e } catch(_:Exception) { samples=WaveSamples.EMPTY }
    }
    val painter=remember(draft) { SingleVideoMotionPainter(context,draft) }
    Box(modifier.background(Color(draft.motionBackground())),contentAlignment=Alignment.Center) {
        if(card.video.isNotBlank()) VideoClipPreview(card,VideoGeometry.window(draft),playing,localMs,startMs,generation,onPosition,onDone,onError)
        Canvas(Modifier.fillMaxSize()) {
            val c=drawContext.canvas.nativeCanvas
            val scale=minOf(size.width/1080f,size.height/1920f)
            c.save()
            c.translate((size.width-1080f*scale)/2f,(size.height-1920f*scale)/2f)
            c.scale(scale,scale);c.clipRect(0f,0f,1080f,1920f)
            painter.draw(c,localMs,body,samples);c.restore()
        }
    }
}

private fun templateSeconds(ms:Long):String = if(ms%1000L==0L) (ms/1000).toString() else String.format(java.util.Locale.US,"%.1f",ms/1000f)

@Composable
private fun IndicatorPlacementControls(draft:TemplateDraft,enabled:Boolean,onChange:(CustomLayer,LayerBox?)->Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(CustomLayer.WAVE) }
    OutlinedButton(onClick={expanded=!expanded},enabled=enabled,modifier=Modifier.fillMaxWidth()) {
        Text(if(expanded)"파형 · 재생바 위치 설정 접기" else "파형 · 재생바 위치 설정")
    }
    if(!expanded)return
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        listOf(CustomLayer.WAVE,CustomLayer.PROGRESS).forEach { layer ->
            FilterChip(selected=selected==layer,onClick={selected=layer},label={Text(layer.label)},enabled=enabled)
        }
    }
    val box=draft.indicatorBox(selected)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text("${selected.label} 표시",Modifier.weight(1f))
        Switch(checked=box.visible,onCheckedChange={onChange(selected,box.copy(visible=it))},enabled=enabled)
    }
    Text("좌우 위치 · 왼쪽 ${box.x}% / 오른쪽 ${100-box.x-box.w}%",fontSize=13.sp)
    Slider(value=box.x.toFloat(),onValueChange={onChange(selected,box.copy(x=it.roundToLong().toInt()))},
        valueRange=0f..(100-box.w).coerceAtLeast(1).toFloat(),enabled=enabled&&box.w<100)
    Text("상하 위치 · 위 ${box.y}%",fontSize=13.sp)
    Slider(value=box.y.toFloat(),onValueChange={onChange(selected,box.copy(y=it.roundToLong().toInt()))},
        valueRange=0f..(100-box.h).coerceAtLeast(1).toFloat(),enabled=enabled&&box.h<100)
    Text("가로 길이 · ${box.w}%",fontSize=13.sp)
    Slider(value=box.w.toFloat(),onValueChange={val width=it.roundToLong().toInt()
        onChange(selected,box.copy(x=(box.x+(box.w-width)/2f).roundToLong().toInt(),w=width).fit())},
        valueRange=5f..100f,enabled=enabled)
    if(selected==CustomLayer.WAVE) {
        Text("파형 높이 · ${box.h}%",fontSize=13.sp)
        Slider(value=box.h.toFloat().coerceIn(2f,30f),onValueChange={onChange(selected,box.copy(h=it.roundToLong().toInt()).fit())},
            valueRange=2f..30f,enabled=enabled)
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick={onChange(selected,box.copy(x=(100-box.w)/2))},enabled=enabled,modifier=Modifier.weight(1f)) { Text("가로 중앙") }
        OutlinedButton(onClick={onChange(selected,null)},enabled=enabled,modifier=Modifier.weight(1f)) { Text("기본 배치") }
    }
    Text("기본 파형은 재생바 바로 위에 따라가고, 따로 움직이면 선택한 위치에 고정돼.",color=Muted,fontSize=12.sp)
}
@Composable
private fun MediaAreaControls(draft:TemplateDraft,index:Int,enabled:Boolean,onArea:(MediaArea?)->Unit,onFull:()->Unit) {
    val area=draft.mediaControlArea(index)
    Text(if(draft.style.isVideo)"영상 영역 크기" else "앨범 커버 / 영상 영역 크기",fontWeight=FontWeight.Bold)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text("비율 유지 · 크기",Modifier.weight(1f),fontSize=13.sp)
        Text("${area.uniformSize}%",color=Lime,fontWeight=FontWeight.Bold)
    }
    Slider(value=area.uniformSize.toFloat().coerceIn(area.minUniformSize.toFloat(),100f),
        onValueChange={onArea(area.resizeUniform(it.roundToLong().toInt()))},
        valueRange=area.minUniformSize.coerceAtMost(99).toFloat()..100f,enabled=enabled&&area.minUniformSize<100)
    val horizontalSpace=(100-area.width).toFloat()
    val verticalSpace=(100-area.height).toFloat()
    Text("좌우 위치 · 왼쪽 ${area.x.roundToLong()}% / 오른쪽 ${area.rightMargin.roundToLong()}%",fontSize=13.sp)
    Slider(value=area.rightMargin.coerceIn(0f,horizontalSpace),onValueChange={onArea(area.move(x=horizontalSpace-it))},
        valueRange=0f..horizontalSpace.coerceAtLeast(1f),enabled=enabled&&horizontalSpace>0f)
    Text("상하 위치 · 위 ${area.y.roundToLong()}% / 아래 ${area.bottomMargin.roundToLong()}%",fontSize=13.sp)
    Slider(value=area.y.coerceIn(0f,verticalSpace),onValueChange={onArea(area.move(y=it))},
        valueRange=0f..verticalSpace.coerceAtLeast(1f),enabled=enabled&&verticalSpace>0f)
    OutlinedButton(onClick={onArea(area.centered())},enabled=enabled,modifier=Modifier.fillMaxWidth()) { Text("화면 정중앙에 맞추기") }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick=onFull,enabled=enabled,modifier=Modifier.weight(1f)) { Text("화면 꽉 채우기") }
        OutlinedButton(onClick={onArea(null)},enabled=enabled,modifier=Modifier.weight(1f)) { Text("기본 크기") }
    }
    Text("원래 비율을 유지하면서 중심 기준으로 확대·축소돼. 전체 화면 채우기는 별도로 선택할 수 있어.",color=Muted,fontSize=12.sp)
}
@Composable
private fun VideoZoomControls(percent:Int,enabled:Boolean,onZoom:(Int)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text("영상 확대·축소",Modifier.weight(1f),fontWeight=FontWeight.Bold)
        Text("${percent}%",color=Lime,fontWeight=FontWeight.Bold)
    }
    Slider(value=percent.toFloat(),onValueChange={onZoom(it.roundToLong().toInt().coerceIn(VideoGeometry.MIN_ZOOM,VideoGeometry.MAX_ZOOM))},
        valueRange=VideoGeometry.MIN_ZOOM.toFloat()..VideoGeometry.MAX_ZOOM.toFloat(),enabled=enabled)
    Text("100%는 영역 꽉 채움 · 확대 시 잘림 · 축소 시 여백 · 글씨는 그대로",color=Muted,fontSize=12.sp)
    TextButton(onClick={onZoom(100)},enabled=enabled) { Text("기본 크기로") }
}
@Composable
private fun VideoStartControls(uri:String,sourceMs:Long,startMs:Long,enabled:Boolean,onStart:(Long)->Unit) {
    val context=LocalContext.current
    var poster by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri,startMs) {
        delay(120)
        poster=withContext(Dispatchers.IO) {
            runCatching {
                val m=android.media.MediaMetadataRetriever()
                try {
                    m.setDataSource(context,Uri.parse(uri))
                    if(Build.VERSION.SDK_INT>=27) {
                        val rawW=m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 360
                        val rawH=m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 360
                        val rotation=m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                        val w=if(rotation==90 || rotation==270)rawH else rawW
                        val h=if(rotation==90 || rotation==270)rawW else rawH
                        val scale=minOf(1f,360f/maxOf(w,h).coerceAtLeast(1))
                        m.getScaledFrameAtTime(startMs*1000L,android.media.MediaMetadataRetriever.OPTION_CLOSEST,
                            (w*scale).toInt().coerceAtLeast(1),(h*scale).toInt().coerceAtLeast(1))
                    } else m.getFrameAtTime(startMs*1000L,android.media.MediaMetadataRetriever.OPTION_CLOSEST)
                } finally { m.release() }
            }.getOrNull()
        }
    }
    val maxStart=VideoTrim.maxStart(sourceMs)
    Text("영상 시작 위치: ${templateSeconds(startMs)}초 / ${templateSeconds(sourceMs)}초",fontWeight=FontWeight.Bold)
    poster?.let { Image(it.asImageBitmap(),contentDescription="선택한 영상 시작 프레임",modifier=Modifier.fillMaxWidth().height(120.dp).background(Color.Black),contentScale=ContentScale.Fit) }
    Slider(value=startMs.toFloat().coerceIn(0f,maxStart.coerceAtLeast(1L).toFloat()),
        onValueChange={onStart(((it/100).roundToLong()*100L).coerceIn(0L,maxStart))},
        valueRange=0f..maxStart.coerceAtLeast(1L).toFloat(),enabled=enabled&&maxStart>0)
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        listOf(-5000L,-100L,100L,5000L).forEach { delta->
            OutlinedButton(onClick={onStart((startMs+delta).coerceIn(0L,maxStart))},enabled=enabled&&maxStart>0,
                contentPadding=PaddingValues(8.dp),modifier=Modifier.weight(1f)) {
                Text(if(delta>0)"+${templateSeconds(delta)}" else "-${templateSeconds(-delta)}",fontSize=12.sp)
            }
        }
    }
}

@Composable
private fun TemplateEditor(d:TemplateDraft,update:(TemplateDraft)->Unit,close:()->Unit,modifier:Modifier) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var index by rememberSaveable { mutableIntStateOf(0) }
    val i=index.coerceIn(0,d.cards.lastIndex)
    val card=d.cards[i]
    var target by rememberSaveable { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    var playback by remember { mutableStateOf<Job?>(null) }
    var videoPlaying by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf<File?>(null) }
    var exportProgress by remember { mutableStateOf<ExportProgress?>(null) }
    var cancellingExport by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var playheadMs by rememberSaveable { mutableLongStateOf(0L) }
    var videoStartMs by remember { mutableLongStateOf(0L) }
    var lastMode by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var resumeMode by remember { mutableStateOf<Boolean?>(null) }
    val timeline=remember(d.cards.map { it.durationMs }) { PreviewTimeline(d.cards.map { it.durationMs }) }
    val cursor=timeline.global(i,playheadMs)

    var playbackGeneration by remember { mutableIntStateOf(0) }
    var importing by remember { mutableStateOf(false) }
    val busy=job!=null||importing
    val playing=playback!=null||videoPlaying
    val sections=d.style.editorSections()
    var section by rememberSaveable { mutableStateOf(sections.first()) }
    val focus=LocalFocusManager.current
    var expandedPreview by rememberSaveable { mutableStateOf(false) }
    var showTypography by rememberSaveable { mutableStateOf(false) }
    var showCustom by rememberSaveable { mutableStateOf(false) }
    val editorScroll=rememberScrollState()
    LaunchedEffect(section) { editorScroll.scrollTo(0) }
    val latest by rememberUpdatedState(d)
    fun stop() {
        videoPlaying=false;playbackGeneration++;playback?.cancel();playback=null
    }
    fun selectCard(n:Int) {
        stop();index=n
        playheadMs=if(n==0 && !expandedPreview && section!=EditorSection.TEXT && section!=EditorSection.CARDS && d.style.usesDesignMotion)
            PicksMotion.introEnd(d.cards[n].durationMs) else 0L
    }

    fun change(next:TemplateDraft) {
        stop()
        val previous=latest.cards.getOrNull(index)
        val updated=next.cards.getOrNull(index)
        playheadMs=if(updated==null || previous==null || previous.audio!=updated.audio || previous.video!=updated.video || previous.startMs!=updated.startMs || previous.videoTrimStartMs!=updated.videoTrimStartMs || previous.coverVideoStartMs!=updated.coverVideoStartMs) 0L
            else playheadMs.coerceIn(0L,updated.durationMs)
        output?.parentFile?.deleteRecursively();output=null;status="";update(next)
    }
    fun applyIndicatorPlacement(layer:CustomLayer,box:LayerBox?) {
        val current=latest
        change(current.withIndicatorBox(layer,box))
        if(index==0)playheadMs=maxOf(playheadMs,PicksMotion.introEnd(current.cards[0].durationMs))
    }
    fun applyMediaArea(which:Int,area:MediaArea?,full:Boolean=false) {
        val current=latest
        change(if(full)current.fullMediaArea(which) else current.withMediaArea(which,area))
        if(which==0)playheadMs=maxOf(playheadMs,PicksMotion.introEnd(current.cards[0].durationMs))
    }
    fun patch(which:Int,c:TemplateCard) {
        val current=latest
        if(which in current.cards.indices) change(current.copy(cards=current.cards.mapIndexed { j,old->if(j==which)c else old }))
    }
    DisposableEffect(Unit) {
        onDispose { playback?.cancel();job?.cancel();output?.parentFile?.deleteRecursively() }
    }
    BackHandler {
        when {
            showTypography -> showTypography=false
            showCustom -> showCustom=false
            expandedPreview -> { stop();expandedPreview=false }
            playing -> stop()
            !busy -> close()
        }
    }
    val imagePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri->
        if(uri!=null) try {
            ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val old=latest.cards[target]
            patch(target,old.copy(cover=uri.toString(),coverVideo="",coverVideoName="",coverVideoMs=0L,coverVideoSize=100,coverVideoStartMs=0L))
        } catch(e:Exception) { status="이미지를 불러올 수 없어. 다시 골라줘." }
    }
    val coverVideoPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            importing=true
            val picked=target
            scope.launch {
                try {
                    val (name,info)=withContext(Dispatchers.IO) {
                        val metadata=videoInfo(ctx,uri)
                        val name=ctx.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)
                            ?.use { if(it.moveToFirst())it.getString(0) else null } ?: "선택한 동영상"
                        ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        name to metadata
                    }
                    val old=latest.cards[picked]
                    val updated=old.copy(coverVideo=uri.toString(),coverVideoName=name,coverVideoMs=info.durationMs,coverVideoSize=100,coverVideoStartMs=0L)
                    if(latest.style.hasVinylDisc && !latest.vinylSleeve)change(latest.copy(vinylSleeve=true,cards=latest.cards.mapIndexed { n,c->if(n==picked)updated else c }))
                    else patch(picked,updated)
                    if(picked==0)playheadMs=PicksMotion.introEnd(old.durationMs)
                } catch(e:CancellationException) { throw e }
                catch(e:Exception) { status=e.message ?: "앨범 커버 영상을 읽을 수 없어." }
                finally { importing=false }
            }
        }
    }
    val audioPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri->
        if(uri!=null) {
            importing=true
            val picked=target
            scope.launch {
                try {
                    val info=withContext(Dispatchers.IO) {
                        val length=audioDuration(ctx,uri)
                        val name=ctx.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)
                            ?.use { if(it.moveToFirst())it.getString(0) else null } ?: "선택한 음원"
                        ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        name to length
                    }
                    require(info.second>=1000) { "1초 이상 음원을 골라줘." }
                    val old=latest.cards[picked]
                    section=EditorSection.AUDIO
                    patch(picked,old.copy(audio=uri.toString(),audioName=info.first,sourceMs=info.second,startMs=0,
                        durationMs=minOf(old.durationMs,info.second)))
                } catch(e:CancellationException) { throw e }
                catch(e:Exception) { status=e.message?:"음원을 읽을 수 없어." }
                finally { importing=false }
            }
        }
    }
    val videoPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            importing=true
            scope.launch {
                try {
                    val (name,info)=withContext(Dispatchers.IO) {
                        val metadata=videoInfo(ctx,uri)
                        val name=ctx.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)
                            ?.use { if(it.moveToFirst()) it.getString(0) else null } ?: "선택한 동영상"
                        ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        name to metadata
                    }
                    patch(0,latest.cards[0].copy(video=uri.toString(),videoName=name,videoWidth=info.width,videoHeight=info.height,
                        videoHasAudio=info.hasAudio,videoSize=100,videoTrimStartMs=0L,durationMs=info.durationMs,sourceMs=info.durationMs))
                    playheadMs=PicksMotion.introEnd(info.durationMs)
                } catch(e:CancellationException) { throw e }
                catch(e:Exception) { status=e.message?:"동영상을 읽을 수 없어." }
                finally { importing=false }
            }
        }
    }
    val savePicker=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri->
        val f=output
        if(uri!=null&&f!=null) {
            job=scope.launch {
                try { withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri,"wt")!!.use { dst->f.inputStream().use { it.copyTo(dst) } }
                };status="MP4 저장 완료!" }
                catch(e:CancellationException) { throw e }
                catch(e:Exception) { status="파일 저장에 실패했어." }
                finally { job=null }
            }
        }
    }
    fun startPreview(all:Boolean) {
        if(busy) return
        try { d.validate() } catch(e:Exception) { status=e.message?:"미리보기 준비에 실패했어.";return }
        stop()
        lastMode=all
        val selected=index.coerceIn(d.cards.indices)
        val local=playheadMs.coerceIn(0L,d.cards[selected].durationMs)
        val projectPosition=timeline.global(selected,local)
        val point=if(all) timeline.locate(if(projectPosition>=timeline.total) 0 else projectPosition)
            else PreviewTimeline.Point(selected,if(local>=d.cards[selected].durationMs) 0L else local)
        index=point.index;playheadMs=point.localMs
        val generation=++playbackGeneration
        if(d.style.isVideo) {
            status="";videoStartMs=point.localMs;videoPlaying=true
            return
        }
        playback=scope.launch(start=CoroutineStart.LAZY) {
            try {
                val indices=if(all) point.index..d.cards.lastIndex else point.index..point.index
                if(d.waveform && indices.any { d.cards[it].audio.isNotBlank() }) {
                    status="오디오 파형 준비 중…"
                    try {
                        withContext(Dispatchers.IO) { (if(d.style.isPicks) listOf(point.index) else indices.toList()).forEach { WaveAnalyzer.read(ctx,d.cards[it]) } }
                        status=""
                    } catch(e:CancellationException) { throw e }
                    catch(_:Exception) { status="파형을 분석하지 못했어. 음악은 재생할게." }
                }
                for(j in indices) {
                    val offset=if(j==point.index)point.localMs else 0L
                    index=j;playheadMs=offset
                    playTemplateCard(ctx,d.cards[j],d.volume,d.fade,offset) { ms ->
                        if(generation==playbackGeneration) playheadMs=ms
                    }
                }
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { status=e.message?:"음원 재생에 실패했어." }
            finally { if(generation==playbackGeneration) playback=null }
        }
        playback?.start()
    }
    fun preview(all:Boolean) {
        if(playback!=null||videoPlaying) stop() else startPreview(all)
    }
    fun scrub(position:Long) {
        if(!isScrubbing) {
            resumeMode=if(playback!=null||videoPlaying) lastMode else null
            isScrubbing=true;stop()
        }
        val point=timeline.locate(position)
        index=point.index;playheadMs=point.localMs
    }
    fun finishScrub() {
        val mode=resumeMode
        resumeMode=null;isScrubbing=false
        if(mode!=null && timeline.global(index,playheadMs)<timeline.total) startPreview(mode)
    }
    fun export() {
        if(job!=null||importing) return
        stop()
        cancellingExport=false
        exportProgress=ExportProgress("영상 준비 중…",0)
        job=scope.launch(start=CoroutineStart.LAZY) {
            try {
                status=""
                output?.parentFile?.deleteRecursively();output=null
                val result=exportTemplate(ctx,d) { exportProgress=it }
                output=result.file
                status="영상 생성 완료! ${result.resolution.label} · 저장 버튼을 눌러줘."
            } catch(e:CancellationException) { status="영상 생성을 취소했어.";throw e }
            catch(e:Exception) { status=e.message?:"영상 생성에 실패했어." }
            finally { exportProgress=null;cancellingExport=false;job=null }
        }
        job?.start()
    }
    fun saveGallery() {
        val f=output?:return
        val name="JOGIC_${d.style.name}_${d.episode}_${System.currentTimeMillis()}.mp4"
        if(Build.VERSION.SDK_INT<29) { savePicker.launch(name);return }
        job=scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val values=ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME,name);put(MediaStore.Video.Media.MIME_TYPE,"video/mp4")
                        put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/JOGIC");put(MediaStore.Video.Media.IS_PENDING,1)
                    }
                    val uri=ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values)?:error("저장 위치를 만들 수 없어.")
                    try {
                        ctx.contentResolver.openOutputStream(uri)!!.use { dst->f.inputStream().use { it.copyTo(dst) } }
                        values.clear();values.put(MediaStore.Video.Media.IS_PENDING,0)
                        ctx.contentResolver.update(uri,values,null,null)
                    } catch(e:Exception) { ctx.contentResolver.delete(uri,null,null);throw e }
                }
                status="갤러리 Movies/JOGIC에 저장했어!"
            } catch(e:CancellationException){throw e}
            catch(e:Exception){status="갤러리 저장 실패. 파일로 저장을 이용해 줘."}
            finally {job=null}
        }
    }
    val viewGeneration=playbackGeneration
    val videoPosition:(Long)->Unit={ ms -> if(videoPlaying && viewGeneration==playbackGeneration) playheadMs=ms.coerceIn(0L,card.durationMs) }
    val videoDone:()->Unit={ if(viewGeneration==playbackGeneration) { playheadMs=card.durationMs;stop() } }
    val videoError:()->Unit={ if(viewGeneration==playbackGeneration) { stop();status="동영상 재생에 실패했어." } }
    if(!showTypography && !expandedPreview && !showCustom) BoxWithConstraints(modifier.fillMaxSize()) {
    val previewHeight=minOf(285.dp,maxHeight*0.28f,(maxWidth-32.dp)*(16f/9f))
    val showPreview=maxHeight>500.dp
    LaunchedEffect(showPreview) { if(!showPreview && videoPlaying) stop() }
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=close,enabled=!busy&&!playing) { Text("‹ 목록") }
            Column(Modifier.weight(1f)) {
                Text("JOGIC ${d.style.name}",fontWeight=FontWeight.Black,fontSize=18.sp)
                Text(if(d.style.isVideo && card.video.isBlank()) "자동 저장 · 동영상 선택 전" else if(d.style.isPicks) "자동 저장 · TOP ${d.cards.size} · ${templateSeconds(d.totalMs)}초" else "자동 저장 · ${templateSeconds(d.totalMs)}초 / ${if(d.style.isVideo) 180 else 59}초",fontSize=12.sp,color=if(!d.style.isVideo&&!d.canExportDuration())Color(0xffff6671) else Muted)
            }
            TextButton(onClick={stop();expandedPreview=true},enabled=!busy) { Text("크게 보기") }
        }
        if(showPreview) {
        Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
            TemplateImage(d,i,
                Modifier.height(previewHeight).aspectRatio(9f/16).clickable(enabled=!busy) { stop();expandedPreview=true },renderWidth=720,playheadMs=playheadMs.coerceIn(0L,card.durationMs),videoPlaying=videoPlaying,videoStartMs=videoStartMs,videoGeneration=viewGeneration,onVideoPosition=videoPosition,onVideoDone=videoDone,onVideoError=videoError)
        }
            PlaybackSeekBar(cursor,timeline.total,if(d.style.isVideo) null else i+1,card,playheadMs,!busy&&(!d.style.isVideo||card.video.isNotBlank()),::scrub,::finishScrub)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                if(d.style.isVideo) Button(onClick={preview(false)},enabled=!busy&&card.video.isNotBlank(),modifier=Modifier.weight(1f)) { Text(if(playing)"일시정지" else "동영상 미리 재생") }
                else {
                    OutlinedButton(onClick={preview(false)},enabled=!busy,modifier=Modifier.weight(1f)) { Text(if(playing)"일시정지" else "현재 곡 듣기") }
                    Button(onClick={preview(true)},enabled=!busy,modifier=Modifier.weight(1f)) { Text(if(playing)"일시정지" else "전체 재생") }
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(editorScroll),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(status.isNotBlank()) Text(status,color=if(status.contains("실패")||status.contains("초과"))Color(0xffff7777) else Lime,fontSize=13.sp)
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(!d.style.isVideo && section!=EditorSection.CARDS && section!=EditorSection.LP) {
                CardSelector(d,i,!busy,false) { n->focus.clearFocus();selectCard(n) }
            }
            when(section) {
                EditorSection.TEXT -> {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("문구 설정",Modifier.weight(1f),fontWeight=FontWeight.Bold,color=Muted)
                        OutlinedButton(onClick={focus.clearFocus();stop();showTypography=true},enabled=!busy) { Text("글씨 · 폰트") }
                    }
            if(d.style.usesDesignMotion && i==0) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton(onClick={stop();playheadMs=0L},enabled=!busy) { Text("인트로 보기") }
                TextButton(onClick={stop();playheadMs=PicksMotion.introEnd(card.durationMs)},enabled=!busy) { Text(if(d.style.isPicks)"${d.cards.size}위 카드 보기" else "본문 보기") }
            }
            if(d.style==TemplateStyle.VINYL) {
                Text("LP 공통 문구 · 모든 카드에 적용",fontWeight=FontWeight.Bold)
                Text("원하는 글자를 입력하고 스위치로 숨기거나 다시 표시해. 기존 문구는 그대로 보관돼.",fontSize=12.sp,color=Muted)
                listOf(TextRole.BRAND,TextRole.TITLE,TextRole.META).forEach { role ->
                    VinylTextField(d,i,role,!busy,::change)
                }
            } else if(d.style.editableTextSlots().isNotEmpty()) {
                Text("공통 문구 · 모든 카드에 적용",fontWeight=FontWeight.Bold)
                Text("문구를 수정하거나 스위치로 숨기고 다시 표시해.",fontSize=12.sp,color=Muted)
                d.style.editableTextSlots().filterNot { it.cardSpecific }.forEach { slot ->
                    SlotTextField(d,i,slot,!busy,::change)
                }
            } else {
                OutlinedTextField(d.title,{change(d.copy(title=it))},Modifier.fillMaxWidth(),enabled=!busy,label={Text("메인 제목")},maxLines=2)
            }
                    HorizontalDivider()
                    if(d.style.isVideo) {
                d.style.editableTextSlots().filter { it.cardSpecific }.forEach { slot ->
                    SlotTextField(d,0,slot,!busy,::change)
                }
                    } else {
            if(d.style==TemplateStyle.VINYL) {
                Text("카드 ${i+1} 문구 · 이 카드에만 적용",fontWeight=FontWeight.Bold)
                listOf(TextRole.ACCENT,TextRole.TRACK,TextRole.ARTIST,TextRole.DETAIL).forEach { role ->
                    VinylTextField(d,i,role,!busy,::change)
                }
            } else if(d.style.editableTextSlots().isNotEmpty()) {
                Text("카드 ${i+1} 문구",fontWeight=FontWeight.Bold)
                if(d.style.isCustom) Text("내용은 카드별로, 표시 여부는 커스텀 배치와 함께 모든 카드에 적용돼.",fontSize=12.sp,color=Muted)
                d.style.editableTextSlots().filter { it.cardSpecific }.forEach { slot ->
                    SlotTextField(d,i,slot,!busy,::change)
                }
            } else {
            OutlinedTextField(card.title,{patch(i,card.copy(title=it))},Modifier.fillMaxWidth(),enabled=!busy,label={Text("곡 제목 / 앨범 이름")})
            OutlinedTextField(card.artist,{patch(i,card.copy(artist=it))},Modifier.fillMaxWidth(),enabled=!busy,label={Text("아티스트 / 연도")})
            OutlinedTextField(card.detail,{patch(i,card.copy(detail=it))},Modifier.fillMaxWidth(),enabled=!busy,label={Text("설명 / 가사 (선택)")},minLines=2)
            }
                    }
                }
                EditorSection.CARDS -> {
            if(d.style==TemplateStyle.COLLECTION) CollectionSettings(d,!busy) { series ->
                focus.clearFocus();change(d.copy(collection=series))
                if(i==0)playheadMs=maxOf(playheadMs,PicksMotion.introEnd(card.durationMs))
            }
            Text("곡별 카드",fontWeight=FontWeight.Bold,color=Muted)
            if(d.style.isPicks) Text("TOP ${d.cards.size} · 곡 수 제한 없이 추가 가능",fontWeight=FontWeight.Bold,color=Lime)
            CardSelector(d,i,!busy,true,::selectCard)
            if(d.canAddCard()) OutlinedButton(onClick={
                change(d.copy(cards=d.cards+TemplateCard(durationMs=d.newCardDuration())))
                index=d.cards.size;playheadMs=0L
            },enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("+ 곡 추가") }
            if(d.style==TemplateStyle.COLLECTION && !d.collection.canAppend(d.cards.size))
                Text("목표 곡 수에 도달했어. 곡을 더 추가하려면 목표 숫자를 늘려줘.",color=Muted,fontSize=12.sp)
            if(d.style!=TemplateStyle.VS&&d.cards.size>1) Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick={
                    val cards=d.cards.toMutableList();java.util.Collections.swap(cards,i,i-1);change(d.copy(cards=cards));index=i-1;playheadMs=0L
                },enabled=!busy&&i>0) { Text("앞으로") }
                OutlinedButton(onClick={
                    val cards=d.cards.toMutableList();java.util.Collections.swap(cards,i,i+1);change(d.copy(cards=cards));index=i+1;playheadMs=0L
                },enabled=!busy&&i<d.cards.lastIndex) { Text("뒤로") }
                TextButton(onClick={change(d.copy(cards=d.cards.filterIndexed { n,_->n!=i }));index=(i-1).coerceAtLeast(0);playheadMs=0L},enabled=!busy) { Text("삭제") }
            }
                }
                EditorSection.MEDIA -> {
                    Text(if(d.style.isVideo)"동영상 편집" else "앨범 커버 / 영상",fontWeight=FontWeight.Bold,color=Muted)
                    if(d.style.isCustom) OutlinedButton(onClick={focus.clearFocus();stop();showCustom=true},enabled=!busy,modifier=Modifier.fillMaxWidth()) {
                        Text("커스텀 배치 · 배경 / 색상")
                    }
                    if(d.style.isVideo) {
                Button(onClick={stop();videoPicker.launch(arrayOf("video/*"))},enabled=!busy,modifier=Modifier.fillMaxWidth()) {
                    Text(if(card.video.isBlank())"동영상 선택" else "동영상 변경")
                }
                if(card.video.isNotBlank()) {
                    Text(card.videoName,fontWeight=FontWeight.Bold,maxLines=2)
                    Text("${card.videoWidth} × ${card.videoHeight} · ${templateSeconds(card.durationMs)}초 · ${if(card.videoHasAudio) "원본 소리 유지" else "무음 영상"}",fontSize=12.sp,color=Muted)
                    VideoZoomControls(card.videoSize,!busy) { zoom ->
                        patch(0,latest.cards[0].copy(videoSize=zoom))
                        if(playheadMs<PicksMotion.introEnd(card.durationMs))playheadMs=PicksMotion.introEnd(card.durationMs)
                    }
                    VideoStartControls(card.video,card.videoSourceMs,card.videoTrimStartMs,!busy,
                        onStart={ ms->patch(0,latest.cards[0].withVideoTrimStart(ms)) })
                    val maxLength=(card.videoSourceMs-card.videoTrimStartMs).coerceAtLeast(1000L)
                    Text("영상 재생 길이: ${templateSeconds(card.durationMs)}초 · 끝 ${templateSeconds(card.videoTrimStartMs+card.durationMs)}초",fontWeight=FontWeight.Bold)
                    Slider(value=card.durationMs.toFloat(),onValueChange={patch(0,latest.cards[0].withVideoTrimLength((it/100).roundToLong()*100L))},
                        valueRange=1000f..maxLength.coerceAtLeast(1001L).toFloat(),enabled=!busy&&maxLength>1000L)
                    TextButton(onClick={patch(0,latest.cards[0].copy(videoTrimStartMs=0L,durationMs=card.videoSourceMs))},enabled=!busy) { Text("원본 전체 구간으로") }

                } else Text("1초~3분 영상 지원. 원하는 시작점과 길이를 선택하고 원본 소리를 유지해.",color=Muted,fontSize=12.sp)
                    } else {
            OutlinedButton(onClick={stop();target=i;imagePicker.launch(arrayOf("image/*"))},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text(if(card.cover.isBlank())"앨범 커버 선택" else "앨범 커버 변경") }
            if(d.style.usesPageMotion) {
                OutlinedButton(onClick={stop();target=i;coverVideoPicker.launch(arrayOf("video/*"))},enabled=!busy,modifier=Modifier.fillMaxWidth()) {
                    Text(if(card.coverVideo.isBlank())"앨범 커버 대신 영상 넣기" else "커버 영상 변경")
                }
                if(card.coverVideo.isNotBlank()) {
                    Text(card.coverVideoName,fontWeight=FontWeight.Bold,maxLines=2)
                    Text("커버 영역 중앙 채움 · 음소거 · 짧은 영상은 반복 재생",fontSize=12.sp,color=Muted)
                    VideoZoomControls(card.coverVideoSize,!busy) { zoom ->
                        patch(i,latest.cards[i].copy(coverVideoSize=zoom))
                        if(i==0 && playheadMs<PicksMotion.introEnd(card.durationMs))playheadMs=PicksMotion.introEnd(card.durationMs)
                    }
                    VideoStartControls(card.coverVideo,card.coverVideoMs,card.coverVideoStartMs,!busy,
                        onStart={ms->patch(i,latest.cards[i].copy(coverVideoStartMs=VideoTrim.start(card.coverVideoMs,ms)))})
                    Text("선택한 시작 위치부터 끝까지 재생 · 짧으면 그 구간 반복 · 카드 음악은 유지",fontSize=12.sp,color=Muted)

                    TextButton(onClick={patch(i,card.copy(coverVideo="",coverVideoName="",coverVideoMs=0L,coverVideoSize=100,coverVideoStartMs=0L))},enabled=!busy) { Text("영상 제거 / 기존 사진으로 돌아가기") }
                }
            }
                    }
                }
                EditorSection.SIZE -> {
                    MediaAreaControls(d,i,!busy,{applyMediaArea(i,it)},{applyMediaArea(i,null,true)})
                }
                EditorSection.LP -> {
            if(d.style.hasVinylDisc) {
                HorizontalDivider()
                Text("LP 디자인 설정",fontWeight=FontWeight.Bold,color=Muted)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("앨범 재킷 함께 표시",fontWeight=FontWeight.Bold)
                        Text("끄면 LP만 크게 표시돼.",fontSize=12.sp,color=Muted)
                    }
                    Switch(checked=d.vinylSleeve,onCheckedChange={change(d.copy(vinylSleeve=it))},enabled=!busy)
                }
                Text("LP판 이미지",fontSize=13.sp,fontWeight=FontWeight.Bold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    VinylArt.entries.forEach { mode ->
                        FilterChip(selected=d.vinylArt==mode,onClick={change(d.copy(vinylArt=mode))},enabled=!busy,label={Text(mode.label,fontSize=12.sp)})
                    }
                }
                Text("음악 재생 및 MP4 출력 시 LP가 33⅓ RPM으로 회전해.",fontSize=12.sp,color=Muted)
            }
                }
                EditorSection.AUDIO -> {
            OutlinedButton(onClick={stop();target=i;audioPicker.launch(arrayOf("audio/*","video/mp4"))},enabled=!busy,modifier=Modifier.fillMaxWidth()) {Text(if(card.audio.isBlank())"음악 파일 선택" else "음악 파일 변경")}
            if(card.audio.isNotBlank()) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(card.audioName,Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=13.sp,maxLines=1)
                }
                val maxStart=(card.sourceMs-card.durationMs).coerceAtLeast(0L)
                Text("음원 시작 위치: ${templateSeconds(card.startMs)}초 / ${templateSeconds(card.sourceMs)}초",fontSize=13.sp)
                Slider(value=card.startMs.toFloat().coerceIn(0f,maxStart.coerceAtLeast(1L).toFloat()),
                    onValueChange={patch(i,card.copy(startMs=((it/100).roundToLong()*100L).coerceIn(0L,maxStart)))},
                    valueRange=0f..maxStart.coerceAtLeast(1L).toFloat(),enabled=!busy&&maxStart>0)
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf(-5000L,-100L,100L,5000L).forEach { delta->
                        OutlinedButton(onClick={patch(i,card.copy(startMs=(card.startMs+delta).coerceIn(0,maxStart)))},enabled=!busy,contentPadding=PaddingValues(8.dp),modifier=Modifier.weight(1f)) {
                            Text(if(delta>0)"+${templateSeconds(delta)}" else "-${templateSeconds(-delta)}",fontSize=12.sp)
                        }
                    }
                }
                TextButton(onClick={patch(i,card.copy(audio="",audioName="",sourceMs=0,startMs=0))},enabled=!busy) { Text("음원 제거") }
            }
            val maxLength=d.maxCardDuration(i)
            Text("카드 재생 길이: ${templateSeconds(card.durationMs)}초",fontWeight=FontWeight.Bold)
            Slider(value=card.durationMs.toFloat().coerceIn(1000f,maxLength.coerceAtLeast(1001).toFloat()),
                onValueChange={patch(i,card.copy(durationMs=((it/100).roundToLong()*100).coerceIn(1000,maxLength)))},
                valueRange=1000f..maxLength.coerceAtLeast(1001).toFloat(),enabled=!busy&&maxLength>1000)
            if(card.audio.isNotBlank()) {
                HorizontalDivider()
                Text("이 곡의 페이드",fontWeight=FontWeight.Bold)
                if(!d.fade) Text("전체 페이드가 꺼져 있어. 시간을 바꾸면 다시 켜져.",color=Muted,fontSize=12.sp)
                FadeSlider("페이드 인 · 서서히 커짐",card.fadeInMs,!busy) { ms ->
                    change(d.copy(fade=true,cards=d.cards.mapIndexed { n,c -> if(n==i)c.copy(fadeInMs=ms) else c }))
                }
                FadeSlider("페이드 아웃 · 서서히 작아짐",card.fadeOutMs,!busy) { ms ->
                    change(d.copy(fade=true,cards=d.cards.mapIndexed { n,c -> if(n==i)c.copy(fadeOutMs=ms) else c }))
                }
                if(card.fadeInMs+card.fadeOutMs>card.durationMs)
                    Text("짧은 곡은 페이드 길이를 자동으로 줄여 자연스럽게 이어져.",color=Muted,fontSize=12.sp)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick={
                        change(d.copy(fade=true,cards=d.cards.mapIndexed { n,c -> if(n==i)c.copy(fadeInMs=500,fadeOutMs=800) else c }))
                    },enabled=!busy,modifier=Modifier.weight(1f)) { Text("기본값") }
                    OutlinedButton(onClick={
                        change(d.copy(fade=true,cards=d.cards.map { it.copy(fadeInMs=card.fadeInMs,fadeOutMs=card.fadeOutMs) }))
                    },enabled=!busy,modifier=Modifier.weight(1f)) { Text("모든 곡에 적용") }
                }
            }
                    HorizontalDivider()
                    Text("전체 사운드 설정",fontWeight=FontWeight.Bold,color=Muted)
            OutlinedTextField(d.episode,{change(d.copy(episode=it))},Modifier.fillMaxWidth(),enabled=!busy,label={Text("회차 (예: 001)")},singleLine=true)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text("전체 곡 페이드 사용",Modifier.weight(1f))
                Switch(checked=d.fade,onCheckedChange={change(d.copy(fade=it))},enabled=!busy)
            }
            Text("음량 ${(d.volume*100).toInt()}%")
            Slider(d.volume,{change(d.copy(volume=it))},enabled=!busy)
                }
                EditorSection.WAVE -> {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("오디오 파형",fontWeight=FontWeight.Bold)
                    Text(if(d.style.isVideo)"영상 원본 소리에 맞춰 움직이는 파형" else "재생바 위에서 음악에 맞춰 움직이는 파형",color=Muted,fontSize=12.sp)
                }
                Switch(checked=d.waveform,onCheckedChange={change(d.copy(waveform=it))},enabled=!busy)
            }
            if(d.waveform) WaveColorPicker(d.resolvedWaveColor,!busy,
                onColor={ color ->
                    change(if(d.style.isCustom) d.copy(custom=d.custom.copy(waveColor=color)) else d.copy(waveColor=color))
                },onReset={
                    change(if(d.style.isCustom) d.copy(custom=d.custom.copy(waveColor=CustomLayout().waveColor)) else d.copy(waveColor=null))
                })
            if(d.style.usesDesignMotion)IndicatorPlacementControls(d,!busy,::applyIndicatorPlacement)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        // Fixed shortcuts: only the selected panel scrolls, never the navigation or export.
        HorizontalDivider()
        Column(Modifier.fillMaxWidth().padding(top=5.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
          val rows=if(sections.size>6)sections.chunked(4) else listOf(sections)
          rows.forEach { items ->
          Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            items.forEach { item ->
                val selected=section==item
                Surface(
                    modifier=Modifier.weight(1f).heightIn(min=48.dp).selectable(selected=selected,enabled=!busy,role=Role.Tab,
                        onClick={focus.clearFocus();section=item
                            if(!playing && i==0 && d.style.usesDesignMotion && item!=EditorSection.TEXT && item!=EditorSection.CARDS)
                                playheadMs=maxOf(playheadMs,PicksMotion.introEnd(card.durationMs))
                        }),
                    shape=RoundedCornerShape(9.dp),
                    color=if(selected)Lime else Panel
                ) {
                    Box(Modifier.padding(horizontal=1.dp,vertical=8.dp),contentAlignment=Alignment.Center) {
                        Text(item.label,color=if(selected)Ink else if(busy)Muted else Color.White,fontSize=12.sp,
                            fontWeight=if(selected)FontWeight.Bold else FontWeight.Medium,maxLines=1)
                    }
                }
            }
          }
          }
        }
        if(output!=null) {
            Row(Modifier.fillMaxWidth().padding(bottom=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(onClick={saveGallery()},enabled=!busy,modifier=Modifier.weight(1f)) { Text("갤러리 저장") }
                OutlinedButton(onClick={savePicker.launch("JOGIC_${d.style.name}_${d.episode}.mp4")},enabled=!busy,modifier=Modifier.weight(1f)) { Text("파일로 저장") }
            }
        } else Button(onClick={export()},modifier=Modifier.fillMaxWidth().padding(vertical=8.dp),enabled=!busy&&(if(d.style.isVideo)card.video.isNotBlank() else d.canExportDuration())) {
            Text(if(busy)"처리 중…" else "MP4 내보내기 · ${templateSeconds(d.totalMs)}초")
        }

    }
    }
    exportProgress?.let { progress ->
        AlertDialog(
            onDismissRequest={},
            properties=DialogProperties(dismissOnBackPress=false,dismissOnClickOutside=false),
            title={ Text(if(cancellingExport)"내보내기 취소 중…" else "내보내는 중…",fontWeight=FontWeight.Black) },
            text={
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(progress.message,color=Muted)
                    val percent=progress.percent
                    if(percent!=null) {
                        Text("$percent%",fontSize=36.sp,color=Lime,fontWeight=FontWeight.Black)
                        LinearProgressIndicator(progress={percent/100f},modifier=Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("진행률 확인 중",fontSize=12.sp,color=Muted)
                    }
                    Text("내보내기가 끝날 때까지 앱을 닫지 마.",fontSize=12.sp,color=Muted)
                }
            },
            confirmButton={
                TextButton(onClick={cancellingExport=true;job?.cancel()},enabled=!cancellingExport) { Text("취소") }
            }
        )
    }
    if(showTypography) {
        TypographyScreen(d,i,{change(it)},{showTypography=false},modifier)
    }
    if(showCustom) {
        CustomLayoutScreen(d,i,{change(it)},{showCustom=false},modifier,playheadMs)
    }
    if(expandedPreview) {
        Surface(modifier=modifier.fillMaxSize(),color=Ink) {
                Column(Modifier.fillMaxSize().padding(horizontal=16.dp,vertical=8.dp),
                    verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("영상 미리보기",fontSize=20.sp,fontWeight=FontWeight.Black)
                            Text("9:16 · ${templateSeconds(d.totalMs)}초",fontSize=12.sp,color=Muted)
                        }
                        TextButton(onClick={stop();expandedPreview=false}) { Text("닫기") }
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                        val height=minOf(maxHeight,maxWidth*(16f/9f))
                        if(height>=48.dp) TemplateImage(d,i,
                            Modifier.height(height).aspectRatio(9f/16),renderWidth=1080,playheadMs=playheadMs.coerceIn(0L,card.durationMs),videoPlaying=videoPlaying,videoStartMs=videoStartMs,videoGeneration=viewGeneration,onVideoPosition=videoPosition,onVideoDone=videoDone,onVideoError=videoError)
                    }
                    PlaybackSeekBar(cursor,timeline.total,if(d.style.isVideo) null else i+1,card,playheadMs,!busy&&(!d.style.isVideo||card.video.isNotBlank()),::scrub,::finishScrub)
                    if(!d.style.isVideo) CardSelector(d,i,!busy,false,::selectCard)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        if(d.style.isVideo) Button(onClick={preview(false)},enabled=!busy&&card.video.isNotBlank(),modifier=Modifier.weight(1f)) { Text(if(playing)"일시정지" else "동영상 미리 재생") }
                        else {
                            OutlinedButton(onClick={preview(false)},enabled=!busy,modifier=Modifier.weight(1f)) { Text(if(playing)"일시정지" else "현재 곡 듣기") }
                            Button(onClick={preview(true)},enabled=!busy,modifier=Modifier.weight(1f)) { Text(if(playing)"일시정지" else "전체 재생") }
                        }
                    }
                    if(status.isNotBlank()) Text(status,color=Muted,fontSize=12.sp,maxLines=2)
                }
        }
    }
}
private fun previewClock(ms:Long):String {
    val t=ms.coerceAtLeast(0)/100
    return String.format(java.util.Locale.US,"%02d:%02d.%d",t/600,(t/10)%60,t%10)
}

@Composable
private fun PlaybackSeekBar(position:Long,total:Long,cardNumber:Int?,card:TemplateCard,local:Long,enabled:Boolean,onSeek:(Long)->Unit,onFinished:()->Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(previewClock(position),color=Lime,fontWeight=FontWeight.Bold,fontSize=13.sp)
            Spacer(Modifier.weight(1f))
            if(cardNumber!=null) Text(
                if(card.audio.isNotBlank() && card.startMs>0) "카드 ${cardNumber} · 원본 ${previewClock(card.startMs+local)}"
                else "카드 ${cardNumber} · ${previewClock(local)}",fontSize=11.sp,color=Muted)
            Spacer(Modifier.weight(1f))
            Text(previewClock(total),fontSize=13.sp,color=Muted)
        }
        Slider(value=position.toFloat().coerceIn(0f,total.coerceAtLeast(1L).toFloat()),
            onValueChange={onSeek(it.roundToLong().coerceIn(0L,total))},
            onValueChangeFinished=onFinished,valueRange=0f..total.coerceAtLeast(1L).toFloat(),
            enabled=enabled,modifier=Modifier.fillMaxWidth().height(36.dp))
    }
}
@Composable
private fun VinylTextField(d:TemplateDraft,index:Int,role:TextRole,enabled:Boolean,update:(TemplateDraft)->Unit) {
    val label=when(role) {
        TextRole.BRAND -> "상단 브랜드 문구"
        TextRole.TITLE -> "메인 제목"
        TextRole.ACCENT -> "SIDE A / 카드 번호"
        TextRole.TRACK -> "곡 제목 / 앨범 이름"
        TextRole.ARTIST -> "아티스트"
        TextRole.DETAIL -> "설명 / 가사"
        TextRole.META -> "하단 COLLECTION 문구"
    }
    val visible=d.vinylTextVisible(index,role)
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(label,Modifier.weight(1f),fontSize=13.sp,fontWeight=FontWeight.Bold)
            Text(if(visible)"표시" else "숨김",fontSize=12.sp,color=Muted)
            Spacer(Modifier.width(8.dp))
            Switch(checked=visible,onCheckedChange={update(d.withVinylVisibility(index,role,it))},enabled=enabled)
        }
        OutlinedTextField(d.vinylTextValue(index,role),{update(d.withVinylText(index,role,it))},
            Modifier.fillMaxWidth(),enabled=enabled,label={Text(label)},maxLines=if(role==TextRole.DETAIL)3 else 2)
        if(!visible) Text("숨김 상태 · 스위치를 켜면 다시 표시돼.",fontSize=12.sp,color=Muted)
        if(role==TextRole.BRAND || role==TextRole.ACCENT || role==TextRole.META) {
            TextButton(onClick={update(d.withVinylText(index,role,null).withVinylVisibility(index,role,true))},enabled=enabled) { Text("기본 문구 복원") }
        }
    }
}

@Composable
private fun SlotTextField(d:TemplateDraft,index:Int,slot:TextSlot,enabled:Boolean,update:(TemplateDraft)->Unit) {
    val visible=d.slotVisible(index,slot)
    val label=if(d.style==TemplateStyle.COLLECTION && slot==TextSlot.MARK)"수집 번호 (기본값 자동)" else slot.label
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(label,Modifier.weight(1f),fontSize=13.sp,fontWeight=FontWeight.Bold)
            Text(if(visible)"표시" else "숨김",fontSize=12.sp,color=Muted)
            Spacer(Modifier.width(8.dp))
            Switch(checked=visible,onCheckedChange={update(d.withSlotVisibility(index,slot,it))},enabled=enabled)
        }
        OutlinedTextField(d.slotValue(index,slot),{update(d.withSlotValue(index,slot,it))},
            Modifier.fillMaxWidth(),enabled=enabled,label={Text(label)},maxLines=if(slot==TextSlot.DETAIL)3 else 2)
        if(!visible) Text("숨김 상태 · 스위치를 켜면 다시 표시돼.",fontSize=12.sp,color=Muted)
        if(slot.fixed) TextButton(onClick={update(d.withSlotValue(index,slot,null).withSlotVisibility(index,slot,true))},enabled=enabled) {
            Text(if(d.style==TemplateStyle.COLLECTION && slot==TextSlot.MARK)"자동 수집 번호 복원" else "기본 문구 복원")
        }
    }
}

@Composable
private fun CardSelector(d:TemplateDraft,index:Int,enabled:Boolean,showLength:Boolean,onSelect:(Int)->Unit) {
    val state=rememberLazyListState()
    LaunchedEffect(index,d.cards.size) {
        if(index in d.cards.indices && state.layoutInfo.visibleItemsInfo.none { it.index==index })
            state.scrollToItem(index)
    }
    LazyRow(Modifier.fillMaxWidth(),state=state,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        items(d.cards.size) { n ->
            val label=d.cardLabel(n)
            FilterChip(selected=index==n,onClick={onSelect(n)},enabled=enabled,
                label={Text(if(showLength)"$label · ${templateSeconds(d.cards[n].durationMs)}초" else label)})
        }
    }
}

@Composable
private fun CollectionSettings(d:TemplateDraft,enabled:Boolean,onApply:(CollectionSeries)->Unit) {
    var start by rememberSaveable(d.id,d.collection.start) { mutableStateOf(d.collection.start.toString()) }
    var total by rememberSaveable(d.id,d.collection.total) { mutableStateOf(d.collection.total.toString()) }
    val candidate=CollectionSeries(start.toIntOrNull() ?: 0,total.toIntOrNull() ?: 0)
    val valid=candidate.isValid(d.cards.size)
    Text("수집 시리즈 · ${d.collection.range(d.cards.size)}",fontWeight=FontWeight.Bold,color=Lime)
    Text("한 곡이면 번호 하나, 여러 곡이면 시작 번호부터 자동으로 올라가.",fontSize=12.sp,color=Muted)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(start,{start=it.filter(Char::isDigit).take(4)},Modifier.weight(1f),enabled=enabled,
            label={Text("시작 번호")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
        OutlinedTextField(total,{total=it.filter(Char::isDigit).take(4)},Modifier.weight(1f),enabled=enabled,
            label={Text("목표 곡 수")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
    }
    if(!valid)Text("시작 번호부터 모든 카드가 목표 곡 수 안에 들어가야 해.",fontSize=12.sp,color=Color(0xffff7777))
    Button(onClick={onApply(candidate)},enabled=enabled&&valid&&candidate!=d.collection,modifier=Modifier.fillMaxWidth()) { Text("수집 번호 적용") }
}

@Composable
private fun TypographyScreen(d:TemplateDraft,index:Int,update:(TemplateDraft)->Unit,close:()->Unit,modifier:Modifier) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var fonts by remember { mutableStateOf(FontLibrary.list(context)) }
    var importingFont by remember { mutableStateOf(false) }
    var fontMessage by remember { mutableStateOf("") }
    var role by rememberSaveable { mutableStateOf(TextRole.TITLE) }
    var targetRole by rememberSaveable { mutableStateOf(TextRole.TITLE) }
    val latestDraft by rememberUpdatedState(d)
    val latestUpdate by rememberUpdatedState(update)
    val fontPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            val target=targetRole
            importingFont=true
            fontMessage=""
            scope.launch {
                try {
                    val font=withContext(Dispatchers.IO) { FontLibrary.importFont(context,uri) }
                    fonts=withContext(Dispatchers.IO) { FontLibrary.list(context) }
                    val latest=latestDraft
                    val previous=latest.typography[target] ?: TextLook()
                    latestUpdate(latest.copy(typography=latest.typography+(target to previous.copy(fontId=font.id))))
                    fontMessage="폰트 적용 완료!"
                } catch(e:CancellationException) { throw e }
                catch(e:Exception) { fontMessage=e.message ?: "폰트를 읽을 수 없어." }
                finally { importingFont=false }
            }
        }
    }
    val availableRoles=if(d.style.isVideo && !d.style.isCustom) TextRole.entries.filter { it!=TextRole.ACCENT } else if(d.style==TemplateStyle.DECODED) TextRole.entries.filter { it!=TextRole.ACCENT && it!=TextRole.META } else TextRole.entries
    val look=d.typography[role] ?: TextLook()
    var hex by remember(role,look.color) { mutableStateOf(look.color?.let { String.format(java.util.Locale.US,"%06X",it and 0xffffff) } ?: "") }
    val parsed=hex.trim().removePrefix("#").takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }
        ?.toLongOrNull(16)?.let { (it or 0xff000000L).toInt() }
    fun change(next:TextLook) { update(d.copy(typography=d.typography+(role to next))) }
    val palette=listOf("흰색" to 0xffffffff.toInt(),"검정" to 0xff111111.toInt(),
        "회색" to 0xffa5a5a5.toInt(),"아이보리" to 0xffe8e0ce.toInt(),
        "라임" to 0xffd4ff4a.toInt(),"노랑" to 0xffffd54f.toInt(),
        "빨강" to 0xffff5252.toInt(),"주황" to 0xffff8a3d.toInt(),
        "파랑" to 0xff55aaff.toInt(),"민트" to 0xff63e6be.toInt(),
        "분홍" to 0xffff82bb.toInt(),"보라" to 0xffb197fc.toInt())
    Surface(modifier.fillMaxSize(),color=Ink) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val previewHeight=minOf(300.dp,maxHeight*0.40f,(maxWidth-32.dp)*(16f/9f))
                val showPreview=maxHeight>400.dp
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("글씨 설정",Modifier.weight(1f),fontSize=21.sp,fontWeight=FontWeight.Black)
                        TextButton(onClick=close) { Text("완료") }
                    }
                    if(showPreview) Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                        TemplateImage(d,index,Modifier.height(previewHeight).aspectRatio(9f/16),renderWidth=720)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text("꾸밀 글씨 선택",fontWeight=FontWeight.Bold)
                        availableRoles.chunked(3).forEach { group ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                group.forEach { r -> FilterChip(selected=role==r,onClick={role=r},label={Text(r.label,fontSize=12.sp)}) }
                            }
                        }
                        HorizontalDivider()
                        Text("폰트 · ${role.label}",fontWeight=FontWeight.Bold)
                        val activeFont=fonts.firstOrNull { it.id==look.fontId }
                        Text(activeFont?.name ?: if(look.fontId==null)"기본 폰트" else "폰트를 찾을 수 없어 · 기본 폰트 표시 중",
                            color=Lime,fontSize=13.sp)
                        OutlinedButton(onClick={targetRole=role; fontPicker.launch(arrayOf("*/*"))},
                            modifier=Modifier.fillMaxWidth(),enabled=!importingFont) { Text(if(importingFont)"폰트 불러오는 중…" else "＋ TTF / OTF 파일 불러오기") }
                        if(importingFont) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if(fontMessage.isNotBlank()) Text(fontMessage,color=Muted,fontSize=12.sp)
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected=look.fontId==null,onClick={change(look.copy(fontId=null))},label={Text("기본 폰트")})
                            fonts.forEach { f ->
                                FilterChip(selected=look.fontId==f.id,onClick={change(look.copy(fontId=f.id))},
                                    label={Text(f.name,maxLines=1)})
                            }
                        }
                        TextButton(onClick={
                            update(d.copy(typography=availableRoles.associateWith { r ->
                                (d.typography[r] ?: TextLook()).copy(fontId=look.fontId)
                            }))
                        },enabled=!importingFont,modifier=Modifier.fillMaxWidth()) { Text("이 폰트를 모든 글씨에 적용") }
                        Text("폰트에 한글 글자가 없으면 한글은 기기 기본 글꼴로 표시될 수 있어.",color=Muted,fontSize=12.sp)
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Text("크기 · ${role.label}",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                            Text("${look.size}%",color=Lime,fontWeight=FontWeight.Bold)
                        }
                        Slider(value=look.size.toFloat(),onValueChange={change(look.copy(size=it.roundToLong().toInt().coerceIn(50,180)))},
                            valueRange=50f..180f,steps=25)
                        Text("100%가 기본 크기야. 넓이를 넘으면 자동으로 맞춰져.",color=Muted,fontSize=12.sp)
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Text("글씨 색상",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                            TextButton(onClick={change(look.copy(color=null))}) { Text(if(look.color==null)"기본 색상 사용 중" else "기본 색상") }
                        }
                        palette.chunked(6).forEach { colors ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                                colors.forEach { (label,value)->
                                    Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.clickable { change(look.copy(color=value)) }.padding(3.dp)) {
                                        Box(Modifier.size(32.dp).background(Color(value),RoundedCornerShape(8.dp))
                                            .border(if(look.color==value)3.dp else 1.dp,if(look.color==value)Lime else Muted,RoundedCornerShape(8.dp)))
                                        Text(label,fontSize=10.sp,color=Muted)
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(hex,{hex=it.take(7)},Modifier.weight(1f),label={Text("직접 입력 · HEX")},placeholder={Text("FFFFFF")},singleLine=true)
                            Button(onClick={parsed?.let { change(look.copy(color=it)) }},enabled=parsed!=null) { Text("적용") }
                        }
                        OutlinedButton(onClick={change(TextLook())},modifier=Modifier.fillMaxWidth()) { Text("이 글씨만 초기화") }
                        TextButton(onClick={update(d.copy(typography=emptyMap()))},modifier=Modifier.fillMaxWidth()) { Text("모든 글씨 기본값") }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
    }
}
@Composable
private fun WaveColorPicker(color:Int,enabled:Boolean,onColor:(Int)->Unit,onReset:()->Unit) {
    val palette=listOf(0xff30241e,0xff111111,0xffffffff,0xffb94b16,0xffef4444,0xffd4ff4a,
        0xff22c55e,0xff3b82f6,0xffa855f7,0xffec4899).map { it.toInt() }
    var hex by remember(color) { mutableStateOf(String.format(java.util.Locale.US,"%06X",color and 0xffffff)) }
    val parsed=hex.trim().removePrefix("#").takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }
        ?.toLongOrNull(16)?.let { (it or 0xff000000L).toInt() }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text("파형 색상",Modifier.weight(1f),fontWeight=FontWeight.Bold)
        TextButton(onClick=onReset,enabled=enabled) { Text("기본 색상") }
    }
    palette.chunked(5).forEach { colors ->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
            colors.forEach { swatch ->
                Box(Modifier.size(40.dp).background(Color(swatch),RoundedCornerShape(8.dp))
                    .border(if(swatch==color)3.dp else 1.dp,if(swatch==color)Lime else Muted,RoundedCornerShape(8.dp))
                    .clickable(enabled=enabled) { onColor(swatch) })
            }
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(hex,{hex=it.take(7)},Modifier.weight(1f),label={Text("파형 HEX 색상")},singleLine=true,enabled=enabled)
        Button(onClick={parsed?.let(onColor)},enabled=enabled&&parsed!=null) { Text("적용") }
    }
}
@Composable
private fun FadeSlider(label:String,ms:Long,enabled:Boolean,onChange:(Long)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),fontSize=14.sp)
        Text(if(ms==0L) "꺼짐" else "${templateSeconds(ms)}초",color=Lime,fontWeight=FontWeight.Bold)
    }
    Slider(value=ms.toFloat(),onValueChange={onChange(((it/100).roundToLong()*100).coerceIn(0L,3000L))},
        valueRange=0f..3000f,steps=29,enabled=enabled)
}
private suspend fun playTemplateCard(context:android.content.Context,c:TemplateCard,volume:Float,fadeEnabled:Boolean,startOffsetMs:Long,onPosition:(Long)->Unit) {
    val offset=startOffsetMs.coerceIn(0L,c.durationMs)
    if(offset>=c.durationMs) { onPosition(c.durationMs);return }
    if(c.audio.isBlank()) {
        val started=android.os.SystemClock.elapsedRealtime()
        while(true) {
            val elapsed=(offset+android.os.SystemClock.elapsedRealtime()-started).coerceAtMost(c.durationMs)
            onPosition(elapsed)
            if(elapsed>=c.durationMs) break
            delay(16)
        }
        return
    }
    val player=MediaPlayer()
    try {
        player.setDataSource(context,Uri.parse(c.audio))
        val envelope=FadeEnvelope(c.durationMs,if(fadeEnabled)c.fadeInMs else 0L,if(fadeEnabled)c.fadeOutMs else 0L,volume)
        val initial=envelope.gainAt(offset)
        player.setVolume(initial,initial)
        suspendCancellableCoroutine<Unit> { cont->
            player.setOnErrorListener { _,_,_->if(cont.isActive)cont.resumeWithException(IllegalStateException("음원을 재생할 수 없어."));true }
            player.setOnPreparedListener { p->p.seekTo(c.startMs+offset,MediaPlayer.SEEK_CLOSEST) }
            player.setOnSeekCompleteListener { p->if(cont.isActive){p.start();cont.resume(Unit)} }
            player.prepareAsync()
        }
        val end = c.startMs + c.durationMs
        // Use actual media time so the envelope and trim stay aligned even if playback stalls.
        val started=android.os.SystemClock.elapsedRealtime()
        while(true) {
            val position=player.currentPosition.toLong()
            val local=(position-c.startMs).coerceAtLeast(0L)
            onPosition(local.coerceAtMost(c.durationMs))
            val gain=envelope.gainAt(local)
            player.setVolume(gain,gain)
            if(position>=end || (!player.isPlaying && android.os.SystemClock.elapsedRealtime()-started>500)) { onPosition(c.durationMs);break }
            delay(15)
        }
    } finally { player.release() }
}
