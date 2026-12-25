package com.example.ui.papers

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.ui.ActivePreviewState
import com.example.ui.auth.findActivity
import com.example.ui.components.ConfidentialityBadge
import com.example.ui.components.ContentProtectionPolicyBanner
import com.example.ui.theme.ChampagneGoldBorder
import com.example.ui.theme.ChampagneGoldDeep
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.IvorySurface
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedBorder
import com.example.ui.theme.MutedRedSoft
import com.example.ui.theme.SoftAmber
import com.example.ui.theme.SoftBeigeBorder
import com.example.ui.theme.WarmGrey
import com.example.ui.theme.WarmWhiteCard
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SecureDocumentPreviewScreen(
    previewState: ActivePreviewState,
    viewer: UserAccount,
    emergencyLockActive: Boolean,
    onClose: (elapsedSeconds: Long, expiredByTimer: Boolean) -> Unit,
    onPageChanged: (pageNumber: Int, totalPages: Int) -> Unit,
    onScreenshotDetected: () -> Unit,
    onAttemptForwardFromPreview: () -> Unit,
    onAttemptDownloadFromPreview: () -> Unit
) {
    val context = LocalContext.current
    var isFlagSecureApplied by remember { mutableStateOf(false) }
    var sessionElapsedSeconds by remember { mutableLongStateOf(0L) }
    var platformScreenshotReported by remember { mutableStateOf(false) }

    BackHandler {
        onClose(sessionElapsedSeconds, false)
    }

    // Apply FLAG_SECURE BEFORE rendering confidential content + register Android 14+ ScreenCaptureCallback
    DisposableEffect(previewState.session.id) {
        val activity = context.findActivity()
        val window = activity?.window
        window?.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        isFlagSecureApplied = true

        var screenCallback: Activity.ScreenCaptureCallback? = null
        if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val cb = Activity.ScreenCaptureCallback {
                platformScreenshotReported = true
                onScreenshotDetected()
            }
            screenCallback = cb
            runCatching {
                activity.registerScreenCaptureCallback(activity.mainExecutor, cb)
            }
        }

        onDispose {
            if (activity != null && screenCallback != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching {
                    activity.unregisterScreenCaptureCallback(screenCallback)
                }
            }
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            isFlagSecureApplied = false
        }
    }

    // Auto-revoke immediately if Super Admin activates Emergency Lock during viewing
    LaunchedEffect(emergencyLockActive) {
        if (emergencyLockActive && viewer.parsedRole != UserRole.SUPER_ADMIN) {
            onClose(sessionElapsedSeconds, true)
        }
    }

    var currentDateTime by remember {
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
    }
    var remainingSeconds by remember { mutableLongStateOf(15 * 60L) }

    LaunchedEffect(previewState.session.id) {
        while (remainingSeconds > 0L) {
            delay(1000L)
            remainingSeconds--
            sessionElapsedSeconds++
            currentDateTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        }
        onClose(sessionElapsedSeconds, true)
    }

    // Render attached PDF pages via native Android PdfRenderer into memory bitmaps (deleted immediately on dispose)
    var renderedPages by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var currentPageIndex by remember { mutableIntStateOf(0) }

    DisposableEffect(isFlagSecureApplied, previewState.content.paperId, previewState.content.pdfBase64) {
        val pdfB64 = previewState.content.pdfBase64
        var tempFile: File? = null
        if (isFlagSecureApplied && !pdfB64.isNullOrBlank()) {
            runCatching {
                val bytes = Base64.decode(pdfB64, Base64.NO_WRAP)
                tempFile = File.createTempFile("eg_preview_", ".pdf", context.cacheDir).apply {
                    writeBytes(bytes)
                }
                ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val pages = mutableListOf<ImageBitmap>()
                        val maxPages = renderer.pageCount.coerceAtMost(20)
                        for (i in 0 until maxPages) {
                            renderer.openPage(i).use { page ->
                                val bmp = Bitmap.createBitmap(
                                    (page.width * 2).coerceIn(600, 1400),
                                    (page.height * 2).coerceIn(800, 2000),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                pages.add(bmp.asImageBitmap())
                            }
                        }
                        renderedPages = pages
                        currentPageIndex = 0
                    }
                }
            }
        }
        onDispose {
            tempFile?.delete()
        }
    }

    val paper = previewState.paper
    val session = previewState.session
    val minutes = remainingSeconds / 60
    val seconds = remainingSeconds % 60
    val isStudent = viewer.parsedRole == UserRole.ELITE_STUDENT || viewer.parsedRole == UserRole.ACADEMIC_STUDENT
    val supportsScreenshotCallback = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    Scaffold(
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onClose(sessionElapsedSeconds, false) },
                        modifier = Modifier.testTag("preview_close_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Close preview",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = paper.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = MutedGreen, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "SHIELD TRACK • ${String.format(Locale.US, "%02d:%02d", minutes, seconds)} left",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGreen
                            )
                        }
                    }
                    ConfidentialityBadge(paper.parsedConfidentiality)
                    if (isStudent) {
                        IconButton(
                            onClick = onAttemptDownloadFromPreview,
                            modifier = Modifier.testTag("preview_blocked_download_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Download disabled", tint = SoftAmber)
                        }
                        IconButton(
                            onClick = onAttemptForwardFromPreview,
                            modifier = Modifier.testTag("preview_blocked_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Sharing disabled", tint = MutedRed)
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        if (!isFlagSecureApplied) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Applying FLAG_SECURE shield...",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGoldDeep
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Explicit Platform Screenshot & Capture Posture Banner
                    Surface(
                        color = if (platformScreenshotReported) MutedRedSoft else IvorySurface,
                        border = BorderStroke(1.dp, if (platformScreenshotReported) MutedRedBorder else SoftBeigeBorder),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = if (platformScreenshotReported) MutedRed else ChampagneGoldDeep,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (platformScreenshotReported) {
                                        "SCREENSHOT DETECTED & BLOCKED • Incident Logged"
                                    } else {
                                        "FLAG_SECURE ACTIVE • Screenshot & Capture Protection Applied"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (platformScreenshotReported) MutedRed else DeepCharcoal
                                )
                            }
                            Text(
                                text = buildString {
                                    append("SCREENSHOT BLOCKED: Android FLAG_SECURE active throughout this session. ")
                                    append("SCREEN RECORDING RESTRICTION: Protected screen excluded from supported capture/casting. ")
                                    append(
                                        if (supportsScreenshotCallback) {
                                            "SCREENSHOT DETECTION: Android 14+ ScreenCaptureCallback armed."
                                        } else {
                                            "SCREENSHOT DETECTION: UNKNOWN on OS < Android 14 (no counts invented)."
                                        }
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmGrey
                            )
                        }
                    }

                    // Rendered PDF Page Navigator (if Faculty attached a PDF)
                    if (renderedPages.isNotEmpty()) {
                        val safeIdx = currentPageIndex.coerceIn(0, renderedPages.lastIndex)
                        val img = renderedPages[safeIdx]
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, SoftBeigeBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Page ${safeIdx + 1} of ${renderedPages.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = DeepCharcoal,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (renderedPages.size > 1) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    val next = (safeIdx - 1).coerceAtLeast(0)
                                                    currentPageIndex = next
                                                    onPageChanged(next + 1, renderedPages.size)
                                                },
                                                enabled = safeIdx > 0
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                                    contentDescription = "Previous page",
                                                    tint = DeepCharcoal
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val next = (safeIdx + 1).coerceAtMost(renderedPages.lastIndex)
                                                    currentPageIndex = next
                                                    onPageChanged(next + 1, renderedPages.size)
                                                },
                                                enabled = safeIdx < renderedPages.lastIndex
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                    contentDescription = "Next page",
                                                    tint = DeepCharcoal
                                                )
                                            }
                                        }
                                    }
                                }
                                Image(
                                    bitmap = img,
                                    contentDescription = "Protected question paper page ${safeIdx + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(img.width.toFloat() / img.height.toFloat())
                                )
                            }
                        }
                    }

                    // Protected Structured Exam Paper Card (non-selectable, non-exportable)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = WarmWhiteCard),
                        border = BorderStroke(1.dp, SoftBeigeBorder),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "${paper.subjectCode} — ${paper.subjectName} • Paper ID: ${paper.id}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ChampagneGoldDeep
                            )
                            Text(
                                text = paper.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = DeepCharcoal
                            )
                            Text(
                                text = "${paper.department} • ${paper.academicYear} • ${paper.semester} • ${paper.examType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarmGrey
                            )
                            Surface(
                                color = IvorySurface,
                                border = BorderStroke(1.dp, SoftBeigeBorder),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = previewState.content.structuredText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = DeepCharcoal,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }

                    ContentProtectionPolicyBanner(compact = true)
                    Spacer(modifier = Modifier.height(52.dp))
                }

                // Dynamic Personalized Forensic Watermark Overlay (includes Paper ID + ELITE GUARD branding)
                DynamicWatermarkOverlay(
                    viewerName = viewer.displayName,
                    registerNumber = viewer.registerNumber,
                    paperId = paper.id,
                    sessionId = session.id,
                    dateTime = currentDateTime,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun DynamicWatermarkOverlay(
    viewerName: String,
    registerNumber: String,
    paperId: String,
    sessionId: String,
    dateTime: String,
    modifier: Modifier = Modifier
) {
    val textMeasurer: TextMeasurer = rememberTextMeasurer()
    val watermarkText = remember(viewerName, registerNumber, paperId, sessionId, dateTime) {
        "ELITE GUARD • SHIELD TRACK\n$viewerName • $registerNumber\nPaper ID: $paperId • $sessionId\n$dateTime\nPROTECTED VIEW • NO SHARE OR EXPORT"
    }
    val textStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        color = DeepCharcoal.copy(alpha = 0.14f),
        lineHeight = 14.sp
    )

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val layoutResult = textMeasurer.measure(watermarkText, style = textStyle)
            val stepX = (layoutResult.size.width + 86).toFloat()
            val stepY = (layoutResult.size.height + 124).toFloat()

            var y = -100f
            while (y < size.height + 200f) {
                var x = -120f
                while (x < size.width + 200f) {
                    rotate(degrees = -24f, pivot = Offset(x, y)) {
                        drawText(
                            textLayoutResult = layoutResult,
                            topLeft = Offset(x, y)
                        )
                    }
                    x += stepX
                }
                y += stepY
            }
        }

        Surface(
            color = IvorySurface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, ChampagneGoldBorder),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
                .testTag("watermark_footer_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = ChampagneGoldDeep, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "ELITE GUARD • $registerNumber • Paper $paperId • $dateTime",
                    style = MaterialTheme.typography.labelSmall,
                    color = DeepCharcoal
                )
            }
        }
    }
}
