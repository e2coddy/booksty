package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.*
import com.example.data.model.*
import com.example.ui.components.petWidgetBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlin.math.max

/** Book and pet+book widgets, with a direct route into the book's page-entry screen. */
open class ReadingBookWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { ids.forEach { id -> runCatching { update(context, id) } } }
            finally { pending.finish() }
        }
    }

    companion object {
        val types = listOf(
            BookCoverWidget::class.java, BookReadingWidget::class.java, WideReadingWidget::class.java,
            CompactPetBookWidget::class.java, WidePetBookWidget::class.java
        )
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            types.forEach { type ->
                val ids = manager.getAppWidgetIds(ComponentName(context, type))
                if (ids.isNotEmpty()) {
                    context.sendBroadcast(Intent(context, type)
                        .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
                }
            }
        }

        /** Last updated actively reading book; never show deleted or completed books. */
        fun selectCurrentBook(books: List<BookEntity>): BookEntity? = books.asSequence()
            .filter { !it.deleted && it.status == BookStatus.READING.key }
            .maxByOrNull { it.updatedAt }

        private fun fallbackCover(title: String, dark: Boolean): Bitmap {
            val bmp = Bitmap.createBitmap(150, 210, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = if (dark) 0xFF393046.toInt() else 0xFF8A6EA5.toInt()
            canvas.drawRoundRect(RectF(1f, 1f, 149f, 209f), 12f, 12f, paint)
            paint.color = if (dark) 0xFFF9F5F9.toInt() else Color.WHITE
            paint.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            paint.textSize = 17f
            paint.textAlign = Paint.Align.CENTER
            val words = title.split(' ').filter { it.isNotBlank() }
            var line = ""
            val lines = mutableListOf<String>()
            for (word in words) {
                val candidate = if (line.isBlank()) word else "$line $word"
                if (paint.measureText(candidate) > 126f && line.isNotBlank()) {
                    lines.add(line); line = word
                } else line = candidate
                if (lines.size == 3) break
            }
            if (line.isNotBlank() && lines.size < 4) lines.add(line)
            lines.take(4).forEachIndexed { index, text -> canvas.drawText(text.take(20), 75f, 78f + index * 23f, paint) }
            return bmp
        }
        private fun coverBitmap(context: Context, book: BookEntity?, dark: Boolean): Bitmap {
            val file = book?.let { CoverStorageManager(context).resolveFile(it.coverPath) }
            if (file != null && file.length() in 1..12_000_000L) {
                val decoded = runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, bounds)
                    var sample = 1
                    while (max(bounds.outWidth / sample, bounds.outHeight / sample) > 320) sample *= 2
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
                    BitmapFactory.decodeFile(file.path, opts)?.let { original ->
                        val scale = minOf(1f, 180f / original.width, 240f / original.height)
                        if (scale >= 1f) original else {
                            val scaled = Bitmap.createScaledBitmap(original,
                                (original.width * scale).toInt().coerceAtLeast(1),
                                (original.height * scale).toInt().coerceAtLeast(1), true)
                            original.recycle()
                            scaled
                        }
                    }
                }.getOrNull()
                if (decoded != null) return decoded
            }
            return fallbackCover(book?.title ?: "Booksty", dark)
        }

        suspend fun update(context: Context, id: Int) {
            val manager = AppWidgetManager.getInstance(context)
            val provider = manager.getAppWidgetInfo(id)?.provider?.className ?: return
            val combo = provider == CompactPetBookWidget::class.java.name ||
                provider == WidePetBookWidget::class.java.name
            val compact = provider == CompactPetBookWidget::class.java.name ||
                provider == BookCoverWidget::class.java.name
            val textLayout = provider == BookReadingWidget::class.java.name ||
                provider == WideReadingWidget::class.java.name ||
                provider == WidePetBookWidget::class.java.name
            val layout = when (provider) {
                BookCoverWidget::class.java.name -> R.layout.reading_book_widget_mini
                BookReadingWidget::class.java.name -> R.layout.reading_book_widget_small
                WideReadingWidget::class.java.name -> R.layout.reading_book_widget_wide
                CompactPetBookWidget::class.java.name -> R.layout.pet_book_widget_compact
                WidePetBookWidget::class.java.name -> R.layout.pet_book_widget_wide
                else -> return
            }
            val db = BooknestDatabase.getInstance(context)
            val book = selectCurrentBook(db.bookDao().getAllBooksIncludingDeleted())
            val dark = runCatching { ThemePreferences(context).isDarkTheme.first() }.getOrDefault(false)
            val views = RemoteViews(context.packageName, layout)
            val bg = if (compact) Color.TRANSPARENT else if (dark) 0xFF282333.toInt() else 0xFFF2EDF5.toInt()
            val foreground = if (dark) Color.WHITE else 0xFF332843.toInt()
            views.setInt(R.id.widget_root, "setBackgroundColor", bg)
            views.setImageViewBitmap(R.id.widget_book_cover, coverBitmap(context, book, dark))
            views.setContentDescription(R.id.widget_book_cover, book?.title ?: "Booksty")
            if (textLayout) {
                views.setTextViewText(R.id.widget_book_title, book?.title ?: "\u041d\u0435\u0442 \u0442\u0435\u043a\u0443\u0449\u0435\u0439 \u043a\u043d\u0438\u0433\u0438")
                views.setTextViewText(R.id.widget_book_progress,
                    if (book == null) "\u0412\u044b\u0431\u0435\u0440\u0438 \u043a\u043d\u0438\u0433\u0443" else
                        "${(book.fraction * 100).toInt()}%  \u00b7  ${book.progress}/${book.pages}")
                views.setTextColor(R.id.widget_book_title, foreground)
                views.setTextColor(R.id.widget_book_progress, foreground)
                views.setProgressBar(R.id.widget_book_bar, 100, ((book?.fraction ?: 0.0) * 100).toInt(), false)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val bookIntent = Intent(context, MainActivity::class.java)
                .putExtra("open_progress_book_id", book?.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val openBook = PendingIntent.getActivity(context, id * 10 + 1, bookIntent, flags)
            if (combo) {
                val raw = db.appStateDao().getValue("pet")
                val pet = BackupManager(context, CoverStorageManager(context)).deserializePet(raw)
                    ?: PetState(PetCatalog.defaultNames.first())
                val last = db.bookDao().getAllBooksIncludingDeleted().asSequence().filterNot { it.deleted }
                    .flatMap { ReadingHistory.parse(it.readingHistory).asSequence() }
                    .filter { it.pages > 0 }.maxOfOrNull { it.day }
                val mood = PetEmotions.mood(last ?: java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                    .format(java.util.Date(pet.createdAt)))
                views.setImageViewBitmap(R.id.widget_pet_image, petWidgetBitmap(pet, true, mood))
                views.setContentDescription(R.id.widget_pet_image, "${pet.name}: ${mood.label}")
                val openPet = PendingIntent.getActivity(context, id * 10 + 2,
                    Intent(context, MainActivity::class.java).putExtra("open_pet", true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), flags)
                views.setOnClickPendingIntent(R.id.widget_pet_area, openPet)
                views.setOnClickPendingIntent(R.id.widget_book_area, openBook)
            } else {
                views.setOnClickPendingIntent(R.id.widget_root, openBook)
            }
            manager.updateAppWidget(id, views)
        }
    }
}
class BookCoverWidget : ReadingBookWidget()
class BookReadingWidget : ReadingBookWidget()
class WideReadingWidget : ReadingBookWidget()
class CompactPetBookWidget : ReadingBookWidget()
class WidePetBookWidget : ReadingBookWidget()
