package com.example.data.reader

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class Fb2InkStoreTest {
    @Test fun strokesSurviveNewStoreInstanceAndAreScopedToEdition() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bookId = UUID.randomUUID().toString()
        val fingerprint = Fb2InkStore.fingerprint("This is edition one")
        val stroke = InkStroke(0xFF213456.toInt(), .006f,
            listOf(InkPoint(.2f, .4f), InkPoint(.9f, .8f)))
        Fb2InkStore(context).write(bookId, fingerprint, mapOf(4 to listOf(stroke)))
        val restored = Fb2InkStore(context).read(bookId, fingerprint)
        assertEquals(stroke, restored[4]?.single())
        assertTrue(Fb2InkStore(context).read(bookId, Fb2InkStore.fingerprint("Different edition")).isEmpty())
        assertTrue(Fb2InkStore(context).read(UUID.randomUUID().toString(), fingerprint).isEmpty())
    }

    @Test fun eraseInkKeepsOtherMarks() {
        val a = InkStroke(0, .006f, listOf(InkPoint(.2f, .3f)))
        val b = InkStroke(0, .006f, listOf(InkPoint(.8f, .9f)))
        assertEquals(listOf(b), eraseInkStrokes(listOf(a,b), listOf(InkPoint(.2f,.3f))))
    }
}
