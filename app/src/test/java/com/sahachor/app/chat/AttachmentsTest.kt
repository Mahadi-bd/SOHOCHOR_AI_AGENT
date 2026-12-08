package com.sahachor.app.chat

import org.junit.Assert.*
import org.junit.Test

class AttachmentsTest {
    @Test fun fileTypesAreRecognised() {
        assertEquals(AttachKind.PDF, AttachmentFormat.kindFor("Report.PDF"))
        assertEquals(AttachKind.TEXT, AttachmentFormat.kindFor("নোট.docx"))
        assertEquals(AttachKind.TEXT, AttachmentFormat.kindFor("data.csv"))
        assertEquals(AttachKind.IMAGE, AttachmentFormat.kindFor("photo.jpeg"))
        assertNull(AttachmentFormat.kindFor("program.exe"))
    }

    @Test fun storedMessageKeepsFileTextButTheScreenFoldsIt() {
        val txt = Attached("a.txt", AttachKind.TEXT, "hello\nworld", emptyList(), null)
        val img = Attached("p.jpg", AttachKind.IMAGE, null, listOf(ByteArray(1)), null)
        val stored = AttachmentFormat.stored("সারাংশ দাও", listOf(txt, img))
        assertTrue(stored.startsWith("সারাংশ দাও") && stored.contains("hello\nworld"))
        val shown = AttachmentFormat.display(stored)
        assertFalse(shown.contains("hello"))
        assertTrue(shown.contains("📎 a.txt (লেখা পড়া হয়েছে)") && shown.contains("📎 p.jpg (ছবি/PDF পড়া হয়েছে)"))
        assertEquals("", AttachmentFormat.suffix(emptyList()))
        assertEquals("সাধারণ বার্তা", AttachmentFormat.display("সাধারণ বার্তা"))
    }
}
