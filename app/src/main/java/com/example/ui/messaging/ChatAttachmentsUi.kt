package com.example.ui.messaging

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ChatMessage
import com.example.data.model.MediaAuditEntry
import com.example.data.model.MediaCategory
import com.example.data.model.MediaSecurityPolicy
import com.example.data.model.MediaUploadProgress
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.ChampagneGoldBorder
import com.example.ui.theme.ChampagneGoldDeep
import com.example.ui.theme.ChampagneGoldSoft
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedRed
import com.example.ui.theme.SoftAmber
import com.example.ui.theme.SoftAmberBorder
import com.example.ui.theme.SoftAmberSoft
import com.example.ui.theme.SoftBeigeBorder
import com.example.ui.theme.WarmGrey
import java.io.File

fun iconForMediaCategory(category: MediaCategory): ImageVector = when (category) {
    MediaCategory.PHOTO -> Icons.Default.Image
    MediaCategory.PDF -> Icons.Default.PictureAsPdf
    MediaCategory.WORD -> Icons.Default.Description
    MediaCategory.EXCEL -> Icons.Default.TableChart
    MediaCategory.POWERPOINT -> Icons.Default.Slideshow
    MediaCategory.DOCUMENT -> Icons.Default.Description
    MediaCategory.AUDIO -> Icons.Default.AudioFile
    MediaCategory.VOICE_NOTE -> Icons.Default.Mic
    MediaCategory.VIDEO -> Icons.Default.VideoFile
    MediaCategory.OTHER -> Icons.Default.FolderZip
}

@Composable
fun AttachmentPickerDialog(
    hasPapers: Boolean,
    allowDownloadDefault: Boolean,
    onToggleAllowDownload: (Boolean) -> Unit,
    onPickCategory: (MediaCategory) -> Unit,
    onAttachPaperGuard: () -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        MediaCategory.PHOTO to "JPG, PNG, WEBP, GIF",
        MediaCategory.DOCUMENT to "TXT, CSV & Docs",
        MediaCategory.PDF to "Portable Document",
        MediaCategory.WORD to "DOC, DOCX",
        MediaCategory.EXCEL to "XLS, XLSX, CSV",
        MediaCategory.POWERPOINT to "PPT, PPTX",
        MediaCategory.AUDIO to "MP3, M4A, AAC, WAV",
        MediaCategory.VIDEO to "MP4, WEBM, MOV",
        MediaCategory.OTHER to "ZIP, RAR, 7Z, JSON"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("attachment_picker_dialog"),
        title = {
            Column {
                Text("Secure File Attachments")
                Text(
                    "Max 4 MB inline • Forwarding disabled • Authenticated only",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarmGrey
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = ChampagneGoldSoft.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, ChampagneGoldBorder),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Allow Recipients to Download",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (allowDownloadDefault) "Authorized members may save a copy" else "View-Only mode (download blocked in app)",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmGrey
                            )
                        }
                        Switch(
                            checked = allowDownloadDefault,
                            onCheckedChange = onToggleAllowDownload,
                            modifier = Modifier.testTag("attach_allow_download_switch")
                        )
                    }
                }

                options.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { (cat, hint) ->
                            Surface(
                                onClick = { onPickCategory(cat) },
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("attach_option_${cat.name.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = iconForMediaCategory(cat),
                                        contentDescription = cat.label,
                                        tint = ChampagneGoldDeep,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = cat.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = hint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WarmGrey,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }

                if (hasPapers) {
                    HorizontalDivider(color = SoftBeigeBorder)
                    OutlinedButton(
                        onClick = onAttachPaperGuard,
                        border = BorderStroke(1.dp, SoftAmberBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("attach_question_paper_button")
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = SoftAmber)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Attach Question Paper (Policy Check)", color = SoftAmber)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun MediaUploadProgressBanner(progress: MediaUploadProgress) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ChampagneGoldBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("media_upload_progress_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (progress.isVoiceNote) Icons.Default.Mic else Icons.Default.InsertDriveFile,
                        contentDescription = null,
                        tint = ChampagneGoldDeep,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Uploading ${progress.fileName} (${MediaSecurityPolicy.formatFileSize(progress.fileSizeBytes)})",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${(progress.progressFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ChampagneGoldDeep
                )
            }
            LinearProgressIndicator(
                progress = { progress.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = ChampagneGoldDeep
            )
        }
    }
}

