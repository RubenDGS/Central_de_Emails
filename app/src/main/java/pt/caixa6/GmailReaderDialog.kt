package pt.caixa6

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/** A bounded message viewport, with controls outside the email's HTML. */
internal class GmailReaderDialog(
    context: Context,
    header: View,
    message: View,
    onReply: () -> Unit,
    onActions: () -> Unit
) : Dialog(context, android.R.style.Theme_Material_Light_NoActionBar) {
    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private fun control(label: String, click: () -> Unit) = Button(this.context).apply {
        text = label
        contentDescription = label
        isAllCaps = false
        textSize = 14f
        minWidth = 0
        minimumWidth = 0
        minHeight = dp(48)
        minimumHeight = dp(48)
        setTextColor(Color.rgb(32, 33, 36))
        backgroundTintList = ColorStateList.valueOf(Color.rgb(236, 239, 241))
        setOnClickListener { click() }
    }

    internal val closeButton = control("Voltar") { dismiss() }
    internal val actionsButton = control("Ações") { dismiss(); onActions() }
    internal val replyButton = control("Responder") { dismiss(); onReply() }.apply {
        setTextColor(Color.WHITE)
        backgroundTintList = ColorStateList.valueOf(Color.rgb(44, 105, 97))
    }
    internal val toolbar = LinearLayout(this.context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(closeButton)
        addView(TextView(context).apply {
            text = "Email"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.rgb(32, 33, 36))
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(actionsButton)
    }
    internal val headerScroll = ScrollView(this.context).apply { addView(header) }
    internal val messageView = message
    internal val root: LinearLayout = ReaderColumn(this.context, toolbar, headerScroll, replyButton, dp(160)).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.WHITE)
        addView(toolbar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(headerScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(160)))
        addView(message, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(replyButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    init {
        val horizontal = dp(12)
        val vertical = dp(8)
        root.setPadding(horizontal, vertical, horizontal, vertical)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            // Always start from the original padding: repeated dispatches and
            // rotation must not accumulate padding or cover the controls.
            view.setPadding(horizontal + safe.left, vertical + safe.top,
                horizontal + safe.right, vertical + safe.bottom)
            insets
        }
        window?.let { window ->
            WindowCompat.setDecorFitsSystemWindows(window, false)
            @Suppress("DEPRECATION")
            run {
                window.statusBarColor = Color.TRANSPARENT
                window.navigationBarColor = Color.TRANSPARENT
            }
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = true
                isAppearanceLightNavigationBars = true
            }
        }
        setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override fun show() {
        super.show()
        window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        ViewCompat.requestApplyInsets(root)
    }

    private class ReaderColumn(
        context: Context,
        private val toolbar: View,
        private val header: View,
        private val footer: View,
        private val preferredHeaderHeight: Int
    ) : LinearLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                val childWidth = getChildMeasureSpec(widthMeasureSpec, paddingLeft + paddingRight, LayoutParams.MATCH_PARENT)
                val freeHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                toolbar.measure(childWidth, freeHeight)
                footer.measure(childWidth, freeHeight)
                val remaining = (MeasureSpec.getSize(heightMeasureSpec) - paddingTop - paddingBottom -
                    toolbar.measuredHeight - footer.measuredHeight).coerceAtLeast(0)
                // Long headers/attachments stay scrollable. In landscape the
                // header shrinks to keep a useful, independently scrolling body.
                header.layoutParams.height = minOf(preferredHeaderHeight, remaining / 3)
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }
}
