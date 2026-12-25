package com.example

import com.example.data.model.ChatMessage
import com.example.data.model.MediaCategory
import com.example.data.model.MediaSecurityPolicy
import com.example.data.model.MessageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatMediaPolicyTest {

    @Test
    fun allowedExtensionsAreAcceptedUnderSizeLimit() {
        val validFiles = listOf(
            "photo.jpg", "scan.jpeg", "diagram.png", "banner.webp", "anim.gif",
            "syllabus.pdf", "notes.doc", "report.docx", "marks.xls", "sheet.xlsx",
            "data.csv", "deck.ppt", "slides.pptx", "readme.txt", "config.json",
            "bundle.zip", "archive.rar", "backup.7z",
            "track.mp3", "voice.m4a", "clip.aac", "wave.wav", "audio.ogg", "memo.opus",
            "video.mp4", "stream.webm", "clip.mov"
        )
        for (name in validFiles) {
            val res = MediaSecurityPolicy.validateFile(name, 128_000L)
            assertTrue("Expected $name to be allowed but failed: ${res.exceptionOrNull()?.message}", res.isSuccess)
        }
    }

    @Test
    fun dangerousExecutablesAreBlocked() {
        val dangerous = listOf(
            "installer.apk", "payload.exe", "setup.msi", "run.bat", "script.cmd",
            "hack.sh", "evil.ps1", "xss.js", "module.mjs", "page.html",
            "page.htm", "vector.svg", "patch.dex", "lib.jar", "native.so", "bad.dll"
        )
        for (name in dangerous) {
            val res = MediaSecurityPolicy.validateFile(name, 2048L)
            assertTrue("Expected $name to be blocked", res.isFailure)
        }
    }

    @Test
    fun oversizedAndEmptyFilesAreRejected() {
        assertTrue(MediaSecurityPolicy.validateFile("huge.pdf", MediaSecurityPolicy.MAX_INLINE_FILE_BYTES + 1L).isFailure)
        assertTrue(MediaSecurityPolicy.validateFile("empty.pdf", 0L).isFailure)
    }

    @Test
    fun voiceNoteClassifiesAndFormatsCorrectly() {
        val cat = MediaSecurityPolicy.classifyCategory("voice_123.m4a", "audio/mp4", isVoiceNote = true)
        assertEquals(MediaCategory.VOICE_NOTE, cat)
        assertEquals(MessageType.VOICE_NOTE, cat.messageType)
        assertEquals("0:05", MediaSecurityPolicy.formatDuration(5_200L))
        assertEquals("1:12", MediaSecurityPolicy.formatDuration(72_900L))
    }

    @Test
    fun chatMessageDefaultsRemainBackwardCompatible() {
        val legacyMsg = ChatMessage(
            id = "m1",
            senderId = "u1",
            ciphertext = "hello"
        )
        assertFalse(legacyMsg.hasAttachment)
        assertTrue(legacyMsg.forwardingRestricted)
        assertFalse(legacyMsg.allowDownload)
        assertEquals("hello", legacyMsg.ciphertext)
    }

    @Test
    fun filenameSanitizerStripsPathTraversalAndControlChars() {
        val cleaned = MediaSecurityPolicy.sanitizeFileName("../../evil\nfile:name?.pdf")
        assertFalse(cleaned.contains("/"))
        assertFalse(cleaned.contains("\\"))
        assertFalse(cleaned.contains("\n"))
        assertFalse(cleaned.contains("?"))
        assertTrue(cleaned.endsWith(".pdf"))
    }
}
