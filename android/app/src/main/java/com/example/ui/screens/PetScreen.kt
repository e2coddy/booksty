package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.example.data.local.ReadingHistory
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.BookEntity
import com.example.data.model.PetAccessory
import com.example.data.model.PetCatalog
import com.example.data.model.PetProgress
import com.example.data.model.PetStage
import com.example.data.model.PetState
import com.example.ui.components.DragonPetOrb
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.example.data.model.PetMood
import com.example.data.model.PetEmotions
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.viewmodel.BooknestUiState

@Composable
fun PetScreen(
    uiState: BooknestUiState,
    onAddPages: (String, Int, String, String) -> Unit,
    onSetPosition: (String, Int, String, String) -> Unit,
    onRenamePet: (String) -> Unit,
    onChooseEgg: (String) -> Unit,
    onToggleAccessory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val pet = uiState.pet
    val progress = PetCatalog.progressForXp(pet.xp)
    var clock by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while(true) { delay(30_000); clock=System.currentTimeMillis() } }
    val lastRead = uiState.allVisibleBooks.flatMap { com.example.data.local.ReadingHistory.parse(it.readingHistory) }.filter { it.pages>0 }.maxOfOrNull { it.day }
    val mood = PetEmotions.mood(lastRead ?: java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US).format(java.util.Date(pet.createdAt)), clock)

    var showRenameDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Editorial Heading
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.pet_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = buildAnnotatedString {
                            append(stringResource(R.string.pet_headline_start))
                            append("\n")
                            withStyle(
                                SpanStyle(
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            ) {
                                append(stringResource(R.string.pet_headline_accent))
                            }
                        },
                        fontFamily = PlayfairDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        lineHeight = 35.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.pet_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Hero Dragon Card
            item {
                PetHeroCard(
                    pet = pet,
                    progress = progress,
                    isDarkTheme = uiState.isDarkTheme,
                    mood = mood,
                    onRenameClick = { showRenameDialog = true }
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Коллекция: ${pet.collection.size + if (progress.level == 14) 1 else 0}/${PetCatalog.species.size}", style = MaterialTheme.typography.titleMedium)
                    pet.collection.forEach { (id, name) ->
                        val species = PetCatalog.speciesFor(id)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val archived = pet.archivedXp[id] ?: PetCatalog.MAX_XP
                            DragonPetOrb(PetCatalog.stageForXp(archived).index, emptyList(), uiState.isDarkTheme, Modifier.size(64.dp), id)
                            Text("$name · ${species.name} · $archived XP", Modifier.weight(1f))
                        }
                    }
                    if (progress.level == 14) {
                        val eggs = PetCatalog.availableEggs(pet)
                        Text(if (eggs.isEmpty()) "Вся коллекция выращена!" else "Питомец вырос! Выбери новое яйцо.")
                        eggs.forEach { species ->
                            OutlinedButton(onClick = { onChooseEgg(species.id) }, modifier = Modifier.fillMaxWidth()) {
                                DragonPetOrb(0, emptyList(), uiState.isDarkTheme, Modifier.size(56.dp), species.id)
                                Text(species.name)
                            }
                        }
                    }
                }
            }
            item { PetWorldPanel(uiState) }
            // Evolution Stages Roadmap
            item {
                EvolutionRoadmapPanel(
                    xp = pet.xp,
                    currentStageIndex = progress.stage.index
                )
            }

            // Reading Growth Panel
            item {
                ReadingGrowthPanel(
                    activeBooks = uiState.allVisibleBooks.filter { it.bookStatus.key == "reading" || (it.bookStatus.key == "read" && it.readingHistory.isNotBlank()) },
                    onAddPages = onAddPages,
                    onSetPosition = onSetPosition
                )
            }

            // Accessories Panel
            item {
                AccessoriesPanel(
                    pet = pet,
                    onToggleAccessory = onToggleAccessory
                )
            }

            // Gentle Footnote
            item {
                Text(
                    text = stringResource(R.string.pet_footnote),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                )
            }
        }
    }

    if (showRenameDialog) {
        RenamePetDialog(
            currentName = pet.name,
            onConfirm = { newName ->
                onRenamePet(newName)
                showRenameDialog = false
            },
            onDismiss = { showRenameDialog = false }
        )
    }
}

