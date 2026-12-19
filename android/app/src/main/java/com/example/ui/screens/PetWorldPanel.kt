package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.model.PetCatalog
import com.example.data.model.PetEmotions
import com.example.ui.components.DragonPetOrb
import com.example.ui.viewmodel.BooknestUiState

private data class Furniture(val id:String,val name:String,val xp:Int)
private val furniture=listOf(Furniture("rug","Коврик",0),Furniture("plant","Растение",150),Furniture("shelf","Книжная полка",700),Furniture("lamp","Светильник",2500),Furniture("window","Звёздное окно",6000),Furniture("bed","Мягкая лежанка",1000),Furniture("desk","Письменный стол",1800),Furniture("fireplace","Камин",3500),Furniture("trophy","Витрина наград",5000),Furniture("curtain","Бархатные шторы",7500),Furniture("lights","Гирлянда",11000),Furniture("moon","Лунный мобиль",16000))
@Composable internal fun PetWorldPanel(state:BooknestUiState) {
    val context=LocalContext.current
    val prefs=remember { context.getSharedPreferences("booksty_room",0) }
    val pet=state.pet
    var roomOpen by remember { mutableStateOf(false) }
    var encyclopedia by remember { mutableStateOf(false) }
    var sanctuary by remember { mutableStateOf(false) }
    var visiting by remember { mutableStateOf<String?>(null) }
    var equipped by remember { mutableStateOf(prefs.getStringSet("furniture",setOf("rug")).orEmpty().toSet()) }
    DisposableEffect(prefs) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,key -> if(key=="furniture") equipped=prefs.getStringSet("furniture",setOf("rug")).orEmpty().toSet() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val roomXp=maxOf(pet.xp, pet.collection.keys.maxOfOrNull { pet.archivedXp[it] ?: PetCatalog.MAX_XP } ?: 0)
    val level=PetCatalog.progressForXp(pet.xp).stage.index
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("Мир питомца",style=MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick={roomOpen=!roomOpen},modifier=Modifier.fillMaxWidth()) { Text(if(roomOpen) "Скрыть домик" else "Домик питомца") }
        if(roomOpen) {
            val shown=furniture.filter { it.id in equipped && roomXp>=it.xp }.map { it.id }.toSet()
            val roomColors = MaterialTheme.colorScheme
            Box(Modifier.fillMaxWidth().aspectRatio(1.35f),contentAlignment=Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w=size.width; val h=size.height
                    fun pt(x:Float,y:Float)=Offset(w*x,h*y)
                    fun rect(x:Float,y:Float,a:Float,b:Float,c:Color)=drawRect(c,pt(x,y),Size(w*a,h*b))
                    fun rounded(x:Float,y:Float,a:Float,b:Float,c:Color)=drawRoundRect(c,pt(x,y),Size(w*a,h*b),CornerRadius(w*.018f))
                    fun ellipse(x:Float,y:Float,a:Float,b:Float,c:Color)=drawOval(c,pt(x,y),Size(w*a,h*b))
                    val wood=Color(0xFF71505E); val gold=Color(0xFFE8C27C); val cream=Color(0xFFF7DDBB)
                    drawRect(Brush.verticalGradient(listOf(roomColors.surfaceContainerLow, roomColors.primaryContainer)))
                    for(i in 0..12) { val x=i/12f; drawLine(Color.White.copy(alpha=.08f),pt(x,0f),pt(x,.71f),w*.012f) }
                    rect(0f,.69f,1f,.03f,wood); drawRect(Brush.verticalGradient(listOf(Color(0xFF9D7181),Color(0xFF594553))),pt(0f,.72f),Size(w,h*.28f))
                    for(i in 0..8) drawLine(wood.copy(alpha=.6f),pt(.5f+(i-4)*.055f,.72f),pt((i-4)*.25f+.5f,1f),w*.005f)
                    for(y in listOf(.79f,.89f,.99f)) drawLine(wood,pt(0f,y),pt(1f,y),w*.003f)
                    if("window" in shown) { rounded(.60f,.07f,.30f,.36f,wood); rounded(.62f,.09f,.26f,.32f,Color(0xFF322B58)); drawCircle(cream,w*.045f,pt(.80f,.17f)); for(i in 0..8) drawCircle(gold,w*.004f,pt(.64f+(i*37%20)*.01f,.12f+(i*13%23)*.01f)); rect(.745f,.09f,.012f,.32f,wood);rect(.62f,.245f,.26f,.012f,wood);rounded(.58f,.41f,.34f,.025f,wood) }
                    if("curtain" in shown) { for(x in listOf(.59f,.86f)) rounded(x,.06f,.06f,.39f,roomColors.primary); rect(.58f,.045f,.36f,.018f,gold) }
                    if("rug" in shown) { ellipse(.17f,.75f,.66f,.20f,roomColors.secondary); ellipse(.19f,.77f,.62f,.16f,roomColors.secondaryContainer); ellipse(.23f,.79f,.54f,.12f,roomColors.primaryContainer); for(i in 0..9) drawCircle(gold,w*.006f,pt(.23f+i*.06f,.85f)) }
                    if("shelf" in shown) { rounded(.035f,.13f,.23f,.48f,wood); rect(.055f,.15f,.19f,.42f,Color(0xFF4F3947)); for(j in 0..2) { for(i in 0..5) rounded(.063f+i*.028f,.17f+j*.139f,.023f,.105f-(i%3)*.009f,listOf(Color(0xFFAE8CCC),gold,Color(0xFF7EB4A7),Color(0xFFC87F83))[i%4]);rect(.043f,.28f+j*.139f,.21f,.018f,wood) } }
                    if("desk" in shown) { rounded(.05f,.62f,.25f,.045f,wood);rect(.07f,.65f,.025f,.15f,wood);rect(.25f,.65f,.025f,.15f,wood);rounded(.13f,.57f,.12f,.05f,cream);rect(.185f,.57f,.006f,.05f,wood) }
                    if("bed" in shown) { ellipse(.66f,.72f,.31f,.17f,wood);ellipse(.68f,.73f,.27f,.13f,roomColors.secondaryContainer);ellipse(.83f,.73f,.10f,.07f,cream) }
                    if("plant" in shown) { rounded(.85f,.62f,.12f,.13f,Color(0xFFB77563)); for(i in 0..4) { drawLine(Color(0xFF49715D),pt(.91f,.65f),pt(.84f+i*.034f,.48f+(i%2)*.04f),w*.006f);ellipse(.80f+i*.035f,.44f+i%2*.06f,.09f,.14f,Color(0xFF65A78A)) } }
                    if("lamp" in shown) { drawCircle(Brush.radialGradient(listOf(gold.copy(alpha=.42f),Color.Transparent),pt(.32f,.49f),w*.21f),w*.21f,pt(.32f,.49f)); rect(.315f,.48f,.015f,.27f,wood);ellipse(.28f,.74f,.09f,.03f,wood); rounded(.255f,.39f,.13f,.12f,cream) }
                    if("fireplace" in shown) { rounded(.36f,.11f,.22f,.32f,wood); rounded(.39f,.18f,.16f,.22f,Color(0xFF392A39)); for(i in 0..2) ellipse(.415f+i*.035f,.26f-(i%2)*.03f,.045f,.12f,if(i==1) gold else Color(0xFFE98A63)); rect(.34f,.10f,.26f,.035f,wood) }
                    if("trophy" in shown) { rect(.36f,.045f,.22f,.025f,wood); for(i in 0..2) { drawCircle(gold,w*.022f,pt(.39f+i*.074f,.031f));rect(.38f+i*.074f,.04f,.02f,.01f,cream) } }
                    if("lights" in shown) { val path=Path().apply { moveTo(0f,h*.025f);quadraticTo(w*.5f,h*.21f,w,h*.025f) };drawPath(path,wood,style=Stroke(w*.004f)); for(i in 0..12){val x=i/12f;drawCircle(gold,w*.009f,pt(x,.025f+.37f*x*(1-x))) } }
                    if("moon" in shown) { drawLine(gold,pt(.51f,0f),pt(.51f,.23f),w*.003f);drawCircle(cream,w*.035f,pt(.51f,.25f));drawCircle(roomColors.primaryContainer,w*.029f,pt(.526f,.237f)) }

                }
                DragonPetOrb(level,pet.equipped,state.isDarkTheme,Modifier.fillMaxWidth(.40f).aspectRatio(1f).align(Alignment.BottomCenter).padding(bottom=12.dp),pet.speciesId,transparent=true)
            }
            furniture.forEach { item -> val unlocked=roomXp>=item.xp; Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) { Checkbox(item.id in equipped,{checked -> equipped=if(checked) equipped+item.id else equipped-item.id; prefs.edit().putStringSet("furniture",equipped).apply()},enabled=unlocked); Column(Modifier.weight(1f)) { Text(item.name); Text(if(unlocked) "Доступно" else "${item.xp} XP",style=MaterialTheme.typography.labelSmall) } } }
        }
        OutlinedButton(onClick={sanctuary=!sanctuary},modifier=Modifier.fillMaxWidth()) { Text(if(sanctuary) "Скрыть заповедник" else "Заповедник питомцев") }
        if(sanctuary) {
            if(pet.collection.isEmpty()) Text("Здесь будут жить выращенные питомцы.")
            pet.collection.forEach { (id,name) ->
                val xp=pet.archivedXp[id] ?: PetCatalog.MAX_XP
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    DragonPetOrb(PetCatalog.stageForXp(xp).index,emptyList(),state.isDarkTheme,Modifier.size(72.dp),id)
                    Column(Modifier.weight(1f)) { Text(name);Text("$xp XP",style=MaterialTheme.typography.bodySmall) }
                    TextButton(onClick={visiting=id}) { Text("Навестить") }
                }
            }
        }
        visiting?.let { id -> AlertDialog(onDismissRequest={visiting=null},title={Text(pet.collection[id].orEmpty())},text={Column(horizontalAlignment=Alignment.CenterHorizontally) { DragonPetOrb(PetCatalog.stageForXp(pet.archivedXp[id] ?: PetCatalog.MAX_XP).index,emptyList(),state.isDarkTheme,Modifier.fillMaxWidth().aspectRatio(1f),id);Text(PetEmotions.phrase(id)) }},confirmButton={TextButton(onClick={visiting=null}){Text("До встречи!")}}) }
        OutlinedButton(onClick={encyclopedia=!encyclopedia},modifier=Modifier.fillMaxWidth()) { Text(if(encyclopedia) "Скрыть энциклопедию" else "Энциклопедия питомцев") }
        if(encyclopedia) PetCatalog.species.forEach { species ->
            val current=species.id==pet.speciesId; val complete=species.id in pet.collection
            val stage=if(complete) PetCatalog.stageForXp(pet.archivedXp[species.id] ?: PetCatalog.MAX_XP).index else if(current) level else 0
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                DragonPetOrb(stage,emptyList(),state.isDarkTheme,Modifier.size(62.dp),species.id)
                Column(Modifier.weight(1f)) { Text(species.name,style=MaterialTheme.typography.titleSmall); Text(if(complete) "В коллекции · ${stage+1}/14" else if(current) "Текущий · ${stage+1}/14" else "Не открыт",style=MaterialTheme.typography.labelMedium); if(current || complete) Text(PetEmotions.phrase(species.id),style=MaterialTheme.typography.bodySmall) }
            }
        }
    } }
}
