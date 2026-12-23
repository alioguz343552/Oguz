package com.example.mapreviewmanager

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Runs the real activity against a real Room database. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class MainActivityTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun add(place: String, text: String, star: Int) {
        rule.onNodeWithContentDescription("Yorum ekle").performClick()
        rule.onNodeWithText("Kaydet").assertIsNotEnabled()
        rule.onNodeWithText("Mekân adı").performTextInput(place)
        rule.onNodeWithText("Yorumunuz").performTextInput(text)
        rule.onNodeWithContentDescription("$star yıldız ver").performClick()
        rule.onNodeWithText("Kaydet").performClick()
        rule.waitUntilAtLeastOneExists(hasText(place), 5_000)
    }

    private fun screenshot(name: String) {
        rule.waitForIdle()
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun addSearchEditAndDelete() {
        add("İskele Kafe", "Manzara çok güzel", 4)
        add("Merkez Lokantası", "Servis yavaş", 2)
        rule.onNodeWithContentDescription("4 / 5 yıldız").assertExists()

        screenshot("main")

        rule.onNodeWithText("Yorum ara").performTextInput("iskele")
        rule.onNodeWithText("İskele Kafe").assertExists()
        rule.onNodeWithText("Merkez Lokantası").assertDoesNotExist()

        rule.onNodeWithContentDescription("Düzenle").performClick()
        rule.onNode(hasText("Manzara çok güzel") and hasSetTextAction())
            .performTextReplacement("Çay da güzel")
        screenshot("edit")
        rule.onNodeWithText("Kaydet").performClick()
        rule.waitUntilAtLeastOneExists(hasText("Çay da güzel"), 5_000)

        // Data and the search query must survive the activity being recreated.
        rule.activityRule.scenario.recreate()
        rule.waitUntilAtLeastOneExists(hasText("Çay da güzel"), 5_000)

        rule.onNodeWithContentDescription("Sil").performClick()
        rule.onNodeWithText("Sil").performClick()
        rule.waitUntilDoesNotExist(hasContentDescription("Sil"), 5_000)
        rule.onNodeWithText("Aramayla eşleşen yorum yok.").assertExists()
    }
}
