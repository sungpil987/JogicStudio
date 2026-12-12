package com.jogic.studio

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
internal fun CustomLayoutScreen(draft:TemplateDraft,index:Int,update:(TemplateDraft)->Unit,close:()->Unit,modifier:Modifier,previewPositionMs:Long=0L) {
    val context=LocalContext.current
    val video=draft.style==TemplateStyle.VIDEO_CUSTOM
    val availableLayers=CustomLayer.entries.filter { if(video) it!=CustomLayer.COVER else it!=CustomLayer.VIDEO }
    var selected by rememberSaveable { mutableStateOf(if(video)CustomLayer.VIDEO else CustomLayer.TITLE) }
    var colorTarget by rememberSaveable { mutableStateOf("배경") }
    var message by remember { mutableStateOf("") }
    val latestDraft by rememberUpdatedState(draft)
    val latestUpdate by rememberUpdatedState(update)
    val layout=draft.custom
    val indicator=selected==CustomLayer.WAVE || selected==CustomLayer.PROGRESS
    val box=if(indicator)draft.indicatorBox(selected) else layout.box(selected)
    fun change(next:CustomLayout) { update(draft.copy(custom=next)) }
    fun changeBox(next:LayerBox) { change(layout.withBox(selected,next)) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri->
        if(uri!=null) try {
            context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val latest=latestDraft
            latestUpdate(latest.copy(custom=latest.custom.copy(backgroundImage=uri.toString())))
            message=""
        } catch(_:Exception) { message="배경 이미지를 불러오지 못했어." }
    }
    val currentColor=when(colorTarget) {
        "배경"->layout.background
        "글씨"->layout.foreground
        "포인트"->layout.accent
        else->layout.waveColor
    }
    var hex by remember(colorTarget,currentColor) { mutableStateOf(String.format(java.util.Locale.US,"%06X",currentColor and 0xffffff)) }
    val parsed=hex.trim().removePrefix("#").takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }
        ?.toLongOrNull(16)?.let { (it or 0xff000000L).toInt() }
    fun pickColor(value:Int) {
        change(when(colorTarget) {
            "배경"->layout.copy(background=value)
            "글씨"->layout.copy(foreground=value)
            "포인트"->layout.copy(accent=value)
            else->layout.copy(waveColor=value)
        })
    }
    Surface(modifier.fillMaxSize(),color=Ink) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val previewHeight=minOf(310.dp,maxHeight*.42f,(maxWidth-32.dp)*(16f/9f))
            val showPreview=maxHeight>360.dp
            Column(Modifier.fillMaxSize().padding(horizontal=16.dp,vertical=8.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if(video)"영상 커스텀 디자인" else "커스텀 디자인",fontSize=20.sp,fontWeight=FontWeight.Black)
                        Text("선택한 요소를 드래그하거나 슬라이더로 조절",fontSize=11.sp,color=Muted)
                    }
                    TextButton(onClick=close) { Text("완료") }
                }
                if(showPreview) Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                    Box(Modifier.height(previewHeight).aspectRatio(9f/16)) {
                        TemplateImage(draft,index,Modifier.fillMaxSize(),renderWidth=720,playheadMs=maxOf(previewPositionMs,if(index==0)PicksMotion.introEnd(draft.cards[0].durationMs) else 0L))
                        Canvas(Modifier.fillMaxSize().pointerInput(selected) {
                            var px=0f;var py=0f
                            detectDragGestures(onDragStart={
                                val b=if(indicator)latestDraft.indicatorBox(selected) else latestDraft.custom.box(selected);px=b.x.toFloat();py=b.y.toFloat()
                            }) { event,amount ->
                                event.consume()
                                val current=latestDraft
                                val old=if(indicator)current.indicatorBox(selected) else current.custom.box(selected)
                                px=(px+amount.x*100f/size.width.coerceAtLeast(1)).coerceIn(0f,(100-old.w).toFloat())
                                py=(py+amount.y*100f/size.height.coerceAtLeast(1)).coerceIn(0f,(100-old.h).toFloat())
                                val moved=if(selected==CustomLayer.COVER || selected==CustomLayer.VIDEO) {
                                    val area=old.mediaArea ?: MediaArea.from(VideoGeometry.window(old))
                                    area.move(x=px,y=py).toLayerBox(old.visible)
                                } else old.copy(x=px.roundToInt(),y=py.roundToInt(),mediaArea=null)
                                if(moved!=old) latestUpdate(current.copy(custom=current.custom.withBox(selected,moved)))
                            }
                        }) {
                            val sx=size.width/100f;val sy=size.height/100f
                            val pos=Offset(box.x*sx,box.y*sy)
                            val rect=Size(box.w*sx,box.h*sy)
                            drawRect(Color.Black.copy(alpha=.75f),pos,rect,style=Stroke(4.dp.toPx()))
                            drawRect(Lime,pos,rect,style=Stroke(1.5.dp.toPx()))
                        }
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    Text("01 / 배치할 요소",fontWeight=FontWeight.Bold,color=Muted)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        availableLayers.forEach { layer ->
                            FilterChip(selected=selected==layer,onClick={selected=layer},label={Text(layer.label+(if((if(layer==CustomLayer.WAVE || layer==CustomLayer.PROGRESS)draft.indicatorBox(layer) else layout.box(layer)).visible)"" else " · 숨김"))})
                        }
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("${selected.label} 표시",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                        Switch(checked=box.visible,onCheckedChange={changeBox(box.copy(visible=it))})
                    }
                    if(selected==CustomLayer.WAVE && !draft.waveform)
                        Text("메인 편집 화면의 오디오 파형도 켜야 영상에 나타나.",color=Muted,fontSize=12.sp)
                    if(selected!=CustomLayer.COVER && selected!=CustomLayer.WAVE && selected!=CustomLayer.PROGRESS && selected!=CustomLayer.VIDEO) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("가운데 정렬",Modifier.weight(1f))
                        Switch(checked=box.centered,onCheckedChange={changeBox(box.copy(centered=it))})
                    }
                    if(selected==CustomLayer.VIDEO || selected==CustomLayer.COVER) {
                        val area=box.mediaArea ?: MediaArea.from(VideoGeometry.window(box))
                        fun setArea(next:MediaArea) { changeBox(next.toLayerBox(box.visible)) }
                        PositionSlider("오른쪽 여백",area.rightMargin.roundToInt(),0,100-area.width) { setArea(area.move(x=(100-area.width-it).toFloat())) }
                        PositionSlider("상하 위치",area.y.roundToInt(),0,100-area.height) { setArea(area.move(y=it.toFloat())) }
                        PositionSlider("비율 유지 · 크기",area.uniformSize,area.minUniformSize,100) { setArea(area.resizeUniform(it)) }
                        OutlinedButton(onClick={setArea(area.centered())},modifier=Modifier.fillMaxWidth()) { Text("화면 정중앙에 맞추기") }
                        OutlinedButton(onClick={update(draft.fullMediaArea(index))},modifier=Modifier.fillMaxWidth()) { Text("화면 꽉 채우기") }
                    } else {
                        PositionSlider("좌우 위치",box.x,0,100-box.w) { changeBox(box.copy(x=it)) }
                        PositionSlider("상하 위치",box.y,0,100-box.h) { changeBox(box.copy(y=it)) }
                        PositionSlider("가로 크기",box.w,5,100) { changeBox(box.copy(w=it)) }
                        PositionSlider("세로 크기",box.h,2,100) { changeBox(box.copy(h=it)) }
                    }
                    if(selected==CustomLayer.VIDEO || (selected==CustomLayer.COVER && draft.cards[index].coverVideo.isNotBlank())) {
                        val card=draft.cards[index]
                        val cover=selected==CustomLayer.COVER
                        PositionSlider("영상 확대·축소",if(cover)card.coverVideoSize else card.videoSize,VideoGeometry.MIN_ZOOM,VideoGeometry.MAX_ZOOM) { percent ->
                            val current=latestDraft
                            latestUpdate(current.copy(cards=current.cards.mapIndexed { n,c -> if(n==index) { if(cover)c.copy(coverVideoSize=percent) else c.copy(videoSize=percent) } else c }))
                        }
                        Text("영상을 배치하고 확대해도 글씨는 위에 표시돼.",color=Muted,fontSize=12.sp)
                    }
                    draft.style.editableTextSlots().firstOrNull { it.layer==selected }?.let { slot ->
                        OutlinedTextField(draft.slotValue(index,slot),{update(draft.withSlotValue(index,slot,it))},
                            Modifier.fillMaxWidth(),label={Text(slot.label)},maxLines=if(slot==TextSlot.DETAIL)3 else 2)
                    }
                    Text("글자 크기·개별 색과 폰트는 기존 ‘글씨 · 폰트 설정’에서 바꿀 수 있어.",color=Muted,fontSize=12.sp)
                    OutlinedButton(onClick={if(indicator)update(draft.withIndicatorBox(selected,null)) else changeBox(defaultLayer(selected))},modifier=Modifier.fillMaxWidth()) { Text("선택 요소 배치 초기화") }
                    HorizontalDivider()
                    Text("02 / 배경과 색상",fontWeight=FontWeight.Bold,color=Muted)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        listOf("배경","글씨","포인트","파형").forEach { name ->
                            FilterChip(selected=colorTarget==name,onClick={colorTarget=name},label={Text(name)})
                        }
                    }
                    val palette=listOf(0xff171717,0xfff8f7f4,0xffe8e0ce,0xffd4ff4a,0xffef4444,0xffffa46c,
                        0xff79e2d1,0xff8ca7ff,0xffb8a1ff,0xffff80ad).map { it.toInt() }
                    palette.chunked(5).forEach { row ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                            row.forEach { color ->
                                Box(Modifier.size(43.dp).background(Color(color),RoundedCornerShape(9.dp))
                                    .border(if(color==currentColor)3.dp else 1.dp,if(color==currentColor)Lime else Muted,RoundedCornerShape(9.dp))
                                    .clickable { pickColor(color) })
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(hex,{hex=it.take(7)},Modifier.weight(1f),label={Text("HEX 색상")},singleLine=true)
                        Button(onClick={parsed?.let { pickColor(it) }},enabled=parsed!=null) { Text("적용") }
                    }
                    OutlinedButton(onClick={picker.launch(arrayOf("image/*"))},modifier=Modifier.fillMaxWidth()) {
                        Text(if(layout.backgroundImage.isBlank())"배경 사진 불러오기" else "배경 사진 변경")
                    }
                    if(layout.backgroundImage.isNotBlank()) TextButton(onClick={change(layout.copy(backgroundImage=""))},modifier=Modifier.fillMaxWidth()) { Text("배경 사진 제거") }
                    if(message.isNotBlank()) Text(message,color=Muted,fontSize=12.sp)
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun PositionSlider(label:String,value:Int,min:Int,max:Int,onChange:(Int)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),fontSize=13.sp)
        Text("$value%",color=Lime,fontWeight=FontWeight.Bold,fontSize=13.sp)
    }
    Slider(value=value.toFloat().coerceIn(min.toFloat(),max.coerceAtLeast(min+1).toFloat()),
        onValueChange={onChange(it.roundToInt().coerceIn(min,max))},valueRange=min.toFloat()..max.coerceAtLeast(min+1).toFloat(),enabled=max>min)
}
