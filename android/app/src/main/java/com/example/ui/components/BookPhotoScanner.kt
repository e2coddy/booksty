package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Only locally generated crop files are ever removed. Gallery originals are never touched. */
internal fun removeBookCropCache(context: Context, uri: Uri?) {
    if (uri?.authority != "${context.packageName}.readingcards" || uri.pathSegments.firstOrNull() != "book_scan") return
    val name = uri.lastPathSegment ?: return
    if (!name.matches(Regex("booksty_crop_[a-zA-Z0-9_-]+\\.jpg"))) return
    File(context.cacheDir, "scan/$name").delete()
}

@Composable
internal fun BookPhotoScanner(mode: BookPhotoMode, onDismiss: () -> Unit, onResult: (Uri) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var permission by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permission = it }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var original by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    LaunchedEffect(Unit) { if (!permission) permissionLauncher.launch(Manifest.permission.CAMERA) }
    DisposableEffect(Unit) { onDispose { original?.delete() } }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = Color(0xFF17131D)) {
            when {
                !permission -> Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("Для сканирования нужна камера", color = Color.White)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Разрешить камеру") }
                    TextButton(onClick = onDismiss) { Text("Отмена") }
                }
                photo == null -> Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onDismiss) { Text("Закрыть") }
                        Text(if (mode == BookPhotoMode.SPINE) "Сканировать корешок" else "Сканировать обложку", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(54.dp))
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        SpineCameraPreview(modifier = Modifier.fillMaxSize(), onReady = { capture = it; error = "" }, onError = { error = it })
                        LiveSpineGuide(mode, Modifier.fillMaxSize())
                    }
                    if (error.isNotBlank()) Text(error, Modifier.padding(horizontal = 16.dp), color = Color(0xFFFFB4AB))
                    Text(if (mode == BookPhotoMode.SPINE) "Совмести корешок с узкой рамкой. После снимка границы можно поправить." else "Совмести обложку с рамкой — потом подрежь снимок.",
                        Modifier.fillMaxWidth().padding(12.dp), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    Button(
                        modifier=Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                        enabled=!busy && capture!=null,
                        onClick={
                            val active = capture ?: return@Button
                            busy = true
                            captureBookPhoto(context, active, onSaved={ file ->
                                original = file
                                scope.launch {
                                    try { photo = withContext(Dispatchers.IO) { loadCropSource(context, Uri.fromFile(file)) }; error = "" }
                                    catch (ex: Exception) { error = "Не удалось открыть снимок: ${ex.message ?: "ошибка"}"; file.delete(); original = null }
                                    finally { busy = false }
                                }
                            }, onFailure={ error=it; busy=false })
                        }
                    ) { Text(if(busy) "Снимаем…" else "Сфотографировать") }
                }
                else -> BookCropEditor(
                    bitmap = photo!!,
                    mode = mode,
                    busy = busy,
                    onRetake = { photo = null; capture = null; original?.delete(); original = null },
                    onCancel = onDismiss,
                    onAccept = { bitmap, bounds ->
                        if (busy) return@BookCropEditor
                        busy = true
                        scope.launch {
                            try {
                                val uri = withContext(Dispatchers.IO) { saveCroppedBookPhoto(context, bitmap, bounds) }
                                original?.delete(); original = null
                                onResult(uri)
                            } catch (ex: Exception) { error = "Ошибка обрезки: ${ex.message ?: "попробуй снова"}" }
                            finally { busy = false }
                        }
                    }, error = error
                )
            }
        }
    }
}

/** CameraX preview and still capture are bound to the activity lifecycle together. */
@Composable
private fun SpineCameraPreview(modifier: Modifier = Modifier, onReady: (ImageCapture) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    DisposableEffect(owner, view) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var previewUseCase: Preview? = null
        var disposed = false
        var bound = false
        future.addListener({
            if (!disposed) try {
                provider = future.get()
                val preview = Preview.Builder().build().apply { setSurfaceProvider(view.surfaceProvider) }
                previewUseCase = preview
                provider!!.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                bound = true
                onReady(capture)
            } catch (ex: Exception) { onError("Не удалось запустить камеру: ${ex.message ?: "ошибка"}") }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            if(bound) previewUseCase?.let { provider?.unbind(it, capture) }
        }
    }
    AndroidView(factory = { view }, modifier = modifier)
}

private fun captureBookPhoto(context: Context, capture: ImageCapture, onSaved: (File) -> Unit, onFailure: (String) -> Unit) {
    var file: File? = null
    try {
        val folder=File(context.cacheDir, "scan").apply{mkdirs()}
        val target=File.createTempFile("booksty_camera_", ".jpg", folder)
        file=target
        capture.takePicture(ImageCapture.OutputFileOptions.Builder(target).build(),ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) { onSaved(target) }
                override fun onError(exception: ImageCaptureException) {
                    target.delete()
                    onFailure("Не удалось сделать фото: ${exception.message ?: "ошибка камеры"}")
                }
            })
    } catch (ex: Exception) {file?.delete();onFailure("Ошибка камеры: ${ex.message ?: "попробуй снова"}")}
}

