package com.example.ui.screens

import android.graphics.BitmapFactory

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import com.example.data.local.BookEntity
import com.example.data.model.BookShelfLayout
import com.example.ui.components.BookCoverThumbnail
import coil.compose.AsyncImage
import java.io.File

private val spineColors=listOf(Color(0xFF384266),Color(0xFF75445A),Color(0xFF466357),Color(0xFF374D70),Color(0xFF805344),Color(0xFF536070),Color(0xFF775C88))

@Composable
fun PhysicalBookcase(
    layout:BookShelfLayout,
    visibleBooks:List<BookEntity>,
    coverFile:(String?)->File?,
    onChange:(BookShelfLayout)->Unit,
    onOpen:(BookEntity)->Unit,
    modifier:Modifier=Modifier,
    editable:Boolean=true,
    spineFiles:Map<String,File> = emptyMap(),
    coverFiles:Map<String,File> = emptyMap()
) {
    val byId=remember(visibleBooks){visibleBooks.associateBy { it.id }}
    val listState=rememberLazyListState()
    val density=LocalDensity.current
    val activationPx=with(density){88.dp.toPx()}
    val shelfBounds=remember { mutableStateMapOf<String,Rect>() }
    val bookBounds=remember { mutableStateMapOf<String,Rect>() }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var boardBounds by remember { mutableStateOf(Rect.Zero) }
    var editorId by remember { mutableStateOf<String?>(null) }
    var editorName by remember { mutableStateOf("") }
    var deleteId by remember { mutableStateOf<String?>(null) }
    fun applyMove() {
        val id=draggedId ?:return
        val target=shelfBounds.entries.firstOrNull { it.value.contains(pointer) }?.key
        if(target!=null){
            val row=layout.shelves.find { it.id==target }
            val before=row?.books?.filter { it!=id && it in byId }?.firstOrNull { candidate ->
                bookBounds[candidate]?.let { pointer.x < (it.left+it.right)/2 } == true
            }
            val changed=layout.move(id,target,before)
            if(changed!=layout)onChange(changed)
        }
        draggedId=null
    }
    // Keep the gesture recognizer on the persistent bookcase, NOT on a LazyRow item.
    // Otherwise Compose disposes the grabbed book while its shelf scrolls offscreen,
    // cancelling the drag before the user can reach a distant target shelf.
    val currentById by rememberUpdatedState(byId)
    val releaseDrag by rememberUpdatedState(newValue = { applyMove() })
    LaunchedEffect(draggedId) {
        if(draggedId==null)return@LaunchedEffect
        var previousFrame=0L
        while(true){
            val frame=withFrameNanos { it }
            val elapsed=if(previousFrame==0L) .016f else
                ((frame-previousFrame)/1_000_000_000f).coerceIn(.001f,.05f)
            previousFrame=frame
            val bounds=boardBounds
            if(pointer.x>=bounds.left-24f && pointer.x<=bounds.right+24f){
                val speed=shelfEdgeScrollSpeed(pointer.y,bounds.top,bounds.bottom,activationPx)
                if(speed!=0f)listState.scrollBy(speed*elapsed)
            }
        }
    }
    Box(modifier=modifier.fillMaxSize()
        .onGloballyPositioned { boardBounds=it.boundsInRoot() }
        .pointerInput(editable) {
            if(!editable)return@pointerInput
            detectDragGesturesAfterLongPress(
                onDragStart={ local ->
                    val global=boardBounds.topLeft+local
                    // Only a book spine can start a move, not the shelf controls.
                    val bookId=bookBounds.entries.firstOrNull { (id,rect) ->
                        currentById.containsKey(id) && rect.contains(global)
                    }?.key
                    if(bookId!=null){draggedId=bookId;pointer=global}
                },
                onDrag={ change,amount ->
                    if(draggedId!=null){change.consume();pointer+=amount}
                },
                onDragEnd={if(draggedId!=null)releaseDrag()},
                onDragCancel={draggedId=null}
            )
        }) {
        LazyColumn(
            state=listState,
            verticalArrangement=Arrangement.spacedBy(14.dp),
            contentPadding=PaddingValues(top=10.dp,bottom=40.dp),
            modifier=Modifier.fillMaxSize()
        ) {
            if(editable) item {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Зажми и перетащи книгу на нужную полку. У края экрана полки прокрутятся автоматически.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.weight(1f))
                    TextButton(onClick={editorId="__new__";editorName=""}) { Text("+ Полка") }
                }
            }
            layout.shelves.forEach { shelf ->
                item(key="shelf:${shelf.id}") {
                    DisposableEffect(shelf.id){onDispose{shelfBounds.remove(shelf.id)}}
                    Column(modifier=Modifier.fillMaxWidth()) {
                        Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth()) {
                            Text(shelf.name,style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
                            if(editable) {
                                TextButton(onClick={editorId=shelf.id;editorName=shelf.name}) {Text("Название",fontSize=12.sp)}
                                if(layout.shelves.size>1)TextButton(onClick={deleteId=shelf.id}) {Text("Удалить",fontSize=12.sp)}
                            }
                        }
                        val shelfBooks=shelf.books.mapNotNull(byId::get)
                        Box(modifier=Modifier.fillMaxWidth().height(169.dp)
                            .onGloballyPositioned { coordinates ->
                                val r=coordinates.boundsInRoot()
                                if(shelfBounds[shelf.id]!=r)shelfBounds[shelf.id]=r
                            }
                            .background(if(draggedId!=null&&shelfBounds[shelf.id]?.contains(pointer)==true)MaterialTheme.colorScheme.primaryContainer.copy(alpha=.42f) else Color.Transparent,RoundedCornerShape(6.dp))) {
                            LazyRow(
                                horizontalArrangement=Arrangement.spacedBy(3.dp),
                                verticalAlignment=Alignment.Bottom,
                                contentPadding=PaddingValues(horizontal=7.dp),
                                modifier=Modifier.fillMaxSize()
                            ) {
                                items(shelfBooks,key={it.id}) { book ->
                                    DisposableEffect(book.id){onDispose{bookBounds.remove(book.id)}}
                                    RealBookSpine(book,coverFiles[book.id] ?: coverFile(book.coverPath),spineFiles[book.id],onClick={onOpen(book)},
                                        modifier=Modifier
                                            .onGloballyPositioned { coordinates ->
                                                val r=coordinates.boundsInRoot()
                                                if(bookBounds[book.id]!=r)bookBounds[book.id]=r
                                            }

                                    )
                                }
                            }
                            if(shelfBooks.isEmpty())Text("Перетащи сюда книгу",modifier=Modifier.align(Alignment.BottomCenter).padding(bottom=18.dp),color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp)
                        }
                        // A wood plank with an illuminated upper edge, as on a physical wall shelf.
                        Box(Modifier.fillMaxWidth().height(11.dp).clip(RoundedCornerShape(bottomStart=3.dp,bottomEnd=3.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFFE7AE70),Color(0xFFB57C4D),Color(0xFF75482E),Color(0xFF523321)))))
                    }
                }
            }
        }
        val dragged=draggedId?.let(byId::get)
        if(dragged!=null){
            val relative=pointer-boardBounds.topLeft
            Box(Modifier.offset(x=with(androidx.compose.ui.platform.LocalDensity.current){(relative.x).toDp()}-24.dp,
                                y=with(androidx.compose.ui.platform.LocalDensity.current){(relative.y).toDp()}-124.dp)
                .graphicsLayer {rotationZ=-5f;alpha=.94f},contentAlignment=Alignment.Center) {
                RealBookSpine(dragged,coverFiles[dragged.id] ?: coverFile(dragged.coverPath),spineFiles[dragged.id],onClick={},modifier=Modifier)
            }
        }
    }
    if(editable && editorId!=null){
        AlertDialog(onDismissRequest={editorId=null},title={Text(if(editorId=="__new__")"Новая полка" else "Название полки")},
            text={OutlinedTextField(editorName,{editorName=it.take(64)},singleLine=true,label={Text("Название")})},
            confirmButton={TextButton(onClick={
                val changed=if(editorId=="__new__")layout.create(editorName) else layout.rename(editorId.orEmpty(),editorName)
                if(changed!=null){onChange(changed);editorId=null}
            }){Text("Сохранить")}},
            dismissButton={TextButton(onClick={editorId=null}){Text("Отмена")}})
    }
    if(editable && deleteId!=null){
        AlertDialog(onDismissRequest={deleteId=null},title={Text("Удалить полку?")},
            text={Text("Книги останутся в библиотеке и перейдут на основную полку.")},
            confirmButton={TextButton(onClick={layout.delete(deleteId.orEmpty())?.let(onChange);deleteId=null}){Text("Удалить")}},
            dismissButton={TextButton(onClick={deleteId=null}){Text("Отмена")}})
    }
}

