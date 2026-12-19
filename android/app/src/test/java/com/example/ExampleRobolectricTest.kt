package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Booksty", appName)
  }

  @Test
  fun `pet catalog supports heavy readers and endless levels`() {
    val early = com.example.data.model.PetCatalog.progressForXp(0)
    assertEquals(1, early.level)
    assertEquals(50, early.xpForNextLevel)

    val mid = com.example.data.model.PetCatalog.progressForXp(4_000)
    assertEquals(8, mid.level)
    assertEquals("Мастер переплёта", mid.stage.name)

    val endgame = com.example.data.model.PetCatalog.progressForXp(65_000)
    assertEquals(14, endgame.level)
    assertEquals(0, endgame.masteryRank)
    assertEquals(0, endgame.xpForNextLevel)
  }
}