@Composable
private fun LiveSpineGuide(mode: BookPhotoMode, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val width = size.width * if (mode == BookPhotoMode.SPINE) .24f else .78f
        val height = size.height * if (mode == BookPhotoMode.SPINE) .78f else .72f
        val left = (size.width - width) / 2f
        val top = (size.height - height) / 2f
        val dim = Color.Black.copy(alpha = .46f)
        drawRect(dim, topLeft = Offset.Zero, size = Size(size.width, top))
        drawRect(dim, topLeft = Offset(0f, top + height), size = Size(size.width, size.height - top - height))
        drawRect(dim, topLeft = Offset(0f, top), size = Size(left, height))
        drawRect(dim, topLeft = Offset(left + width, top), size = Size(left, height))
        drawRect(Color.White, topLeft = Offset(left, top), size = Size(width, height), style = Stroke(width = 3.dp.toPx()))
    }
}

@Composable
internal fun BookPhotoCropDialog(uri: Uri, mode: BookPhotoMode, onDismiss: () -> Unit, onResult: (Uri) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(uri) { try { bitmap = withContext(Dispatchers.IO) { loadCropSource(context, uri) } }
        catch(ex: Exception) { error = "Не удалось открыть фото: ${ex.message ?: "ошибка"}" } }
    Dialog(onDismissRequest = { if(!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = Color(0xFF17131D)) {
            if (bitmap == null) Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (error.isBlank()) CircularProgressIndicator() else Text(error, color=Color(0xFFFFB4AB))
                TextButton(onClick = onDismiss) { Text("Закрыть") }
            } else BookCropEditor(bitmap!!,mode,busy,onRetake=onDismiss,retakeLabel="Другое фото",onCancel=onDismiss,onAccept={ image, bounds ->
                busy=true
                scope.launch {
                    try { onResult(withContext(Dispatchers.IO){saveCroppedBookPhoto(context,image,bounds)}) }
                    catch(ex: Exception){error="Ошибка обрезки: ${ex.message ?: "ошибка"}"}
                    finally {busy=false}
                }
            },error=error)
        }
    }
}

@Composable
private fun BookCropEditor(
    bitmap: Bitmap,
    mode: BookPhotoMode,
    busy: Boolean,
    onRetake: () -> Unit,
    retakeLabel: String = "Переснять",
    onCancel: () -> Unit,
    onAccept: (Bitmap, CropBounds) -> Unit,
    error: String
) {
    val scope = rememberCoroutineScope()
    var preview by remember(bitmap) { mutableStateOf(bitmap) }
    val crop = remember(bitmap) { mutableStateOf(startingCrop(mode)) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var rotating by remember { mutableStateOf(false) }
    var dragHandle by remember { mutableStateOf(CropDrag.MOVE) }
    val density = LocalDensity.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel, enabled = !busy) { Text("Отмена") }
            Text(if (mode == BookPhotoMode.SPINE) "Обрезать корешок" else "Обрезать обложку", color = Color.White, style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onRetake, enabled = !busy) { Text(retakeLabel) }
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF070609)).onSizeChanged { viewport=it }) {
            Image(preview.asImageBitmap(), contentDescription = "Фото для обрезки", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            if (viewport.width > 0 && viewport.height > 0) {
                val imageRect = fitRect(viewport,preview)
                Canvas(Modifier.fillMaxSize().pointerInput(preview,viewport) {
                    detectDragGestures(onDragStart = { start ->
                        val x=(start.x-imageRect.left)/imageRect.width
                        val y=(start.y-imageRect.top)/imageRect.height
                        dragHandle=selectDrag(crop.value,x,y,with(density){ 27.dp.toPx() }/imageRect.width,with(density){ 27.dp.toPx() }/imageRect.height)
                    },onDrag={ change, delta ->
                        change.consume()
                        crop.value=moveCrop(crop.value,dragHandle,delta.x/imageRect.width,delta.y/imageRect.height)
                    })
                }) {
                    val box = crop.value
                    val l=imageRect.left+box.left*imageRect.width
                    val r=imageRect.left+box.right*imageRect.width
                    val t=imageRect.top+box.top*imageRect.height
                    val b=imageRect.top+box.bottom*imageRect.height
                    val mask=Color.Black.copy(alpha=.58f)
                    drawRect(mask,topLeft=Offset(imageRect.left,imageRect.top),size=Size(imageRect.width,t-imageRect.top))
                    drawRect(mask,topLeft=Offset(imageRect.left,b),size=Size(imageRect.width,imageRect.bottom-b))
                    drawRect(mask,topLeft=Offset(imageRect.left,t),size=Size(l-imageRect.left,b-t))
                    drawRect(mask,topLeft=Offset(r,t),size=Size(imageRect.right-r,b-t))
                    drawRect(Color.White,topLeft=Offset(l,t),size=Size(r-l,b-t),style=Stroke(width=2.dp.toPx()))
                    for(x in listOf(l,(l+r)/2f,r)) for(y in listOf(t,(t+b)/2f,b)) {
                        if(x==(l+r)/2f && y==(t+b)/2f) continue
                        drawCircle(Color(0xFFFFD89B),radius=6.dp.toPx(),center=Offset(x,y))
                    }
                }
            }
        }
        Text("Потяни рамку целиком или её маркеры. В кадре должен остаться только текст и рисунок книги.",
            Modifier.fillMaxWidth().padding(horizontal=16.dp, vertical=10.dp), style=MaterialTheme.typography.bodySmall, color=Color.White)
        if(error.isNotBlank()) Text(error,Modifier.padding(horizontal=16.dp),color=Color(0xFFFFB4AB))
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp, vertical=12.dp), horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            OutlinedButton(modifier=Modifier.weight(1f), enabled=!busy && !rotating, onClick={
                rotating=true
                scope.launch {
                    try {
                        preview=withContext(Dispatchers.Default) { Bitmap.createBitmap(preview,0,0,preview.width,preview.height, Matrix().apply { postRotate(90f) }, true) }
                        crop.value=startingCrop(mode)
                    } finally { rotating=false }
                }
            }) { Text("↻ 90°") }
            Button(modifier=Modifier.weight(2f),enabled=!busy && !rotating && crop.value.valid(), onClick={onAccept(preview,crop.value)}) {
                Text(if(busy) "Обработка…" else "Обрезать и продолжить")
            }
        }
    }
}

