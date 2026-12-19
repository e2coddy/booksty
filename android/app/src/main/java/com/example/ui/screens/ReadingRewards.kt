package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Color as AColor
import androidx.core.content.FileProvider
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

@Composable fun AchievementMedal(index:Int,name:String,value:Int,target:Int) {
    val unlocked=value>=target
    val tint=listOf(Color(0xFFB69BDD),Color(0xFFE1B55F),Color(0xFF73BDAA),Color(0xFF7DADD7),Color(0xFFDC91B7),Color(0xFFE88C71))[index%6]
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(62.dp)) {
                val r=size.minDimension/2; val c=center; val metal=if(unlocked)tint else Color(0xFF93929E)
                val ribbon=Path().apply { moveTo(c.x-r*.45f,c.y+r*.35f);lineTo(c.x-r*.65f,c.y+r*.98f);lineTo(c.x,c.y+r*.76f);lineTo(c.x+r*.65f,c.y+r*.98f);lineTo(c.x+r*.45f,c.y+r*.35f);close() }
                drawPath(ribbon,metal.copy(alpha=.7f));drawCircle(Brush.radialGradient(listOf(Color.White,metal),c,r*.78f),r*.78f,c);drawCircle(metal,r*.68f,c,style=Stroke(r*.07f));drawCircle(Color(0xFF574466),r*.50f,c)
                val star=Path().apply { for(i in 0 until 10){val angle=i*Math.PI/5-Math.PI/2; val radius=if(i%2==0)r*.43f else r*.21f;val x=c.x+cos(angle).toFloat()*radius;val y=c.y+sin(angle).toFloat()*radius;if(i==0)moveTo(x,y)else lineTo(x,y)};close() }
                if(index%3==0)drawPath(star,metal) else if(index%3==1){drawLine(metal,Offset(c.x-r*.28f,c.y-r*.20f),Offset(c.x,c.y-r*.06f),r*.11f);drawLine(metal,Offset(c.x,c.y-r*.06f),Offset(c.x+r*.28f,c.y-r*.20f),r*.11f);drawLine(metal,Offset(c.x,c.y-r*.06f),Offset(c.x,c.y+r*.30f),r*.11f);drawLine(metal,Offset(c.x-r*.28f,c.y-r*.20f),Offset(c.x-r*.28f,c.y+r*.18f),r*.11f);drawLine(metal,Offset(c.x+r*.28f,c.y-r*.20f),Offset(c.x+r*.28f,c.y+r*.18f),r*.11f)} else {drawCircle(metal,r*.27f,c,style=Stroke(r*.12f));drawCircle(metal,r*.09f,c)}
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(name,style=MaterialTheme.typography.titleMedium)
                Text(if(unlocked) "Получено" else "$value / $target",style=MaterialTheme.typography.labelMedium)
                LinearProgressIndicator(progress={ (value.toFloat()/target.coerceAtLeast(1)).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
            }
        }
    }
}

internal fun shareReadingCard(context:Context, period:String,pages:Int,days:Int,books:Int,xp:Int,timeLabel:String) {
    val bitmap=Bitmap.createBitmap(1080,1350,Bitmap.Config.ARGB_8888)
    val c=AndroidCanvas(bitmap); val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader=LinearGradient(0f,0f,1080f,1350f,intArrayOf(AColor.rgb(36,25,54),AColor.rgb(91,58,119),AColor.rgb(39,60,78)),null,Shader.TileMode.CLAMP)
    c.drawRect(0f,0f,1080f,1350f,paint);paint.shader=null
    fun text(s:String,x:Float,y:Float,size:Float,color:Int,bold:Boolean=false){paint.color=color;paint.textSize=size;paint.typeface=Typeface.create("sans-serif",if(bold)Typeface.BOLD else Typeface.NORMAL);c.drawText(s,x,y,paint)}
    val white=AColor.WHITE;val lavender=AColor.rgb(221,201,255);val gold=AColor.rgb(247,210,143)
    for(i in 0..18){paint.color=if(i%3==0)gold else lavender;paint.alpha=65+(i%4)*35;c.drawCircle(45f+(i*173%990),38f+(i*257%1250),3f+(i%3)*3,paint)};paint.alpha=255
    text("BOOKSTY",78f,125f,48f,gold,true);text("Мои итоги чтения",78f,235f,72f,white,true);text(period,78f,315f,52f,lavender)
    val tiles=listOf(pages.toString() to "страниц",days.toString() to "дней чтения",books.toString() to "книг в истории",xp.toString() to "XP за страницы")
    tiles.forEachIndexed { i,(v,label) -> val x=78f+(i%2)*477f;val y=410f+(i/2)*320f;paint.color=AColor.argb(48,255,255,255);c.drawRoundRect(x,y,x+447f,y+276f,32f,32f,paint);text(v,x+28f,y+112f,68f,white,true);text(label,x+28f,y+185f,35f,lavender) }
    text("Время чтения: $timeLabel",78f,1100f,38f,white,true)
    text("Каждая страница — новое приключение",78f,1190f,37f,gold);text("По сохранённой истории чтения",78f,1252f,30f,lavender)
    val dir=File(context.cacheDir,"reading_cards").apply { mkdirs() };val file=File(dir,"booksty-summary.png")
    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) };bitmap.recycle()
    val uri=FileProvider.getUriForFile(context,"${context.packageName}.readingcards",file)
    val intent=Intent(Intent.ACTION_SEND).apply { type="image/png";putExtra(Intent.EXTRA_STREAM,uri);clipData=android.content.ClipData.newRawUri("Booksty",uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    context.startActivity(Intent.createChooser(intent,"Поделиться итогами"))
}
