package com.example.ui.components

import com.example.data.model.PetMood
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate

// Shared coordinate system keeps accessories attached as each creature grows.
internal fun DrawScope.drawMythicalPet(u: Float, stage: Int, gear: List<String>, id: String, tint: Color, mood: PetMood = PetMood.HAPPY, blink: Float = 1f, motion: Float = 0f) {
    val age = stage.coerceIn(1,13)
    val ink = lerp(tint, Color(0xFF38294D), .65f)
    val pale = lerp(tint, Color.White, .65f)
    val gold = Color(0xFFF4CF78)
    fun p(x: Float,y: Float)=Offset(x*u,y*u)
    fun oval(x: Float,y: Float,w: Float,h: Float,c: Color, edge: Boolean=true) {
        drawOval(c,p(x,y),Size(w*u,h*u))
        if(edge) drawOval(ink,p(x,y),Size(w*u,h*u),style=Stroke(3.5f*u))
    }
    fun shape(c: Color,vararg xy: Float) {
        val path=Path().apply { moveTo(xy[0]*u,xy[1]*u); for(i in 2 until xy.size step 2) lineTo(xy[i]*u,xy[i+1]*u); close() }
        drawPath(path,c); drawPath(path,ink,style=Stroke(3f*u))
    }
    fun line(x: Float,y: Float,a: Float,b: Float,c: Color=ink,w: Float=3f) = drawLine(c,p(x,y),p(a,b),w*u)
    fun star(x: Float,y: Float,r: Float,c: Color=gold) { shape(c,x,y-r,x+r*.25f,y-r*.25f,x+r,y,x+r*.25f,y+r*.25f,x,y+r,x-r*.25f,y+r*.25f,x-r,y,x-r*.25f,y-r*.25f) }
    val bird=id=="phoenix" || id=="griffin"
    val horse=id=="unicorn" || id=="pegasus"
    val fox=id=="kitsune"
    val sea=id=="leviathan"
    val lion=id=="chimera"
    val dragon=id in listOf("rose","ice","wyvern")
    val feather=bird || id=="pegasus"
    val winged=feather || dragon || "wings" in gear
    val growth=.77f+age*.017f
    scale(growth,growth,p(160f,170f)) {
        if(age>=8 || "stars" in gear) drawCircle(Brush.radialGradient(listOf(tint.copy(alpha=.48f),Color.Transparent),p(160f,160f),145*u),145*u,p(160f,160f))
        if("constellation" in gear || age==13) { for(i in 0..5) { val x=42f+i*47; val y=42f+(i%2)*19; star(x,y,5f); if(i<5) line(x,y,x+47,42f+((i+1)%2)*19,gold,1.5f) } }
        if(fox) { for(i in 0 until (1+age*8/13)) { val x=52f+i*18; oval(x,140f-(i%3)*15,46f,115f,tint); oval(x+7,140f-(i%3)*15,32f,35f,pale,false) } }
        if(sea) { oval(77f,193f,166f,83f,tint); shape(tint,205f,245f,275f,200f,267f,246f,291f,269f,221f,265f) }
        if(id=="phoenix") for(i in 0..4) shape(lerp(tint,gold,i*.13f),125f+i*13,210f,65f+i*39,286f,145f+i*13,257f)
        if(lion) { oval(205f,195f,58f,25f,tint); oval(245f,178f,32f,38f,pale); }
        if(winged) for(side in listOf(-1f,1f)) rotate(side * motion * (if(mood==PetMood.HAPPY || mood==PetMood.LOVED) 7f else 2f),p(160f+side*40,195f)) {
            val tip=160f+side*(87f+age*2f)
            if(feather) { for(i in 0..4) { val x=if(side<0) tip+i*12 else tip-i*12-28; oval(x,111f+i*12,28f,83f-i*5,pale) } }
            else shape(pale,160f+side*40,195f,tip,94f,tip+side*8,178f,160f+side*70,160f,160f+side*51,210f)
        }
        if("cape" in gear) shape(Color(0xFF8155B4),113f,178f,207f,178f,246f,274f,74f,274f)
        if(!sea) { oval(95f,230f,51f,43f,tint); oval(174f,230f,51f,43f,tint) }
        oval(100f,158f,120f,111f,tint); oval(127f,184f,66f,73f,pale,false)
        if(horse || lion || fox || dragon) { shape(tint,105f,130f,95f,69f,139f,112f); shape(tint,215f,130f,225f,69f,181f,112f); shape(pale,108f,108f,104f,83f,126f,111f); shape(pale,212f,108f,216f,83f,194f,111f) }
        if(lion) for(i in 0..7) { val a=i*Math.PI/4; oval(132f+(kotlin.math.cos(a)*54).toFloat(),124f+(kotlin.math.sin(a)*45).toFloat(),56f,52f,lerp(tint,ink,.2f)) }
        oval(94f,98f,132f,111f,if(id=="griffin") pale else tint)
        if(horse) { for(i in 0..3) oval(105f+i*23,91f-i*3,35f,35f,pale); oval(124f,155f,72f,46f,pale); if(id=="unicorn") shape(gold,145f,107f,160f,49f-age,175f,107f) }
        if(dragon || sea || lion) for(side in listOf(-1f,1f)) shape(if(id=="ice") pale else gold,160f+side*35,112f,160f+side*(42+age),76f-age,160f+side*14,105f)
        if(bird) { for(i in 0..2) shape(if(id=="phoenix") gold else pale,140f+i*13,107f,130f+i*18,67f-age,158f+i*13,105f); shape(gold,145f,160f,175f,160f,160f,182f) }
        if(fox) { shape(pale,100f,150f,160f,180f,220f,150f,198f,192f,160f,205f,122f,192f); oval(152f,174f,16f,10f,ink,false) }
        if(!bird && !fox && !horse) oval(140f,166f,40f,23f,pale,false)
        for(x in listOf(125f,183f)) oval(x-9,165f,16f,9f,Color(0xFFE8A6C6),false)
        drawPetFace(u,132.5f,190.5f,148.5f,if(bird) 176f else 185f,mood,blink,ink,drawMouth=!bird)
        if(bird && mood in listOf(PetMood.CRYING,PetMood.SURPRISED,PetMood.ANGRY)) drawOval(ink,p(153f,168f),Size(14*u,8*u))
        for(i in 0 until age) { val x=139f+(i%4)*14; val y=215f+(i/4)*10; drawCircle(gold,(2f+age*.07f)*u,p(x,y)) }
        if(age>=10) star(160f,120f,6f+age*.3f)
        if("scarf" in gear) { oval(111f,193f,98f,16f,Color(0xFFAA88DA)); shape(Color(0xFFAA88DA),180f,202f,196f,202f,207f,238f,188f,233f) }
        if("glasses" in gear) { for(x in listOf(118f,176f)) drawOval(ink,p(x,132f),Size(30*u,32*u),style=Stroke(3*u)); line(148f,145f,176f,145f) }
        if("crown" in gear) shape(gold,135f,96f,130f,69f,148f,80f,160f,61f,173f,80f,190f,69f,185f,96f)
        if("garland" in gear) for(i in 0..4) { oval(111f+i*20,96f,17f,15f,Color(0xFFF1A8C9)); drawCircle(gold,3*u,p(119f+i*20,103f)) }
        if("book" in gear) { shape(Color(0xFF8155B4),119f,230f,160f,237f,201f,230f,201f,263f,160f,270f,119f,263f); line(160f,237f,160f,270f,pale) }
        if("crystal" in gear) shape(Color(0xFF9DE5EF),230f,209f,242f,193f,254f,209f,242f,233f)
        if("moon" in gear) { drawCircle(gold,11*u,p(160f,216f)); drawCircle(pale,8*u,p(165f,212f)) }
        if("halo" in gear) drawOval(gold,p(119f,43f),Size(82*u,19*u),style=Stroke(4*u))
        if("legend" in gear) { drawCircle(gold,13*u,p(205f,217f)); star(205f,217f,8f,Color.White) }
    }
}