@Composable
fun AttachmentMessageCard(
    message: ChatMessage,
    onOpenPreview: () -> Unit,
    onDownload: (() -> Unit)? = null
) {
    val category = message.parsedMediaCategory
    val extLabel = (message.fileExtension ?: "file").uppercase()
    Surface(
        onClick = onOpenPreview,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ChampagneGoldBorder),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attachment_card_${message.mediaId ?: message.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = ChampagneGoldSoft,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconForMediaCategory(category),
                            contentDescription = category.label,
                            tint = ChampagneGoldDeep,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = message.fileName ?: "Protected Attachment",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = DeepCharcoal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$extLabel • ${MediaSecurityPolicy.formatFileSize(message.fileSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmGrey
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (message.allowDownload) MutedGreen.copy(alpha = 0.14f) else SoftAmberSoft,
                    border = BorderStroke(
                        1.dp,
                        if (message.allowDownload) MutedGreen.copy(alpha = 0.4f) else SoftAmberBorder
                    ),
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (message.allowDownload) Icons.Default.Download else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (message.allowDownload) MutedGreen else SoftAmber,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = if (message.allowDownload) "No Forward • Download OK" else "View-Only • No Forward",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (message.allowDownload) MutedGreen else SoftAmber
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "View",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ChampagneGoldDeep
                    )
                    if (message.allowDownload && onDownload != null) {
                        IconButton(onClick = onDownload, modifier = Modifier.testTag("download_attachment_${message.mediaId ?: message.id}")) {
                            Icon(Icons.Default.Download, contentDescription = "Save authorized file", tint = ChampagneGoldDeep, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SecureFilePreviewDialog(
    message: ChatMessage,
    file: File?,
    isLoading: Boolean,
    errorMessage: String?,
    canManagePolicy: Boolean,
    auditTrail: List<MediaAuditEntry>,
    onToggleAllowDownload: (Boolean) -> Unit,
    onRequestDownloadSave: () -> Unit,
    onDeleteFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val category = message.parsedMediaCategory
    val ext = (message.fileExtension ?: "").lowercase()
    var showAudit by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, ChampagneGoldBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .testTag("secure_file_preview_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = message.fileName ?: "Protected File",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${ext.uppercase()} • ${MediaSecurityPolicy.formatFileSize(message.fileSizeBytes)} • Shared by ${message.senderName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmGrey
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close preview")
                    }
                }

                Surface(
                    color = SoftAmberSoft,
                    border = BorderStroke(1.dp, SoftAmberBorder),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = SoftAmber, modifier = Modifier.size(14.dp))
                        Text(
                            text = "Forwarding & resharing disabled in app. Access is audited. No app can fully prevent external cameras or OS screenshots.",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepCharcoal
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 380.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                CircularProgressIndicator(color = ChampagneGoldDeep)
                                Text("Loading authenticated file...", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        errorMessage != null -> {
                            Text(
                                text = errorMessage,
                                color = MutedRed,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                        file != null && category == MediaCategory.PHOTO -> {
                            val bmp = remember(file.absolutePath) {
                                runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                            }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = message.fileName ?: "Shared photo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                                )
                            } else {
                                Text("Unable to render image preview.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        file != null && category == MediaCategory.PDF -> {
                            InlinePdfPreview(pdfFile = file)
                        }
                        file != null && ext in setOf("txt", "csv", "json") -> {
                            val previewText = remember(file.absolutePath) {
                                runCatching { file.readText().take(24_000) }.getOrDefault("Unable to read text preview.")
                            }
                            Text(
                                text = previewText,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth().padding(12.dp)
                            )
                        }
                        else -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = iconForMediaCategory(category),
                                    contentDescription = null,
                                    tint = ChampagneGoldDeep,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = "${category.label} (${ext.uppercase()}) ready",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (message.allowDownload) {
                                        "Tap Save File below to export an authorized copy."
                                    } else {
                                        "This file is View-Only. Inline preview isn't available for .$ext on Android without downloading; ask the uploader or an Admin to allow download if needed."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarmGrey
                                )
                            }
                        }
                    }
                }

                if (canManagePolicy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Allow group download", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = message.allowDownload,
                            onCheckedChange = onToggleAllowDownload
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showAudit = !showAudit }) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (showAudit) "Hide Audit (${auditTrail.size})" else "Audit (${auditTrail.size})")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canManagePolicy) {
                            OutlinedButton(onClick = onDeleteFile) {
                                Text("Delete", color = MutedRed)
                            }
                        }
                        if (message.allowDownload && file != null) {
                            Button(onClick = onRequestDownloadSave) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save File")
                            }
                        }
                    }
                }

                if (showAudit) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 120.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (auditTrail.isEmpty()) {
                            Text("No access events recorded yet.", style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                        } else {
                            auditTrail.forEach { entry ->
                                Text(
                                    text = "${entry.actorName} • ${entry.action} • ${formatTimestampShort(entry.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarmGrey
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlinePdfPreview(pdfFile: File) {
    var pageIndex by remember(pdfFile.absolutePath) { mutableIntStateOf(0) }
    var pageCount by remember(pdfFile.absolutePath) { mutableIntStateOf(0) }
    var renderedBitmap by remember(pdfFile.absolutePath) { mutableStateOf<Bitmap?>(null) }

    val rendererHolder = remember(pdfFile.absolutePath) {
        runCatching {
            val fd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            fd to PdfRenderer(fd)
        }.getOrNull()
    }

    DisposableEffect(pdfFile.absolutePath) {
        if (rendererHolder != null) {
            val r = rendererHolder.second
            pageCount = r.pageCount
            if (r.pageCount > 0) {
                val page = r.openPage(pageIndex.coerceIn(0, r.pageCount - 1))
                val bmp = Bitmap.createBitmap(
                    page.width.coerceAtLeast(1) * 2,
                    page.height.coerceAtLeast(1) * 2,
                    Bitmap.Config.ARGB_8888
                )
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()
                renderedBitmap = bmp
            }
        }
        onDispose {
            runCatching { rendererHolder?.second?.close() }
            runCatching { rendererHolder?.first?.close() }
        }
    }

    fun renderPage(targetIdx: Int) {
        val r = rendererHolder?.second ?: return
        if (r.pageCount <= 0) return
        val clamped = targetIdx.coerceIn(0, r.pageCount - 1)
        pageIndex = clamped
        runCatching {
            val page = r.openPage(clamped)
            val bmp = Bitmap.createBitmap(
                page.width.coerceAtLeast(1) * 2,
                page.height.coerceAtLeast(1) * 2,
                Bitmap.Config.ARGB_8888
            )
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            renderedBitmap = bmp
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        renderedBitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "PDF page ${pageIndex + 1} of $pageCount",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            )
        } ?: Text("Unable to render PDF pages.", style = MaterialTheme.typography.bodySmall)

        if (pageCount > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { renderPage(pageIndex - 1) },
                    enabled = pageIndex > 0
                ) { Text("Prev") }
                Text("Page ${pageIndex + 1} / $pageCount", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(
                    onClick = { renderPage(pageIndex + 1) },
                    enabled = pageIndex + 1 < pageCount
                ) { Text("Next") }
            }
        }
    }
}