private data class PixelRect(val left:Float, val top:Float, val width:Float, val height:Float) {
    val right get()=left+width
    val bottom get()=top+height
}
private fun fitRect(viewport:IntSize,bitmap:Bitmap):PixelRect {
    val ratio=min(viewport.width.toFloat()/bitmap.width,viewport.height.toFloat()/bitmap.height)
    val w=bitmap.width*ratio;val h=bitmap.height*ratio
    return PixelRect((viewport.width-w)/2f,(viewport.height-h)/2f,w,h)
}
private fun selectDrag(c:CropBounds,x:Float,y:Float,tx:Float,ty:Float):CropDrag {
    val nearL=abs(x-c.left)<tx;val nearR=abs(x-c.right)<tx
    val nearT=abs(y-c.top)<ty;val nearB=abs(y-c.bottom)<ty
    if(nearT && nearL)return CropDrag.TOP_LEFT
    if(nearT && nearR)return CropDrag.TOP_RIGHT
    if(nearB && nearL)return CropDrag.BOTTOM_LEFT
    if(nearB && nearR)return CropDrag.BOTTOM_RIGHT
    if(nearL && y in c.top..c.bottom)return CropDrag.LEFT
    if(nearR && y in c.top..c.bottom)return CropDrag.RIGHT
    if(nearT && x in c.left..c.right)return CropDrag.TOP
    if(nearB && x in c.left..c.right)return CropDrag.BOTTOM
    return CropDrag.MOVE
}

private fun loadCropSource(context:Context,uri:Uri):Bitmap {
    val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true}
    context.contentResolver.openInputStream(uri).use { input -> requireNotNull(input);BitmapFactory.decodeStream(input,null,bounds) }
    require(bounds.outWidth>0 && bounds.outHeight>0) {"Фото повреждено"}
    var sample=1
    while(max(bounds.outWidth,bounds.outHeight)/sample>2600) sample*=2
    val options=BitmapFactory.Options().apply {inSampleSize=sample}
    val decoded=context.contentResolver.openInputStream(uri).use { stream ->
        requireNotNull(stream);requireNotNull(BitmapFactory.decodeStream(stream,null,options))
    }
    val orientation=context.contentResolver.openInputStream(uri).use { stream ->
        if(stream==null) 0 else when(ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }
    if(orientation==0)return decoded
    return Bitmap.createBitmap(decoded,0,0,decoded.width,decoded.height,Matrix().apply{postRotate(orientation.toFloat())},true)
        .also {decoded.recycle()}
}

internal fun cropBitmap(source:Bitmap,bounds:CropBounds):Bitmap {
    require(bounds.valid()) {"Неверные границы обрезки"}
    val left=(bounds.left*source.width).roundToInt().coerceIn(0,source.width-1)
    val top=(bounds.top*source.height).roundToInt().coerceIn(0,source.height-1)
    val right=(bounds.right*source.width).roundToInt().coerceIn(left+1,source.width)
    val bottom=(bounds.bottom*source.height).roundToInt().coerceIn(top+1,source.height)
    return Bitmap.createBitmap(source,left,top,right-left,bottom-top)
}
private fun saveCroppedBookPhoto(context:Context,source:Bitmap,bounds:CropBounds):Uri {
    val file=File.createTempFile("booksty_crop_", ".jpg", File(context.cacheDir,"scan").apply{mkdirs()})
    try {
        val result=cropBitmap(source,bounds)
        try { FileOutputStream(file).use { out -> check(result.compress(Bitmap.CompressFormat.JPEG,93,out)) } }
        finally { if(result !== source) result.recycle() }
        return FileProvider.getUriForFile(context,"${context.packageName}.readingcards",file)
    } catch (ex: Exception) {file.delete();throw ex}
}
