package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * High-level media category for secure group attachments and voice messages.
 */
enum class MediaCategory(val label: String, val messageType: MessageType) {
    PHOTO("Photos", MessageType.IMAGE_ATTACHMENT),
    PDF("PDF", MessageType.DOC_ATTACHMENT),
    WORD("Word", MessageType.DOC_ATTACHMENT),
    EXCEL("Excel", MessageType.DOC_ATTACHMENT),
    POWERPOINT("PowerPoint", MessageType.DOC_ATTACHMENT),
    DOCUMENT("Documents", MessageType.DOC_ATTACHMENT),
    AUDIO("Audio", MessageType.DOC_ATTACHMENT),
    VOICE_NOTE("Voice Note", MessageType.VOICE_NOTE),
    VIDEO("Video", MessageType.DOC_ATTACHMENT),
    OTHER("Other Files", MessageType.DOC_ATTACHMENT);

    companion object {
        fun fromRaw(raw: String?): MediaCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

/**
 * Single source of truth for allowed file formats, blocked executables, MIME filtering,
 * and chunked authenticated Firestore inline-storage limits.
 */
object MediaSecurityPolicy {
    /**
     * Inline Firestore chunked storage cap (4 MB raw payload).
     * Files larger than 4 MB require enabling Firebase Storage in Firebase Console.
     */
    const val MAX_INLINE_FILE_BYTES: Long = 4L * 1024L * 1024L
    const val CHUNK_RAW_BYTES: Int = 450_000
    const val MAX_CHUNKS: Int = 10

    val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif")
    val PDF_EXTENSIONS = setOf("pdf")
    val WORD_EXTENSIONS = setOf("doc", "docx")
    val EXCEL_EXTENSIONS = setOf("xls", "xlsx", "csv")
    val PPT_EXTENSIONS = setOf("ppt", "pptx")
    val TEXT_EXTENSIONS = setOf("txt", "csv", "json")
    val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "ogg", "webm", "opus")
    val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov")
    val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z")

    val ALLOWED_EXTENSIONS: Set<String> =
        IMAGE_EXTENSIONS + PDF_EXTENSIONS + WORD_EXTENSIONS + EXCEL_EXTENSIONS +
            PPT_EXTENSIONS + TEXT_EXTENSIONS + AUDIO_EXTENSIONS + VIDEO_EXTENSIONS +
            ARCHIVE_EXTENSIONS

    val BLOCKED_EXECUTABLE_EXTENSIONS = setOf(
        "apk", "exe", "msi", "bat", "cmd", "sh", "ps1", "js", "mjs",
        "html", "htm", "svg", "dex", "jar", "so", "dll", "scr", "vbs"
    )

    val IMAGE_MIME_TYPES = arrayOf("image/jpeg", "image/png", "image/webp", "image/gif")
    val DOCUMENT_MIME_TYPES = arrayOf(
        "application/pdf",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "text/plain",
        "text/csv"
    )
    val PDF_MIME_TYPES = arrayOf("application/pdf")
    val WORD_MIME_TYPES = arrayOf(
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    )
    val EXCEL_MIME_TYPES = arrayOf(
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "text/csv"
    )
    val PPT_MIME_TYPES = arrayOf(
        "application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    )
    val AUDIO_MIME_TYPES = arrayOf(
        "audio/mpeg", "audio/mp4", "audio/aac", "audio/x-m4a", "audio/wav", "audio/ogg", "audio/webm"
    )
    val VIDEO_MIME_TYPES = arrayOf("video/mp4", "video/webm", "video/quicktime")
    val OTHER_SAFE_MIME_TYPES = arrayOf(
        "application/zip",
        "application/x-rar-compressed",
        "application/vnd.rar",
        "application/x-7z-compressed",
        "application/json",
        "text/plain",
        "text/csv",
        "application/octet-stream"
    )

    private val EXTENSION_TO_MIME = mapOf(
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "pdf" to "application/pdf",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "txt" to "text/plain",
        "csv" to "text/csv",
        "json" to "application/json",
        "zip" to "application/zip",
        "rar" to "application/vnd.rar",
        "7z" to "application/x-7z-compressed",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "opus" to "audio/ogg",
        "mp4" to "video/mp4",
        "webm" to "video/webm",
        "mov" to "video/quicktime"
    )

    fun extractExtension(fileName: String): String {
        val clean = fileName.trim().substringAfterLast('/').substringAfterLast('\\')
        return clean.substringAfterLast('.', "").lowercase()
    }

    fun sanitizeFileName(rawName: String, fallbackExt: String = ""): String {
        val trimmed = rawName.trim()
            .replace(Regex("[\\r\\n\\t/\\\\:*?\"<>|]"), "_")
            .take(120)
        return when {
            trimmed.isNotBlank() -> trimmed
            fallbackExt.isNotBlank() -> "attachment.${fallbackExt.lowercase()}"
            else -> "attachment.bin"
        }
    }

    fun resolveMimeType(fileName: String, reportedMime: String?): String {
        val ext = extractExtension(fileName)
        if (!reportedMime.isNullOrBlank() && reportedMime != "application/octet-stream") {
            return reportedMime.trim().lowercase().substringBefore(';')
        }
        return EXTENSION_TO_MIME[ext] ?: "application/octet-stream"
    }

    fun classifyCategory(fileName: String, mimeType: String, isVoiceNote: Boolean = false): MediaCategory {
        if (isVoiceNote) return MediaCategory.VOICE_NOTE
        val ext = extractExtension(fileName)
        val mime = mimeType.lowercase()
        return when {
            ext in IMAGE_EXTENSIONS || mime.startsWith("image/") -> MediaCategory.PHOTO
            ext in PDF_EXTENSIONS || mime == "application/pdf" -> MediaCategory.PDF
            ext in WORD_EXTENSIONS || mime.contains("word") -> MediaCategory.WORD
            ext in EXCEL_EXTENSIONS || mime.contains("sheet") || mime.contains("excel") || ext == "csv" -> MediaCategory.EXCEL
            ext in PPT_EXTENSIONS || mime.contains("presentation") || mime.contains("powerpoint") -> MediaCategory.POWERPOINT
            ext in AUDIO_EXTENSIONS || mime.startsWith("audio/") -> MediaCategory.AUDIO
            ext in VIDEO_EXTENSIONS || mime.startsWith("video/") -> MediaCategory.VIDEO
            ext in TEXT_EXTENSIONS || mime.startsWith("text/") -> MediaCategory.DOCUMENT
            else -> MediaCategory.OTHER
        }
    }

    fun validateFile(fileName: String, sizeBytes: Long, isVoiceNote: Boolean = false): Result<String> {
        if (sizeBytes <= 0L) {
            return Result.failure(IllegalArgumentException("Selected file is empty."))
        }
        if (sizeBytes > MAX_INLINE_FILE_BYTES) {
            return Result.failure(
                IllegalArgumentException(
                    "File is ${formatFileSize(sizeBytes)}. Current secure Firestore storage supports up to 4 MB per file. Enable Firebase Storage in Firebase Console for larger files."
                )
            )
        }
        val ext = extractExtension(fileName)
        if (ext in BLOCKED_EXECUTABLE_EXTENSIONS) {
            return Result.failure(
                IllegalArgumentException(".$ext files are blocked for security reasons.")
            )
        }
        if (!isVoiceNote && ext !in ALLOWED_EXTENSIONS) {
            return Result.failure(
                IllegalArgumentException("File type '.$ext' is not in the ELITE GUARD safe allowlist.")
            )
        }
        return Result.success(ext.ifBlank { if (isVoiceNote) "m4a" else "bin" })
    }

    fun formatFileSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> "${"%.1f".format(safe / 1024.0)} KB"
            else -> "${"%.2f".format(safe / (1024.0 * 1024.0))} MB"
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val mins = totalSeconds / 60L
        val secs = totalSeconds % 60L
        return "%d:%02d".format(mins, secs)
    }

    fun isPreviewableInline(category: MediaCategory, ext: String): Boolean = when (category) {
        MediaCategory.PHOTO, MediaCategory.PDF, MediaCategory.VOICE_NOTE, MediaCategory.AUDIO -> true
        MediaCategory.DOCUMENT -> ext in setOf("txt", "csv", "json")
        MediaCategory.EXCEL -> ext == "csv"
        else -> false
    }
}

/**
 * Stored in `conversations/{convId}/media/{mediaId}`.
 * Actual binary bytes are stored in authenticated chunks under `.../media/{mediaId}/chunks/{index}`
 * (no permanent public URLs are exposed).
 */
@Keep
@IgnoreExtraProperties
data class ChatMediaRecord(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val messageId: String = "",
    val uploaderId: String = "",
    val uploaderName: String = "",
    val participantUids: List<String> = emptyList(),
    val fileName: String = "",
    val mimeType: String = "",
    val fileExtension: String = "",
    val fileCategory: String = MediaCategory.OTHER.name,
    val fileSizeBytes: Long = 0L,
    val chunkCount: Long = 1L,
    val audioDurationMs: Long = 0L,
    val allowDownload: Boolean = false,
    val forwardingRestricted: Boolean = true,
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Immutable audit record in `conversations/{convId}/media_audit/{auditId}`.
 */
@Keep
@IgnoreExtraProperties
data class MediaAuditEntry(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val mediaId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "", // UPLOADED, VIEWED, DOWNLOADED, POLICY_UPDATED, DELETED
    val fileName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class MediaUploadProgress(
    val fileName: String,
    val fileSizeBytes: Long,
    val categoryLabel: String,
    val progressFraction: Float,
    val isVoiceNote: Boolean = false
)
