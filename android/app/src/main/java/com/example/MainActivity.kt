package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.launch
import com.example.data.local.BackupManager
import com.example.data.local.BooknestDatabase
import com.example.data.local.CoverStorageManager
import com.example.data.local.ThemePreferences
import com.example.data.repository.BooknestRepository
import com.example.ui.BooknestApp
import com.example.ui.viewmodel.BooknestViewModel
import com.example.ui.viewmodel.BooknestViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = BooknestDatabase.getInstance(applicationContext)
        val coverStorage = CoverStorageManager(applicationContext)
        val backupManager = BackupManager(applicationContext, coverStorage)
        val themePreferences = ThemePreferences(applicationContext)
        val repository = BooknestRepository(
            bookDao = database.bookDao(),
            appStateDao = database.appStateDao(),
            coverStorage = coverStorage,
            backupManager = backupManager,
            themePreferences = themePreferences,
            onPetChanged = { com.example.widget.PetWidget.refreshAll(applicationContext) },
            database = database,
            isChildMode = { applicationContext.getSharedPreferences("booksty_child_mode", MODE_PRIVATE).getBoolean("enabled", false) }
        )

        val viewModel = ViewModelProvider(
            this,
            BooknestViewModelFactory(repository)
        )[BooknestViewModel::class.java]

        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.syncLive(com.example.data.remote.BookstyApi.get(applicationContext))
        } }

        setContent {
            BooknestApp(viewModel = viewModel, openPet = intent.getBooleanExtra("open_pet", false),
                openProgressBookId = intent.getStringExtra("open_progress_book_id"))
        }
    }
}
