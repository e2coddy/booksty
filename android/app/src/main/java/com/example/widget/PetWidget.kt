package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.*
import com.example.data.model.*
import com.example.ui.components.petWidgetBitmap
import kotlinx.coroutines.*

open class PetWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { ids.forEach { update(context, it) } } finally { pending.finish() }
        }
    }
    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { prefs(context, it).edit().clear().apply() }
    }
    companion object {
        fun prefs(c: Context, id: Int) = c.getSharedPreferences("pet_widget_$id", Context.MODE_PRIVATE)
        fun refreshAll(c: Context) {
            ReadingBookWidget.refreshAll(c)
            val manager = AppWidgetManager.getInstance(c)
            for (type in listOf(MiniPetWidget::class.java, SmallPetWidget::class.java, MediumPetWidget::class.java, WidePetWidget::class.java)) {
                val ids = manager.getAppWidgetIds(ComponentName(c, type))
                if (ids.isNotEmpty()) c.sendBroadcast(Intent(c, type).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
            }
        }
        suspend fun update(c: Context, id: Int) {
            val manager = AppWidgetManager.getInstance(c)
            val provider = manager.getAppWidgetInfo(id)?.provider?.className ?: return
            val mini = provider == MiniPetWidget::class.java.name
            val layout = when (provider) {
                MiniPetWidget::class.java.name -> R.layout.pet_widget_mini
                SmallPetWidget::class.java.name -> R.layout.pet_widget_small
                WidePetWidget::class.java.name -> R.layout.pet_widget_wide
                else -> R.layout.pet_widget_medium
            }
            val database = BooknestDatabase.getInstance(c)
            val last = database.bookDao().getAllBooksIncludingDeleted().filterNot { it.deleted }.flatMap { ReadingHistory.parse(it.readingHistory) }.filter { it.pages > 0 }.maxOfOrNull { it.day }
            val raw = database.appStateDao().getValue("pet")
            val pet = BackupManager(c, CoverStorageManager(c)).deserializePet(raw) ?: PetState(PetCatalog.defaultNames.first())
            val progress = PetCatalog.progressForXp(pet.xp)
            val settings = prefs(c, id)
            val bg = if (mini) Color.TRANSPARENT else settings.getInt("background", 0xFFE9E0F5.toInt())
            val ink = settings.getInt("text", Color.BLACK)
            val views = RemoteViews(c.packageName, layout)
            views.setInt(R.id.pet_root, "setBackgroundColor", bg)
            val mood = PetEmotions.mood(last ?: java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(pet.createdAt)))
            views.setImageViewBitmap(R.id.pet_image, petWidgetBitmap(pet, mini || settings.getBoolean("accessories", true), mood))
            views.setContentDescription(R.id.pet_image, "${pet.name}: ${mood.label}")
            if (!mini) {
            views.setTextViewText(R.id.pet_name, pet.name)
            views.setTextViewText(R.id.pet_stage, "Стадия ${progress.level}/14 · ${mood.label}")
            views.setTextViewText(R.id.pet_xp, "${pet.xp.coerceIn(0, PetCatalog.MAX_XP)} / ${progress.nextLevelMinXp} XP")
            views.setProgressBar(R.id.pet_progress, 100, (progress.progressFraction * 100).toInt(), false)
            for ((view, key) in listOf(R.id.pet_name to "name", R.id.pet_stage to "stage", R.id.pet_xp to "xp", R.id.pet_progress to "xp")) {
                views.setViewVisibility(view, if (settings.getBoolean(key, true)) View.VISIBLE else View.GONE)
            }
            for (view in listOf(R.id.pet_name, R.id.pet_stage, R.id.pet_xp, R.id.pet_settings)) views.setTextColor(view, ink)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            views.setOnClickPendingIntent(R.id.pet_root, PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).putExtra("open_pet", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), flags))
            if (!mini) views.setOnClickPendingIntent(R.id.pet_settings, PendingIntent.getActivity(c, id, Intent(c, PetWidgetSettings::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), flags))
            manager.updateAppWidget(id, views)
        }
    }
}
class SmallPetWidget : PetWidget()
class MediumPetWidget : PetWidget()
class WidePetWidget : PetWidget()

class MiniPetWidget : PetWidget()
