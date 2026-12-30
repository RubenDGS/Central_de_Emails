package pt.caixa6

import android.app.Application
import android.view.View
import android.widget.LinearLayout
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = Application::class)
class SapoPreviewPaneTest {
    @Test fun closeButtonStaysOutsideTheViewerAndClosesOnce() {
        val context = RuntimeEnvironment.getApplication()
        val document = View(context);var closed = 0
        val pane = SapoPreviewPane(context, document) { closed++ }
        assertSame(pane.closeButton, pane.getChildAt(0))
        assertSame(document, pane.getChildAt(1))
        assertTrue(pane.closeButton.text.contains("voltar ao email"))
        assertEquals(View.VISIBLE, pane.closeButton.visibility)
        assertTrue(pane.closeButton.performClick())
        assertEquals(1, closed)
    }
    @Test fun closeControlRemainsAboveTheDocumentOnSmallScreens() {
        val context = RuntimeEnvironment.getApplication()
        val pane = SapoPreviewPane(context, View(context)) { }
        pane.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
        pane.layout(0, 0, 360, 600)
        assertTrue(pane.closeButton.height > 0)
        assertTrue(pane.getChildAt(1).top >= pane.closeButton.bottom)
        assertEquals(1f, (pane.getChildAt(1).layoutParams as LinearLayout.LayoutParams).weight)
    }
}
