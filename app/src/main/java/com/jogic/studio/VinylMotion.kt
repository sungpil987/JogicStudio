package com.jogic.studio

import android.content.Context
import android.graphics.*
import android.net.Uri

internal enum class VinylArt(val label:String) {
    BLACK("검정 LP"), LABEL("중앙 라벨에 커버"), PICTURE("원형 전체 커버")
}

internal data class VinylGeometry(val sleeveX:Float,val sleeveY:Float,val sleeveSize:Float,
                                  val centerX:Float,val centerY:Float,val radius:Float) {
    // The sleeve is the foreground; only the part to its right is visible.
    val visibleDiscLeft get()=if(sleeveSize>0f) sleeveX+sleeveSize else centerX-radius
    companion object {
        fun forPicks(show:Boolean)=forSleeve(show).let {
            if(show)it.copy(sleeveY=616f,centerY=900f) else it.copy(centerY=900f)
        }
        fun forSleeve(show:Boolean)=if(show)
            VinylGeometry(121f,576f,568f,689f,860f,270f)
        else VinylGeometry(0f,0f,0f,540f,854f,350f)
    }
}
internal fun vinylAngle(ms:Long):Float = ((ms.coerceAtLeast(0L)%1800L)*360f/1800f)

/** One decoded asset per card. All rotation is a cheap canvas transform. */
internal fun loadVinylDisc(context:Context,card:TemplateCard,mode:VinylArt):Bitmap {
    val bitmap=Bitmap.createBitmap(720,720,Bitmap.Config.ARGB_8888)
    try {
        val canvas=Canvas(bitmap)
        val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        fun circle(radius:Float,color:Int) {
            p.color=color;p.shader=null;p.style=Paint.Style.FILL
            canvas.drawCircle(360f,360f,radius,p)
        }
        fun art(radius:Float) {
            if(card.cover.isBlank()) return
            val source=decodeTemplateImage(context,Uri.parse(card.cover))
            try {
                val side=minOf(source.width,source.height)
                val x=(source.width-side)/2;val y=(source.height-side)/2
                canvas.save()
                canvas.clipPath(Path().apply { addCircle(360f,360f,radius,Path.Direction.CW) })
                p.color=Color.WHITE;p.shader=null
                canvas.drawBitmap(source,Rect(x,y,x+side,y+side),RectF(360f-radius,360f-radius,360f+radius,360f+radius),p)
                canvas.restore()
            } finally { source.recycle() }
        }
        circle(356f,0xff211e1d.toInt())
        if(mode==VinylArt.PICTURE) art(347f)
        // Fine grooves and a rotating, asymmetric reflection make even plain black vinyl visibly spin.
        p.style=Paint.Style.STROKE;p.strokeWidth=1.4f
        for(r in 125..347 step 8) {
            p.color=if(mode==VinylArt.PICTURE)0x44000000 else 0xff413b38.toInt()
            canvas.drawCircle(360f,360f,r.toFloat(),p)
        }
        p.strokeWidth=5f;p.strokeCap=Paint.Cap.ROUND
        for(r in 155..340 step 16) {
            p.color=if(mode==VinylArt.PICTURE)0x55ffffff else 0x55d2c3b3
            canvas.drawArc(360f-r,360f-r,360f+r,360f+r,18f+r/9f,25f,false,p)
            p.color=0x225b524d
            canvas.drawArc(360f-r,360f-r,360f+r,360f+r,196f+r/10f,40f,false,p)
        }
        p.strokeCap=Paint.Cap.BUTT
        if(mode!=VinylArt.PICTURE || card.cover.isBlank()) {
            circle(112f,0xffefab75.toInt())
            if(mode==VinylArt.LABEL) art(108f)
            if(mode!=VinylArt.LABEL || card.cover.isBlank()) {
                p.color=0xff38281f.toInt();p.textAlign=Paint.Align.CENTER
                p.typeface=Typeface.create("sans-serif-condensed",Typeface.BOLD);p.textSize=29f
                // No automatic channel branding on the label.
                // Keep the label free of automatic text.
                p.textAlign=Paint.Align.LEFT
                p.strokeWidth=3f;canvas.drawLine(360f,265f,360f,278f,p)
            }
        }
        circle(13f,0xff2c2220.toInt())
        circle(6f,0xffeedcc3.toInt())
        return bitmap
    } catch(e:Exception) { bitmap.recycle();throw e }
}

internal class VinylDiscPainter(private val showSleeve:Boolean) {
    private val geo=VinylGeometry.forSleeve(showSleeve)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bounds=RectF(geo.centerX-geo.radius,geo.centerY-geo.radius,geo.centerX+geo.radius,geo.centerY+geo.radius)
    fun draw(canvas:Canvas,disc:Bitmap,ms:Long,geometry:VinylGeometry=geo) {
        canvas.save()
        // Clip in the fixed VIDEO coordinate system BEFORE rotating. The record spins
        // under the stationary sleeve, rather than covering the album art.
        if(showSleeve) canvas.clipRect(geometry.visibleDiscLeft,0f,1080f,1920f)
        canvas.rotate(vinylAngle(ms),geometry.centerX,geometry.centerY)
        val target=if(geometry==geo)bounds else RectF(geometry.centerX-geometry.radius,geometry.centerY-geometry.radius,geometry.centerX+geometry.radius,geometry.centerY+geometry.radius)
        canvas.drawBitmap(disc,null,target,paint)
        canvas.restore()
    }
}
