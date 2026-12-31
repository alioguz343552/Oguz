package com.oguz.askbalonu

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [26, 34], qualifiers = "w400dp-h800dp-xhdpi")
class AppTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun views(context: Context) =
        Shadow.extract<ShadowWindowManagerImpl>(context.getSystemService(WindowManager::class.java)).views

    private fun texts(view: View, value: String): View {
        val found = ArrayList<View>()
        view.findViewsWithText(found, value, View.FIND_VIEWS_WITH_TEXT)
        return found.firstOrNull { (it as TextView).text.toString() == value } ?: found.first()
    }

    private fun touch(view: View, action: Int, x: Float, y: Float) =
        view.dispatchTouchEvent(MotionEvent.obtain(0, 0, action, x, y, 0))

    private fun snapshot(view: View, name: String, w: Int, h: Int) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap).apply { drawColor(Color.WHITE) })
        File("build/snapshots").mkdirs()
        File("build/snapshots/$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun tapOpensPanelAndMessageIsCopiedWithoutAnswer() {
        ShadowSettings.setCanDrawOverlays(true)
        val service = Robolectric.buildService(BubbleService::class.java, Intent()).create().startCommand(0, 1)
        fun views() = views(service.get())
        assertEquals(1, views().size)

        touch(views()[0], MotionEvent.ACTION_DOWN, 5f, 5f)
        touch(views()[0], MotionEvent.ACTION_UP, 5f, 5f)
        assertEquals(2, views().size)
        val panel = views()[1] as PanelView
        snapshot(panel, "panel", 752, 800)
        panel.show(2)
        snapshot(panel, "film", 752, 800)

        (texts(panel, "🚢").parent as View).performClick()
        val clip = app.getSystemService(ClipboardManager::class.java).primaryClip!!
        assertEquals("Bu hangi film? 🚢🧊💔", clip.getItemAt(0).text)
        assertEquals("panel kapanmalı", 1, views().size)

        service.destroy()
        assertEquals(0, views().size)
    }

    @Test
    fun dragMovesBubbleWithoutOpeningPanel() {
        ShadowSettings.setCanDrawOverlays(true)
        val service = Robolectric.buildService(BubbleService::class.java, Intent()).create().startCommand(0, 1)
        fun views() = views(service.get())
        val params = views()[0].layoutParams as WindowManager.LayoutParams
        touch(views()[0], MotionEvent.ACTION_DOWN, 500f, 500f)
        touch(views()[0], MotionEvent.ACTION_MOVE, 300f, 600f)
        touch(views()[0], MotionEvent.ACTION_UP, 300f, 600f)
        val moved = views()[0].layoutParams as WindowManager.LayoutParams
        assertEquals(1, views().size)
        assertEquals(800 - 112 - 16 - 200, moved.x)
        assertTrue(params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0)
        service.destroy()
    }

    @Test
    fun withoutPermissionServiceStops() {
        ShadowSettings.setCanDrawOverlays(false)
        val service = Robolectric.buildService(BubbleService::class.java, Intent()).create().startCommand(0, 1)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        assertEquals(0, views(service.get()).size)
    }

    @Test
    fun ownMessagesAreSaved() {
        assertTrue(Messages.add(app, "  Bizim şaka  "))
        assertFalse(Messages.add(app, "Bizim şaka"))
        assertFalse(Messages.add(app, "  "))
        assertEquals(listOf("Bizim şaka"), Messages.all(app).last().messages.map { it.text })
        ShadowSettings.setCanDrawOverlays(true)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        snapshot(activity.findViewById(android.R.id.content), "main", 800, 1600)
        Messages.remove(app, "Bizim şaka")
        assertTrue(Messages.own(app).isEmpty())
    }

    @Test
    fun startButtonAsksForPermissionThenStartsService() {
        ShadowSettings.setCanDrawOverlays(false)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val content = controller.get().findViewById<View>(android.R.id.content)
        texts(content, "İzin ver").performClick()
        assertEquals(
            "android.settings.action.MANAGE_OVERLAY_PERMISSION",
            shadowOf(controller.get()).nextStartedActivity.action,
        )
        ShadowSettings.setCanDrawOverlays(true)
        controller.pause().resume()
        texts(content, "Balonu aç").performClick()
        assertEquals(BubbleService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
    }
}
