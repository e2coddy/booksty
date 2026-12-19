package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.local.BookEntity
import com.example.ui.components.LibraryBookCard
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.AchievementMedal
import com.example.ui.screens.AvatarPicker
import com.example.ui.theme.BooknestTheme
import com.example.ui.viewmodel.BooknestUiState
import org.junit.Rule
import org.junit.Test

class CompactLayoutTest {
    @get:Rule val compose=createComposeRule()
    @Test fun largeFontBookAndMedalRemainReachable() {
        compose.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,1.8f)) {
                BooknestTheme(darkTheme=true) {
                    Column(Modifier.width(300.dp).verticalScroll(rememberScrollState())) {
                        LibraryBookCard(BookEntity("test","Очень длинное название книги для проверки маленького экрана",pages=500,progress=100,status="reading"),null,{})
                        AchievementMedal(0,"Первая книга",1,1)
                        AvatarPicker("lavender",{})
                    }
                }
            }
        }
        compose.onNodeWithText("Прочитано сегодня: 0 стр.").assertDoesNotExist()
        compose.onNodeWithText("Записать прогресс").assertDoesNotExist()
        compose.onNodeWithText("Первая книга").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Аватар",substring=false).performScrollTo().assertIsDisplayed()
    }
    @Test fun libraryOpensDetailsAndReflectsProgressWithoutOpeningEditor() {
        var edited = false
        compose.setContent {
            var book by remember { mutableStateOf(BookEntity("test", "Тестовая книга", "Автор", pages=500, progress=100, status="reading")) }
            BooknestTheme(darkTheme=false) {
                LibraryScreen(
                    uiState=BooknestUiState(loaded=true, allVisibleBooks=listOf(book), filteredBooks=listOf(book)),
                    resolveCoverFile={null}, onBack={}, onAddBook={}, onSearchQueryChange={}, onStatusFilterChange={},
                    onOpenBook={edited=true}, onToggleFavorite={book=book.copy(favorite=!book.favorite)},
                    onSetPosition={_,position,_,_-> book=book.copy(progress=position)}
                )
            }
        }
        compose.onNodeWithText("Прогресс чтения",substring=false).assertDoesNotExist()
        compose.onNodeWithTag("library_book_card_test").performClick()
        compose.onNodeWithText("О книге").assertIsDisplayed()
        compose.onNodeWithText("Текущая страница").performScrollTo().assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText("100")).performTextReplacement("120")
        compose.onNodeWithText("Записать прогресс").performScrollTo().performClick()
        compose.onNodeWithText("Прочитано на текущий момент: 120").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Редактировать").performClick()
        compose.runOnIdle { check(edited) }
        compose.onNodeWithText("О книге").assertDoesNotExist()
    }
}
