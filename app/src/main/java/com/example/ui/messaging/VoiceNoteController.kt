package com.example.ui.messaging

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MediaSecurityPolicy
import com.example.ui.theme.ChampagneGoldDeep
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedSoft
import com.example.ui.theme.WarmGrey
import com.example.ui.theme.WarmWhiteCard
import kotlinx.coroutines.delay
import java.io.File

enum class VoiceRecordingPhase {
    IDLE,
    RECORDING,
    PAUSED,
    PREVIEW
}

/**
 * Real Android `MediaRecorder` controller producing compact AAC-LC `.m4a` voice notes.
 * Supports Start, Pause, Resume, Stop (to preview), Cancel (deletes temp file), and read bytes for upload.
 */
class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null
    private var accumulatedMs: Long = 0L
    private var segmentStartedAtMs: Long = 0L

    var phase by mutableStateOf(VoiceRecordingPhase.IDLE)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    fun startRecording(): Boolean {
        cancelRecording()
        errorMessage = null
        return runCatching {
            val outDir = File(context.cacheDir, "eg_voice_drafts").apply { mkdirs() }
            val outFile = File(outDir, "voice_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(48_000)
                setAudioSamplingRate(32_000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            activeFile = outFile
            accumulatedMs = 0L
            segmentStartedAtMs = System.currentTimeMillis()
            durationMs = 0L
            phase = VoiceRecordingPhase.RECORDING
            true
        }.getOrElse { err ->
            errorMessage = err.message ?: "Unable to start microphone recording."
            releaseRecorderOnly()
            phase = VoiceRecordingPhase.IDLE
            false
        }
    }

    fun pauseRecording() {
        if (phase != VoiceRecordingPhase.RECORDING) return
        runCatching {
            recorder?.pause()
            accumulatedMs += (System.currentTimeMillis() - segmentStartedAtMs).coerceAtLeast(0L)
            durationMs = accumulatedMs
            phase = VoiceRecordingPhase.PAUSED
        }.onFailure {
            errorMessage = "Pause is not supported on this device."
        }
    }

    fun resumeRecording() {
        if (phase != VoiceRecordingPhase.PAUSED) return
        runCatching {
            recorder?.resume()
            segmentStartedAtMs = System.currentTimeMillis()
            phase = VoiceRecordingPhase.RECORDING
        }.onFailure {
            errorMessage = "Unable to resume recording."
        }
    }

    fun stopForPreview(): File? {
        if (phase != VoiceRecordingPhase.RECORDING && phase != VoiceRecordingPhase.PAUSED) return activeFile
        if (phase == VoiceRecordingPhase.RECORDING) {
            accumulatedMs += (System.currentTimeMillis() - segmentStartedAtMs).coerceAtLeast(0L)
        }
        durationMs = accumulatedMs.coerceAtLeast(500L)
        runCatching { recorder?.stop() }
        releaseRecorderOnly()
        val file = activeFile
        if (file == null || !file.exists() || file.length() <= 0L) {
            errorMessage = "Recording was empty or too short."
            phase = VoiceRecordingPhase.IDLE
            return null
        }
        phase = VoiceRecordingPhase.PREVIEW
        return file
    }

    fun consumeRecordedPayload(): Pair<File, Long>? {
        val file = if (phase == VoiceRecordingPhase.PREVIEW) activeFile else stopForPreview()
        val dur = durationMs
        return if (file != null && file.exists() && file.length() > 0L) file to dur else null
    }

    fun getCurrentPreviewFile(): File? = activeFile?.takeIf { it.exists() && it.length() > 0L }

    fun tickElapsed() {
        if (phase == VoiceRecordingPhase.RECORDING) {
            durationMs = accumulatedMs + (System.currentTimeMillis() - segmentStartedAtMs).coerceAtLeast(0L)
        }
    }

    fun cancelRecording() {
        releaseRecorderOnly()
        activeFile?.let { runCatching { it.delete() } }
        activeFile = null
        accumulatedMs = 0L
        durationMs = 0L
        phase = VoiceRecordingPhase.IDLE
        errorMessage = null
    }

    fun finishAfterSend() {
        releaseRecorderOnly()
        activeFile?.let { runCatching { it.delete() } }
        activeFile = null
        accumulatedMs = 0L
        durationMs = 0L
        phase = VoiceRecordingPhase.IDLE
        errorMessage = null
    }

    private fun releaseRecorderOnly() {
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
    }

    fun release() {
        cancelRecording()
    }
}

/**
 * Shared single-active-track `MediaPlayer` manager so voice messages never overlap each other.
 */
class VoicePlaybackManager {
    private var player: MediaPlayer? = null

    var activeTrackId by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    fun togglePlay(trackId: String, file: File) {
        errorMessage = null
        if (activeTrackId == trackId && player != null) {
            if (isPlaying) {
                runCatching { player?.pause() }
                isPlaying = false
            } else {
                runCatching { player?.start() }
                isPlaying = true
            }
            return
        }
        stop()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    this@VoicePlaybackManager.isPlaying = false
                    this@VoicePlaybackManager.positionMs = 0L
                    runCatching { seekTo(0) }
                }
                start()
            }
            player = mp
            activeTrackId = trackId
            durationMs = mp.duration.toLong().coerceAtLeast(1L)
            positionMs = 0L
            isPlaying = true
        }.onFailure { err ->
            errorMessage = err.message ?: "Unable to play voice message."
            stop()
        }
    }

    fun seekTo(trackId: String, targetMs: Long) {
        if (activeTrackId != trackId) return
        val mp = player ?: return
        val clamped = targetMs.coerceIn(0L, durationMs).toInt()
        runCatching { mp.seekTo(clamped) }
        positionMs = clamped.toLong()
    }

    fun updateProgress() {
        val mp = player ?: return
        if (isPlaying) {
            positionMs = runCatching { mp.currentPosition.toLong() }.getOrDefault(positionMs)
        }
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        activeTrackId = null
        isPlaying = false
        positionMs = 0L
        durationMs = 0L
    }
}

