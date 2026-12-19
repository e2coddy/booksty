package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.data.model.PetMood

// The actual face is drawn differently, not covered by a separate emotion icon.
internal fun DrawScope.drawPetFace(u:Float,left:Float,right:Float,y:Float,mouthY:Float,mood:PetMood,blink:Float,ink:Color,drawMouth:Boolean=true) {
    fun p(x:Float,y:Float)=Offset(x*u,y*u)
    fun curve(x:Float,y:Float,mx:Float,my:Float,ex:Float,ey:Float,color:Color=ink,width:Float=2.8f) {
        val path=Path().apply { moveTo(x*u,y*u); quadraticTo(mx*u,my*u,ex*u,ey*u) }
        drawPath(path,color,style=Stroke(width*u,cap=StrokeCap.Round))
    }
    val center=(left+right)/2
    for(x in listOf(left,right)) {
        val closed=mood==PetMood.SLEEPING || mood==PetMood.LOVED || blink<.25f
        if(closed) curve(x-8,y,x,y+(if(mood==PetMood.LOVED) -10 else 7),x+8,y)
        else {
            val height=(when(mood) { PetMood.SURPRISED -> 28f; PetMood.ANGRY -> 14f; PetMood.SAD,PetMood.LONELY,PetMood.WAITING -> 17f; else -> 24f }*blink).coerceAtLeast(3f)
            drawOval(ink,p(x-8,y-height/2),Size(16*u,height*u))
            drawCircle(Color.White,2.8f*u,p(x-3,y-height*.23f))
            if(mood==PetMood.ANGRY) drawLine(ink,p(x-10,y-13+(if(x==left) -3 else 5)),p(x+10,y-13+(if(x==left) 5 else -3)),3.4f*u,StrokeCap.Round)
            if(mood in listOf(PetMood.SAD,PetMood.LONELY,PetMood.CRYING,PetMood.WAITING)) curve(x-9,y-16,x,y-20+(if(x==left) 3 else -3),x+9,y-16+(if(x==left) -4 else 4))
        }
        if(mood==PetMood.CRYING) {
            val tear=Path().apply { moveTo((x+5)*u,(y+8)*u); quadraticTo((x-5)*u,(y+28)*u,(x+5)*u,(y+30)*u); quadraticTo((x+15)*u,(y+28)*u,(x+5)*u,(y+8)*u); close() }
            drawPath(tear,Color(0xFF68BCEB)); drawCircle(Color.White,2*u,p(x+4,y+24))
        }
    }
    if(!drawMouth) return
    when(mood) {
        PetMood.SURPRISED -> drawOval(ink,p(center-5,mouthY-4),Size(10*u,13*u))
        PetMood.SLEEPING -> drawOval(ink,p(center-4,mouthY),Size(8*u,5*u))
        PetMood.CRYING -> curve(center-10,mouthY+4,center,mouthY-9,center+10,mouthY+4)
        PetMood.SAD,PetMood.LONELY,PetMood.WAITING,PetMood.ANGRY -> curve(center-9,mouthY+4,center,mouthY-6,center+9,mouthY+4)
        else -> curve(center-10,mouthY,center,mouthY+10,center+10,mouthY)
    }
}
