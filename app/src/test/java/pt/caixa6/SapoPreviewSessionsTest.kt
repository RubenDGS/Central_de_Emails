package pt.caixa6

import org.junit.Assert.*
import org.junit.Test

class SapoPreviewSessionsTest {
    @Test fun previewDoesNotReplaceTheEmailsBrowsingSession() {
        val mail = SapoSessions<Any>()
        val original = mail.getOrCreate("rita", false) { Any() }
        val previews = SapoPreviewSessions<Any>()
        val pdf = Any();previews.put("rita", pdf)
        assertSame(pdf, previews.take("rita"))
        assertSame(original, mail.getOrCreate("rita", false) { error("Must preserve original email") })
    }
    @Test fun closingOneAccountCannotCloseAnotherAccountsPreview() {
        val previews = SapoPreviewSessions<Any>()
        val rita = Any();val leonor = Any()
        previews.put("rita", rita);previews.put("leonor", leonor)
        previews.take("rita")
        assertNull(previews.get("rita"));assertSame(leonor, previews.get("leonor"))
    }
    @Test fun aLateWindowCloseCannotCloseAReplacementPreview() {
        val previews = SapoPreviewSessions<Any>()
        val old = Any();val replacement = Any()
        previews.put("rita", old);assertSame(old, previews.put("rita", replacement))
        assertNull(previews.take("rita", old));assertSame(replacement, previews.get("rita"))
        assertSame(replacement, previews.take("rita", replacement))
    }
}