@Composable
private fun PetHeroCard(
    pet: PetState,
    progress: PetProgress,
    isDarkTheme: Boolean,
    mood: PetMood,
    onRenameClick: () -> Unit
) {
    val cardGradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.surface
        )
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardGradient)
                .padding(14.dp)
        ) {
            val isWide = maxWidth >= 460.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InteractivePetOrb(
                        stageIndex = progress.stage.index,
                        equipped = pet.equipped,
                        speciesId = pet.speciesId,
                        isDarkTheme = isDarkTheme,
                        mood = mood,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(235.dp)
                    )
                    PetHeroInfo(
                        pet = pet,
                        progress = progress,
                        onRenameClick = onRenameClick,
                        modifier = Modifier.weight(1.1f)
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    InteractivePetOrb(
                        stageIndex = progress.stage.index,
                        equipped = pet.equipped,
                        speciesId = pet.speciesId,
                        isDarkTheme = isDarkTheme,
                        mood = mood,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(225.dp)
                    )
                    PetHeroInfo(
                        pet = pet,
                        progress = progress,
                        onRenameClick = onRenameClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PetHeroInfo(
    pet: PetState,
    progress: PetProgress,
    onRenameClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeText = if (progress.masteryRank > 0) {
        "${progress.stage.name} · Ранг ${progress.masteryRank}"
    } else {
        "${progress.stage.name} · ${progress.stage.index + 1}/${PetCatalog.stages.size}"
    }

    Column(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = pet.name + " · " + PetCatalog.speciesFor(pet.speciesId).name,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = progress.stage.hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Уровень ${progress.level}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${pet.xp} / ${progress.nextLevelMinXp} XP",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(20.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.outline,
            strokeCap = StrokeCap.Round
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (progress.level == 14) "Последняя стадия достигнута" else "${progress.xpForNextLevel} XP до уровня ${progress.level + 1}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(
            onClick = onRenameClick,
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
            modifier = Modifier.testTag("rename_pet_button")
        ) {
            Text(stringResource(R.string.pet_rename))
        }
    }
}

@Composable
private fun EvolutionRoadmapPanel(
    xp: Int,
    currentStageIndex: Int
) {
    Surface(
        shape = RoundedCornerShape(19.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ПУТЬ ВЗРОСЛЕНИЯ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Уровни и стадии (${PetCatalog.stages.size})",
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Timeline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Text(
                text = "14 уникальных стадий до 30 000 XP. Затем выбери новое яйцо.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(PetCatalog.stages, key = { it.index }) { stage ->
                    StageMilestoneChip(
                        stage = stage,
                        isReached = xp >= stage.minXp,
                        isCurrent = stage.index == currentStageIndex
                    )
                }
            }
        }
    }
}

@Composable
private fun StageMilestoneChip(
    stage: PetStage,
    isReached: Boolean,
    isCurrent: Boolean
) {
    val containerColor = when {
        isCurrent -> MaterialTheme.colorScheme.primaryContainer
        isReached -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        isCurrent -> MaterialTheme.colorScheme.primary
        isReached -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .width(156.dp)
            .alpha(if (isReached) 1f else 0.65f),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (isCurrent) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ур. ${stage.index + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isReached) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Открыто",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = stage.name,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${stage.minXp} XP",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ReadingGrowthPanel(
    activeBooks: List<BookEntity>,
    onAddPages: (String, Int, String, String) -> Unit,
    onSetPosition: (String, Int, String, String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(19.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.pet_growth_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.pet_growth_title),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.AutoStories,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(26.dp)
                )
            }

            Text(
                text = stringResource(R.string.pet_growth_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (activeBooks.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = stringResource(R.string.pet_growth_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    )
                }
            } else {
                activeBooks.forEach { book ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = book.author.ifBlank { "Автор не указан" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text("Общий прогресс: %.2f%%".format(book.fraction*100), color = MaterialTheme.colorScheme.primary)
                        }
                        com.example.ui.components.DailyBookReading(book, onAddPages, onSetPosition)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessoriesPanel(
    pet: PetState,
    onToggleAccessory: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(19.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.pet_accessories_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.pet_accessories_title),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.CardGiftcard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(26.dp)
                )
            }

            Text(
                text = stringResource(R.string.pet_accessories_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PetCatalog.accessories.filter { it.id !in PetCatalog.giftIds || it.id in pet.accessories }.forEach { accessory ->
                    AccessoryRow(
                        accessory = accessory,
                        isUnlocked = pet.xp >= accessory.minXp,
                        isOwned = pet.accessories.contains(accessory.id),
                        isEquipped = pet.equipped.contains(accessory.id),
                        onClick = { onToggleAccessory(accessory.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AccessoryRow(
    accessory: PetAccessory,
    isUnlocked: Boolean,
    isOwned: Boolean,
    isEquipped: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (isEquipped) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }
    val containerColor = if (isEquipped) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isUnlocked) 1f else 0.58f)
            .clip(RoundedCornerShape(13.dp))
            .clickable(enabled = isUnlocked, onClick = onClick)
            .testTag("accessory_item_${accessory.id}"),
        shape = RoundedCornerShape(13.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = accessory.emoji,
                fontSize = 24.sp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = accessory.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        isOwned -> "Открыто"
                        isUnlocked -> "Доступно"
                        else -> "Откроется на ${accessory.minXp} XP"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = when {
                    isEquipped -> "Снять"
                    isOwned -> "Надеть"
                    isUnlocked -> "Забрать"
                    else -> "🔒"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun RenamePetDialog(
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember(currentName) { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Как назовём дракончика?") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { if (it.length <= 24) value = it },
                singleLine = true,
                label = { Text("Имя питомца") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pet_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(value) },
                enabled = value.isNotBlank(),
                modifier = Modifier.testTag("confirm_rename_pet_button")
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
private fun InteractivePetOrb(stageIndex:Int, equipped:List<String>, speciesId:String, isDarkTheme:Boolean, mood:PetMood, modifier:Modifier=Modifier) {
    var reaction by remember { mutableStateOf<PetMood?>(null) }
    var serial by remember { mutableStateOf(0) }
    var taps by remember { mutableStateOf(0) }
    var lastTap by remember { mutableStateOf(0L) }
    LaunchedEffect(serial) { if(reaction != null) { delay(2800); reaction=null } }
    val current = reaction ?: mood
    Column(modifier, horizontalAlignment=Alignment.CenterHorizontally) {
        DragonPetOrb(stageIndex,equipped,isDarkTheme,Modifier.weight(1f).fillMaxWidth().pointerInput(speciesId) {
            detectTapGestures(onTap={
                val now=android.os.SystemClock.elapsedRealtime()
                taps=if(now-lastTap<600) taps+1 else 1; lastTap=now
                reaction=when { taps>=3 -> PetMood.ANGRY; taps==2 -> PetMood.SURPRISED; else -> PetMood.LOVED }; serial++
            },onLongPress={ reaction=PetMood.LOVED; taps=0; serial++ })
        },speciesId,current)
        Text(when(reaction) { PetMood.ANGRY -> "Эй, аккуратнее!"; PetMood.SURPRISED -> "Ой!"; PetMood.LOVED -> PetEmotions.phrase(speciesId); else -> mood.label },style=MaterialTheme.typography.labelMedium)
    }
}
