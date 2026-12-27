package pt.caixa6

import android.app.Activity
import android.app.Application
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = Application::class)
class GmailReaderDialogTest {
    private val activityController = Robolectric.buildActivity(Activity::class.java).setup()
    private val activity = activityController.get()
    private var dialog: GmailReaderDialog? = null

    @After fun close() { dialog?.dismiss(); activityController.pause().stop().destroy() }

    private fun reader(longHeader: Boolean = false, reply: () -> Unit = {}, actions: () -> Unit = {}): GmailReaderDialog {
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(activity).apply { text = if (longHeader) "Assunto e destinatários\n".repeat(200) else "Assunto\nDe: pessoa@example.com" })
        }
        return GmailReaderDialog(activity, header, TextView(activity).apply { text = "Mensagem completa\n".repeat(2000) }, reply, actions)
            .also { dialog = it; it.show() }
    }

    private fun layout(reader: GmailReaderDialog, width: Int, height: Int, left: Int = 0, top: Int = 28, right: Int = 0, bottom: Int = 48) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(left, top, right, bottom))
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(left, top, 0, 0))
            .build()
        ViewCompat.dispatchApplyWindowInsets(reader.root, insets)
        reader.root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        reader.root.layout(0, 0, width, height)
    }

    @Test fun portraitControlsStayInsideTheSystemBars() {
        val reader = reader()
        layout(reader, 420, 900)
        assertTrue(reader.toolbar.top >= 28)
        assertTrue(reader.replyButton.bottom <= 900 - 48)
        assertTrue(reader.messageView.top >= reader.headerScroll.bottom)
        assertTrue(reader.messageView.bottom <= reader.replyButton.top)
        assertTrue(reader.messageView.height > 200)
        assertTrue(reader.closeButton.isEnabled)
        assertTrue(reader.actionsButton.isEnabled)
        assertEquals(1f, reader.actionsButton.alpha, 0f)
    }

    @Test fun longHeadersAndAttachmentsCannotPushTheControlsOffScreen() {
        val reader = reader(longHeader = true)
        layout(reader, 420, 900)
        assertTrue(reader.headerScroll.height < 220)
        assertTrue(reader.messageView.height > 200)
        assertTrue(reader.replyButton.bottom <= 900 - 48)
        assertTrue(reader.headerScroll.getChildAt(0).height > reader.headerScroll.height)
    }

    @Test fun rotationAndRepeatedInsetsKeepControlsAccessibleWithoutAccumulatingPadding() {
        val reader = reader(longHeader = true)
        layout(reader, 420, 900)
        val top = reader.root.paddingTop
        layout(reader, 420, 900)
        assertEquals(top, reader.root.paddingTop)
        layout(reader, 900, 420, left = 44, top = 24, right = 48, bottom = 0)
        assertTrue(reader.toolbar.left >= 44)
        assertTrue(reader.toolbar.right <= 900 - 48)
        assertTrue(reader.messageView.height > 80)
        assertTrue(reader.replyButton.bottom <= 420)
        layout(reader, 420, 900)
        assertEquals(top, reader.root.paddingTop)
        assertTrue(reader.replyButton.bottom <= 900 - 48)
    }

    @Test fun largeTextStillLeavesTheMenusAndMessageReachable() {
        org.robolectric.RuntimeEnvironment.setFontScale(2f)
        try {
            val reader = reader(longHeader = true)
            layout(reader, 420, 900)
            assertTrue(reader.actionsButton.width > 0)
            assertTrue(reader.closeButton.width > 0)
            assertTrue(reader.toolbar.top >= 28)
            assertTrue(reader.replyButton.bottom <= 900 - 48)
            assertTrue(reader.messageView.height > 150)
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }

    @Test fun backClosesTheReader() {
        val reader = reader()
        reader.closeButton.performClick()
        assertFalse(reader.isShowing)
    }

    @Test fun actionsAreReachableAndOpenAfterTheReaderCloses() {
        var opened = false
        val reader = reader(actions = { opened = true; assertFalse(dialog!!.isShowing) })
        reader.actionsButton.performClick()
        assertTrue(opened)
    }

    @Test fun replyIsReachableAndOpensAfterTheReaderCloses() {
        var opened = false
        val reader = reader(reply = { opened = true; assertFalse(dialog!!.isShowing) })
        reader.replyButton.performClick()
        assertTrue(opened)
    }
}
