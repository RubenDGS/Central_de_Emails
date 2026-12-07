package pt.caixa6

import org.junit.Assert.*
import org.junit.Test

class AttachmentNamesTest {
    @Test fun keepsUnicodeAndExtension() {
        assertEquals("Análise de água.pdf", AttachmentNames.safeName("Análise de água.pdf", "anexo"))
    }
    @Test fun rejectsDirectoryComponentsAndControlCharacters() {
        val name = AttachmentNames.safeName("../../secret\\photo\n.jpg", "anexo")
        assertFalse(name.contains('/'))
        assertFalse(name.contains('\\'))
        assertFalse(name.contains('\n'))
        assertTrue(name.endsWith(".jpg"))
    }
    @Test fun fallsBackForMissingOrDotNames() {
        for (name in listOf(null, "", "  ", ".", ".."))
            assertEquals("anexo-1", AttachmentNames.safeName(name, "anexo-1"))
    }
    @Test fun boundsLongNamesWithoutLosingFileExtension() {
        val name = AttachmentNames.safeName("á".repeat(500) + ".pdf", "anexo")
        assertTrue(name.endsWith(".pdf"))
        assertTrue(name.toByteArray(Charsets.UTF_8).size <= 255)
    }
    @Test fun shortOrdinaryFilenameIsPreservedExactly() {
        assertEquals("Relatório TP3 (final).xlsx",
            AttachmentNames.safeName("Relatório TP3 (final).xlsx", "anexo"))
    }
}
