package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import com.example.ui.components.petWidgetBitmap
import com.example.data.model.PetCatalog
import com.example.data.model.PetState

@Composable internal fun AvatarIcon(id:String, size:Int=48) {
    val species=PetCatalog.speciesFor(id)
    val art=remember(species.id) { petWidgetBitmap(PetState(name=species.name,xp=700,speciesId=species.id),false).asImageBitmap() }
    Surface(shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.secondaryContainer,modifier=Modifier.size(size.dp)) {
        Image(art,contentDescription="Аватар: ${species.name}",modifier=Modifier.fillMaxSize().padding(3.dp))
    }
}
@Composable fun AvatarPicker(selected:String,onSelect:(String)->Unit) {
    Text("Аватар",style=MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        PetCatalog.species.forEach { species ->
            FilterChip(selected==species.id,{onSelect(species.id)},label={Column(horizontalAlignment=Alignment.CenterHorizontally){ AvatarIcon(species.id,52); Text(species.name.substringAfterLast(' '),style=MaterialTheme.typography.labelSmall) }})
        }
    }
    Text("Выбран: ${PetCatalog.speciesFor(selected).name}",style=MaterialTheme.typography.bodySmall)
}