@Composable
private fun RealBookSpine(book:BookEntity,coverFile:File?,spinePhoto:File?,onClick:()->Unit,modifier:Modifier=Modifier){
    val seed=book.id.hashCode() and Int.MAX_VALUE
    // Every book on a shelf has the SAME height; no random elevation.
    // Photo widths still follow the photographed spine aspect ratio: forcing a
    // uniform width would distort or re-crop the user's edited photograph.
    val height=150.dp
    // Read only JPEG headers, not the full photograph. A real spine must use the
    // exact aspect ratio of the user-confirmed crop, not a random book width.
    val pixels=remember(spinePhoto?.absolutePath,spinePhoto?.lastModified()) {
        spinePhoto?.takeIf { it.isFile && it.length()>0 }?.let { file ->
            runCatching {
                val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true}
                BitmapFactory.decodeFile(file.absolutePath,bounds)
                if(bounds.outWidth>0 && bounds.outHeight>0) bounds.outWidth to bounds.outHeight else null
            }.getOrNull()
        }
    }
    val width=pixels?.let { (w,h) -> photoSpineWidth(w,h,height.value)?.dp }
        ?: 36.dp
    val hasValidSpine=pixels!=null
    Box(modifier=modifier.width(width).height(height).clip(RoundedCornerShape(topStart=2.dp,topEnd=4.dp))
        .background(spineColors[seed%spineColors.size]).clickable(onClick=onClick),contentAlignment=Alignment.Center){
        if(hasValidSpine) {
            // Fit NEVER re-crops or zooms the edited photo. Bottom alignment keeps
            // exceptional wide/narrow crops resting directly on the wood shelf.
            AsyncImage(model=spinePhoto,contentDescription="Настоящий корешок: ${book.title}",
                contentScale=ContentScale.Fit,alignment=Alignment.BottomCenter,modifier=Modifier.fillMaxSize())
        } else if(coverFile!=null) BookCoverThumbnail(coverFile,book.title,Modifier.fillMaxSize(),ContentScale.Crop)
        else {
            // No catalog offers a dedicated spine image; reuse the real front cover as texture.
            val isbn=book.isbn.replace(Regex("[\\s-]"),"")
            if(isbn.matches(Regex("([0-9]{13}|[0-9]{9}[0-9Xx])")))
                AsyncImage(model="https://covers.openlibrary.org/b/isbn/$isbn-M.jpg?default=false",
                    contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha=.55f),Color.White.copy(alpha=.15f),Color.Black.copy(alpha=.38f)))))
        if(!hasValidSpine)Text(book.title,maxLines=1,overflow=TextOverflow.Ellipsis,color=Color.White,fontWeight=FontWeight.Bold,
            fontSize=11.sp,lineHeight=12.sp,modifier=Modifier.width(height-18.dp).graphicsLayer {rotationZ=90f})
    }
}
