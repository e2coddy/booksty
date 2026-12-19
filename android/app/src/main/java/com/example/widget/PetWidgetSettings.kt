package com.example.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*

class PetWidgetSettings : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, result)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.packageName != packageName) { finish(); return }
        val prefs = PetWidget.prefs(this, id)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 48, 32, 32) }
        fun label(value: String) { root.addView(TextView(this).apply { text = value; textSize = 18f }) }
        label("Настройки виджета Booksty")
        label("Цвет фона (#RRGGBB или #AARRGGBB)")
        val bg = EditText(this).apply { setSingleLine(); setText(String.format("#%08X", prefs.getInt("background", 0xFFE9E0F5.toInt()))) }; root.addView(bg)
        val transparent = Button(this).apply { text = "Прозрачный фон"; setOnClickListener { bg.setText("#00000000") } }; root.addView(transparent)
        label("Цвет текста (#RRGGBB)")
        val ink = EditText(this).apply { setSingleLine(); setText(String.format("#%08X", prefs.getInt("text", Color.BLACK))) }; root.addView(ink)
        val checks = listOf("name" to "Имя питомца", "xp" to "Опыт и шкала", "stage" to "Стадия взросления", "accessories" to "Аксессуары").map { (key, title) ->
            key to CheckBox(this).apply { text = title; isChecked = prefs.getBoolean(key, true); root.addView(this) }
        }
        val save = Button(this).apply { text = "Сохранить" }; root.addView(save)
        save.setOnClickListener {
            val background = runCatching { Color.parseColor(bg.text.toString().trim()) }.getOrNull()
            val foreground = runCatching { Color.parseColor(ink.text.toString().trim()) }.getOrNull()
            if (background == null || foreground == null) { Toast.makeText(this, "Проверь цвет", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            val edit = prefs.edit().putInt("background", background).putInt("text", foreground)
            checks.forEach { (key, box) -> edit.putBoolean(key, box.isChecked) }; edit.apply()
            save.isEnabled = false
            lifecycleScope.launch {
                try { withContext(Dispatchers.IO) { PetWidget.update(this@PetWidgetSettings, id) }; setResult(Activity.RESULT_OK, result); finish() }
                catch (e: Exception) { save.isEnabled = true; Toast.makeText(this@PetWidgetSettings, "Не удалось обновить виджет", Toast.LENGTH_SHORT).show() }
            }
        }
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
