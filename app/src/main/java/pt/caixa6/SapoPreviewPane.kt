package pt.caixa6

import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.Button
import android.widget.LinearLayout

/** Native close control stays outside the web document, including the PDF viewer. */
internal class SapoPreviewPane(context: Context, content: View, onClose: () -> Unit) : LinearLayout(context) {
    val closeButton = Button(context).apply {
        text = "← Fechar anexo e voltar ao email"
        isAllCaps = false
        textSize = 15f
        setTextColor(Color.rgb(48, 36, 61))
        setBackgroundColor(Color.rgb(237, 224, 245))
        minimumHeight = (52 * resources.displayMetrics.density).toInt()
        setOnClickListener { onClose() }
    }
    init {
        orientation = VERTICAL
        addView(closeButton, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }
}
