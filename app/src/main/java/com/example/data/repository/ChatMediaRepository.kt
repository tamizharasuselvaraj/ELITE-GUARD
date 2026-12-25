package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.model.ChatMediaRecord
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.DeliveryStatus
import com.example.data.model.MediaAuditEntry
import com.example.data.model.MediaCategory
import com.example.data.model.MediaSecurityPolicy
import com.example.data.model.UserAccount
import com.example.data.security.E2eeCryptoManager
import com.example.data.security.OperationType
import com.example.data.security.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Authenticated, chunked Firestore media repository for group & direct attachments and voice notes.
 *
 * Security model:
 * - Zero permanent public URLs are exposed.
 * - Binary chunks live under `conversations/{convId}/media/{mediaId}/chunks/{index}` and require
 *   authenticated, non-suspended conversation membership enforced by `firestore.rules`.
 * - Dangerous executable extensions are blocked on both client and rules.
 * - Every upload, view, download, policy toggle, and deletion writes an immutable audit entry
 *   under `conversations/{convId}/media_audit/{auditId}`.
 */
class ChatMediaRepository(
    private val db: FirebaseFirestore,
    private val cryptoManager: E2eeCryptoManager,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing shared files.")

    data class PickedFileInfo(
        val fileName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val bytes: ByteArray
    )

    suspend fun readUriSecurely(context: Context, uri: Uri): Result<PickedFileInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "attachment"
            var reportedSize = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx).orEmpty().ifBlank { "attachment" }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        reportedSize = cursor.getLong(sizeIdx)
                    }
                }
            }
            if (reportedSize > MediaSecurityPolicy.MAX_INLINE_FILE_BYTES) {
                throw IllegalArgumentException(
                    "File is ${MediaSecurityPolicy.formatFileSize(reportedSize)}. Current secure Firestore storage supports up to 4 MB per file. Enable Firebase Storage in Firebase Console for larger files."
                )
            }
            val safeName = MediaSecurityPolicy.sanitizeFileName(displayName)
            val mimeType = MediaSecurityPolicy.resolveMimeType(safeName, resolver.getType(uri))
            val out = ByteArrayOutputStream()
            resolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MediaSecurityPolicy.MAX_INLINE_FILE_BYTES) {
                        throw IllegalArgumentException(
                            "File exceeds the 4 MB secure Firestore inline limit. Enable Firebase Storage for larger files."
                        )
                    }
                    out.write(buf, 0, read)
                }
            } ?: throw IllegalStateException("Unable to read selected file.")
            val bytes = out.toByteArray()
            MediaSecurityPolicy.validateFile(safeName, bytes.size.toLong()).getOrThrow()
            PickedFileInfo(
                fileName = safeName,
                mimeType = mimeType,
                sizeBytes = bytes.size.toLong(),
                bytes = bytes
            )
        }
    }

    suspend fun uploadChatMedia(
        conversation: Conversation,
        sender: UserAccount,
        fileName: String,
        reportedMimeType: String?,
        bytes: ByteArray,
        participantKeys: Map<String, String>,
        allowDownload: Boolean,
        isVoiceNote: Boolean = false,
        audioDurationMs: Long = 0L,
        replyTo: ChatMessage? = null,
        replyPlaintextPreview: String? = null,
        captionText: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = try {
        val uid = requireUserId()
        val safeName = MediaSecurityPolicy.sanitizeFileName(fileName, if (isVoiceNote) "m4a" else "bin")
        val ext = MediaSecurityPolicy.validateFile(safeName, bytes.size.toLong(), isVoiceNote).getOrThrow()
        val mimeType = MediaSecurityPolicy.resolveMimeType(safeName, reportedMimeType)
        val category = MediaSecurityPolicy.classifyCategory(safeName, mimeType, isVoiceNote)
        val messageType = category.messageType

        val rawChunkSize = MediaSecurityPolicy.CHUNK_RAW_BYTES
        val totalChunks = ((bytes.size + rawChunkSize - 1) / rawChunkSize).coerceAtLeast(1)
        require(totalChunks <= MediaSecurityPolicy.MAX_CHUNKS) {
            "File exceeds the 4 MB secure inline chunk limit."
        }

        val mediaId = "med_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val mediaRef = db.collection("conversations").document(conversation.id)
            .collection("media").document(mediaId)

        // 1. Create media metadata document first (strictly rules-checked)
        val mediaDoc = hashMapOf<String, Any>(
            "conversationId" to conversation.id,
            "messageId" to msgId,
            "uploaderId" to uid,
            "uploaderName" to sender.displayName.take(80).ifBlank { "Member" },
            "participantUids" to conversation.participantUids,
            "fileName" to safeName,
            "mimeType" to mimeType,
            "fileExtension" to ext,
            "fileCategory" to category.name,
            "fileSizeBytes" to bytes.size.toLong(),
            "chunkCount" to totalChunks.toLong(),
            "audioDurationMs" to audioDurationMs.coerceIn(0L, 1_800_000L),
            "allowDownload" to allowDownload,
            "forwardingRestricted" to true,
            "deleted" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        mediaRef.set(mediaDoc).await()
        onProgress(0.08f)

        // 2. Upload binary chunks with real progress reporting
        for (i in 0 until totalChunks) {
            val start = i * rawChunkSize
            val end = minOf(start + rawChunkSize, bytes.size)
            val slice = bytes.copyOfRange(start, end)
            val b64 = Base64.encodeToString(slice, Base64.NO_WRAP)
            mediaRef.collection("chunks").document(i.toString()).set(
                mapOf(
                    "index" to i.toLong(),
                    "uploaderId" to uid,
                    "data" to b64,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            onProgress(0.08f + ((i + 1).toFloat() / totalChunks.toFloat()) * 0.80f)
        }

        // 3. Create paired encrypted chat message pointing to the private mediaId (no public URL)
        val displayLabel = when {
            isVoiceNote -> "Voice Note (${MediaSecurityPolicy.formatDuration(audioDurationMs)})"
            !captionText.isNullOrBlank() -> captionText.trim().take(1800)
            else -> safeName
        }
        val encrypted = cryptoManager.encryptMessageForParticipants(
            senderId = uid,
            plaintext = displayLabel,
            participantPublicKeys = participantKeys
        )
        val msgPayload = hashMapOf<String, Any>(
            "conversationId" to conversation.id,
            "senderId" to uid,
            "senderName" to sender.displayName.take(80).ifBlank { "Member" },
            "senderRole" to sender.role,
            "participantUids" to conversation.participantUids,
            "messageType" to messageType.name,
            "ciphertext" to encrypted.ciphertextBase64,
            "iv" to encrypted.ivBase64,
            "wrappedKeys" to encrypted.wrappedKeys,
            "reactions" to emptyMap<String, String>(),
            "edited" to false,
            "deleted" to false,
            "deliveryStatus" to DeliveryStatus.SENT.name,
            "readByUids" to listOf(uid),
            "mediaId" to mediaId,
            "fileName" to safeName,
            "mimeType" to mimeType,
            "fileExtension" to ext,
            "fileCategory" to category.name,
            "fileSizeBytes" to bytes.size.toLong(),
            "audioDurationMs" to audioDurationMs.coerceIn(0L, 1_800_000L),
            "allowDownload" to allowDownload,
            "forwardingRestricted" to true,
            "chunkCount" to totalChunks.toLong(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        replyTo?.id?.let { msgPayload["replyToMessageId"] = it }
        replyPlaintextPreview?.take(120)?.let { msgPayload["replyPreview"] = it }

        db.collection("conversations").document(conversation.id)
            .collection("messages").document(msgId)
            .set(msgPayload)
            .await()

        val previewText = when {
            isVoiceNote -> "Voice Note (${MediaSecurityPolicy.formatDuration(audioDurationMs)})"
            category == MediaCategory.PHOTO -> "Photo: $safeName"
            else -> "${category.label}: $safeName"
        }.take(180)
        db.collection("conversations").document(conversation.id).update(
            mapOf(
                "lastMessagePreview" to previewText,
                "lastMessageSenderId" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        recordMediaAudit(conversation.id, mediaId, sender, "UPLOADED", safeName)
        onProgress(1f)
        Result.success(mediaId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "conversations/${conversation.id}/media")
        Result.failure(e)
    }

    suspend fun downloadMediaBytes(
        conversationId: String,
        mediaId: String,
        actor: UserAccount,
        fileName: String,
        auditAction: String = "VIEWED"
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        try {
            requireUserId()
            val mediaRef = db.collection("conversations").document(conversationId)
                .collection("media").document(mediaId)
            val metaSnap = mediaRef.get().await()
            if (!metaSnap.exists()) {
                throw IllegalStateException("This shared file is no longer available.")
            }
            if (metaSnap.getBoolean("deleted") == true) {
                throw IllegalStateException("This shared file was removed by the uploader or an admin.")
            }
            val chunksSnap = mediaRef.collection("chunks").get().await()
            val ordered = chunksSnap.documents.sortedBy { it.getLong("index") ?: it.id.toLongOrNull() ?: 0L }
            if (ordered.isEmpty()) {
                throw IllegalStateException("File payload is unavailable.")
            }
            val out = ByteArrayOutputStream()
            for (doc in ordered) {
                val b64 = doc.getString("data").orEmpty()
                if (b64.isNotBlank()) {
                    out.write(Base64.decode(b64, Base64.DEFAULT))
                }
            }
            recordMediaAudit(conversationId, mediaId, actor, auditAction, fileName)
            Result.success(out.toByteArray())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "conversations/$conversationId/media/$mediaId")
            Result.failure(e)
        }
    }

    suspend fun downloadMediaToCacheFile(
        context: Context,
        conversationId: String,
        mediaId: String,
        extension: String,
        actor: UserAccount,
        fileName: String
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeExt = extension.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "bin" }
        val cacheDir = File(context.cacheDir, "eg_secure_media").apply { mkdirs() }
        val target = File(cacheDir, "${mediaId}.$safeExt")
        if (target.exists() && target.length() > 0L) {
            recordMediaAudit(conversationId, mediaId, actor, "VIEWED", fileName)
            return@withContext Result.success(target)
        }
        downloadMediaBytes(conversationId, mediaId, actor, fileName, auditAction = "VIEWED").mapCatching { bytes ->
            target.writeBytes(bytes)
            target
        }
    }

    suspend fun toggleAllowDownload(
        conversationId: String,
        message: ChatMessage,
        actor: UserAccount,
        allowDownload: Boolean
    ): Result<Unit> = try {
        requireUserId()
        val mediaId = message.mediaId ?: throw IllegalArgumentException("Message has no attached media.")
        db.collection("conversations").document(conversationId)
            .collection("media").document(mediaId)
            .update(
                mapOf(
                    "allowDownload" to allowDownload,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        db.collection("conversations").document(conversationId)
            .collection("messages").document(message.id)
            .update(
                mapOf(
                    "allowDownload" to allowDownload,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        recordMediaAudit(conversationId, mediaId, actor, "POLICY_UPDATED", message.fileName.orEmpty())
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/media")
        Result.failure(e)
    }

    suspend fun deleteSharedMedia(
        conversationId: String,
        message: ChatMessage,
        actor: UserAccount
    ): Result<Unit> = try {
        requireUserId()
        val mediaId = message.mediaId
        if (!mediaId.isNullOrBlank()) {
            val mediaRef = db.collection("conversations").document(conversationId)
                .collection("media").document(mediaId)
            val chunksSnap = runCatching { mediaRef.collection("chunks").get().await() }.getOrNull()
            chunksSnap?.documents?.forEach { doc ->
                runCatching { doc.reference.delete().await() }
            }
            runCatching {
                mediaRef.update(
                    mapOf(
                        "deleted" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            recordMediaAudit(conversationId, mediaId, actor, "DELETED", message.fileName.orEmpty())
        }
        db.collection("conversations").document(conversationId)
            .collection("messages").document(message.id)
            .update(
                mapOf(
                    "ciphertext" to "Message deleted",
                    "deleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "conversations/$conversationId/media")
        Result.failure(e)
    }

    suspend fun fetchMediaAuditTrail(conversationId: String, mediaId: String): List<MediaAuditEntry> {
        return runCatching {
            requireUserId()
            db.collection("conversations").document(conversationId)
                .collection("media_audit")
                .whereEqualTo("mediaId", mediaId)
                .get()
                .await()
                .toObjects(MediaAuditEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }.getOrDefault(emptyList())
    }

    private suspend fun recordMediaAudit(
        conversationId: String,
        mediaId: String,
        actor: UserAccount,
        action: String,
        fileName: String
    ) {
        runCatching {
            val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            db.collection("conversations").document(conversationId)
                .collection("media_audit").document(auditId)
                .set(
                    mapOf(
                        "conversationId" to conversationId,
                        "mediaId" to mediaId,
                        "actorUid" to actor.userId,
                        "actorName" to actor.displayName.take(80).ifBlank { "Member" },
                        "action" to action,
                        "fileName" to fileName.take(160),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }
}