@Composable
fun VoiceRecordingBar(
    recorder: VoiceNoteRecorder,
    playbackManager: VoicePlaybackManager,
    onSendRecording: (File, Long) -> Unit,
    onCancel: () -> Unit
) {
    LaunchedEffect(recorder.phase) {
        while (recorder.phase == VoiceRecordingPhase.RECORDING) {
            recorder.tickElapsed()
            delay(200L)
        }
    }
    LaunchedEffect(playbackManager.isPlaying, playbackManager.activeTrackId) {
        while (playbackManager.isPlaying && playbackManager.activeTrackId == "DRAFT_PREVIEW") {
            playbackManager.updateProgress()
            delay(150L)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (playbackManager.activeTrackId == "DRAFT_PREVIEW") playbackManager.stop()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (recorder.phase == VoiceRecordingPhase.RECORDING) MutedRed.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primary),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag("voice_recording_bar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (recorder.phase == VoiceRecordingPhase.PREVIEW) {
                    val previewFile = recorder.getCurrentPreviewFile()
                    val playingPreview = playbackManager.activeTrackId == "DRAFT_PREVIEW" && playbackManager.isPlaying
                    IconButton(
                        onClick = {
                            if (previewFile != null) playbackManager.togglePlay("DRAFT_PREVIEW", previewFile)
                        },
                        modifier = Modifier.testTag("voice_preview_play_button")
                    ) {
                        Icon(
                            imageVector = if (playingPreview) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playingPreview) "Pause preview" else "Play preview",
                            tint = ChampagneGoldDeep
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (recorder.phase == VoiceRecordingPhase.RECORDING) MutedRed else ChampagneGoldDeep)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    val statusLabel = when (recorder.phase) {
                        VoiceRecordingPhase.RECORDING -> "Recording voice note..."
                        VoiceRecordingPhase.PAUSED -> "Recording paused"
                        VoiceRecordingPhase.PREVIEW -> "Listen before sending"
                        VoiceRecordingPhase.IDLE -> ""
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (recorder.phase == VoiceRecordingPhase.RECORDING) MutedRed else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${MediaSecurityPolicy.formatDuration(recorder.durationMs)} • AAC encrypted",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmGrey
                    )
                }

                if (recorder.phase == VoiceRecordingPhase.RECORDING) {
                    IconButton(
                        onClick = { recorder.pauseRecording() },
                        modifier = Modifier.testTag("voice_pause_button")
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause recording", tint = ChampagneGoldDeep)
                    }
                    IconButton(
                        onClick = { recorder.stopForPreview() },
                        modifier = Modifier.testTag("voice_stop_preview_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop to preview", tint = MaterialTheme.colorScheme.onSurface)
                    }
                } else if (recorder.phase == VoiceRecordingPhase.PAUSED) {
                    IconButton(
                        onClick = { recorder.resumeRecording() },
                        modifier = Modifier.testTag("voice_resume_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Resume recording", tint = MutedRed)
                    }
                    IconButton(
                        onClick = { recorder.stopForPreview() },
                        modifier = Modifier.testTag("voice_stop_preview_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop to preview", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }

                IconButton(
                    onClick = {
                        if (playbackManager.activeTrackId == "DRAFT_PREVIEW") playbackManager.stop()
                        onCancel()
                    },
                    modifier = Modifier.testTag("voice_cancel_button")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Cancel recording", tint = MutedRed)
                }

                IconButton(
                    onClick = {
                        if (playbackManager.activeTrackId == "DRAFT_PREVIEW") playbackManager.stop()
                        val payload = recorder.consumeRecordedPayload()
                        if (payload != null) {
                            onSendRecording(payload.first, payload.second)
                        }
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ChampagneGoldDeep)
                        .testTag("voice_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send voice note", tint = WarmWhiteCard)
                }
            }

            if (recorder.phase == VoiceRecordingPhase.PREVIEW && playbackManager.activeTrackId == "DRAFT_PREVIEW") {
                val maxDur = playbackManager.durationMs.coerceAtLeast(1L).toFloat()
                LinearProgressIndicator(
                    progress = { (playbackManager.positionMs.toFloat() / maxDur).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = ChampagneGoldDeep
                )
            }
            recorder.errorMessage?.let { err ->
                Text(text = err, style = MaterialTheme.typography.labelSmall, color = MutedRed)
            }
        }
    }
}

@Composable
fun VoiceMessageBubbleContent(
    trackId: String,
    senderName: String,
    durationMs: Long,
    isMine: Boolean,
    isLoading: Boolean,
    playbackManager: VoicePlaybackManager,
    onRequestPlay: () -> Unit
) {
    val isActive = playbackManager.activeTrackId == trackId
    val isPlaying = isActive && playbackManager.isPlaying
    val currentPos = if (isActive) playbackManager.positionMs else 0L
    val totalDur = (if (isActive && playbackManager.durationMs > 0L) playbackManager.durationMs else durationMs).coerceAtLeast(1000L)

    LaunchedEffect(isPlaying, trackId) {
        while (playbackManager.isPlaying && playbackManager.activeTrackId == trackId) {
            playbackManager.updateProgress()
            delay(150L)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = onRequestPlay,
                enabled = !isLoading,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isMine) ChampagneGoldDeep else MutedGreen.copy(alpha = 0.16f))
                    .testTag("voice_bubble_play_$trackId")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = if (isMine) WarmWhiteCard else ChampagneGoldDeep,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause voice note from $senderName" else "Play voice note from $senderName",
                        tint = if (isMine) WarmWhiteCard else ChampagneGoldDeep
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    value = currentPos.toFloat().coerceIn(0f, totalDur.toFloat()),
                    onValueChange = { if (isActive) playbackManager.seekTo(trackId, it.toLong()) },
                    valueRange = 0f..totalDur.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = ChampagneGoldDeep,
                        activeTrackColor = ChampagneGoldDeep,
                        inactiveTrackColor = WarmGrey.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.height(24.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isActive) {
                            "${MediaSecurityPolicy.formatDuration(currentPos)} / ${MediaSecurityPolicy.formatDuration(totalDur)}"
                        } else {
                            MediaSecurityPolicy.formatDuration(durationMs.coerceAtLeast(1000L))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmGrey
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MutedGreen, modifier = Modifier.size(11.dp))
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = ChampagneGoldDeep, modifier = Modifier.size(13.dp))
                        Text("No forward", style = MaterialTheme.typography.labelSmall, color = DeepCharcoal.copy(alpha = 0.65f))
                    }
                }
            }
        }
    }
}
