// ELITE GUARD — Authenticated Chunked Media Sharing & Voice Note Controller (Web)
// Matches Android ChatMediaModels.kt + ChatMediaRepository.kt + firestore.rules 1:1.

import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where
} from "https://www.gstatic.com/firebasejs/11.0.1/firebase-firestore.js";
import { createId, escapeHtml } from "./firebase-loader.js";

export const MAX_INLINE_FILE_BYTES = 4 * 1024 * 1024;
export const CHUNK_RAW_BYTES = 450_000;
export const MAX_CHUNKS = 10;

export const ALLOWED_EXTENSIONS = new Set([
  "jpg", "jpeg", "png", "webp", "gif",
  "pdf", "doc", "docx", "xls", "xlsx", "csv", "ppt", "pptx", "txt", "json",
  "mp3", "m4a", "aac", "wav", "ogg", "webm", "opus",
  "mp4", "mov",
  "zip", "rar", "7z"
]);

export const BLOCKED_EXECUTABLE_EXTENSIONS = new Set([
  "apk", "exe", "msi", "bat", "cmd", "sh", "ps1", "js", "mjs",
  "html", "htm", "svg", "dex", "jar", "so", "dll", "scr", "vbs"
]);

const EXT_TO_MIME = {
  jpg: "image/jpeg",
  jpeg: "image/jpeg",
  png: "image/png",
  webp: "image/webp",
  gif: "image/gif",
  pdf: "application/pdf",
  doc: "application/msword",
  docx: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
  xls: "application/vnd.ms-excel",
  xlsx: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
  ppt: "application/vnd.ms-powerpoint",
  pptx: "application/vnd.openxmlformats-officedocument.presentationml.presentation",
  txt: "text/plain",
  csv: "text/csv",
  json: "application/json",
  zip: "application/zip",
  rar: "application/vnd.rar",
  "7z": "application/x-7z-compressed",
  mp3: "audio/mpeg",
  m4a: "audio/mp4",
  aac: "audio/aac",
  wav: "audio/wav",
  ogg: "audio/ogg",
  opus: "audio/ogg",
  mp4: "video/mp4",
  webm: "video/webm",
  mov: "video/quicktime"
};

export const ATTACHMENT_CATEGORIES = [
  { key: "PHOTO", label: "Photos", icon: "🖼️", accept: "image/jpeg,image/png,image/webp,image/gif" },
  { key: "DOCUMENT", label: "Documents", icon: "📄", accept: ".pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.txt,.csv" },
  { key: "PDF", label: "PDF", icon: "📕", accept: ".pdf,application/pdf" },
  { key: "WORD", label: "Word", icon: "📘", accept: ".doc,.docx,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document" },
  { key: "EXCEL", label: "Excel", icon: "📊", accept: ".xls,.xlsx,.csv,text/csv,application/vnd.ms-excel,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" },
  { key: "POWERPOINT", label: "PowerPoint", icon: "📽️", accept: ".ppt,.pptx,application/vnd.ms-powerpoint,application/vnd.openxmlformats-officedocument.presentationml.presentation" },
  { key: "AUDIO", label: "Audio", icon: "🎵", accept: ".mp3,.m4a,.aac,.wav,.ogg,.opus,.webm,audio/*" },
  { key: "VIDEO", label: "Video", icon: "🎬", accept: ".mp4,.webm,.mov,video/mp4,video/webm,video/quicktime" },
  { key: "OTHER", label: "Other Files", icon: "🗜️", accept: ".zip,.rar,.7z,.json,.txt,.csv" }
];

export function extractExtension(fileName) {
  const clean = String(fileName || "").trim().split(/[\\/]/).pop() || "";
  const idx = clean.lastIndexOf(".");
  return idx >= 0 ? clean.slice(idx + 1).toLowerCase() : "";
}

export function sanitizeFileName(rawName, fallbackExt = "bin") {
  const cleaned = String(rawName || "").trim().replace(/[\r\n\t/\\:*?"<>|]/g, "_").slice(0, 120);
  if (cleaned) return cleaned;
  return `attachment.${fallbackExt}`;
}

export function resolveMimeType(fileName, reportedMime) {
  if (reportedMime && reportedMime !== "application/octet-stream") {
    return String(reportedMime).trim().toLowerCase().split(";")[0];
  }
  return EXT_TO_MIME[extractExtension(fileName)] || "application/octet-stream";
}

export function classifyCategory(fileName, mimeType, isVoiceNote = false) {
  if (isVoiceNote) return "VOICE_NOTE";
  const ext = extractExtension(fileName);
  const mime = String(mimeType || "").toLowerCase();
  if (["jpg", "jpeg", "png", "webp", "gif"].includes(ext) || mime.startsWith("image/")) return "PHOTO";
  if (ext === "pdf" || mime === "application/pdf") return "PDF";
  if (["doc", "docx"].includes(ext) || mime.includes("word")) return "WORD";
  if (["xls", "xlsx", "csv"].includes(ext) || mime.includes("sheet") || mime.includes("excel")) return "EXCEL";
  if (["ppt", "pptx"].includes(ext) || mime.includes("presentation") || mime.includes("powerpoint")) return "POWERPOINT";
  if (["mp3", "m4a", "aac", "wav", "ogg", "opus"].includes(ext) || mime.startsWith("audio/")) return "AUDIO";
  if (["mp4", "webm", "mov"].includes(ext) || mime.startsWith("video/")) return "VIDEO";
  if (["txt", "csv", "json"].includes(ext) || mime.startsWith("text/")) return "DOCUMENT";
  return "OTHER";
}

export function validateWebFile(fileName, sizeBytes, isVoiceNote = false) {
  if (!sizeBytes || sizeBytes <= 0) {
    throw new Error("Selected file is empty.");
  }
  if (sizeBytes > MAX_INLINE_FILE_BYTES) {
    throw new Error(
      `File is ${formatFileSize(sizeBytes)}. Current secure Firestore storage supports up to 4 MB per file. Enable Firebase Storage in Firebase Console for larger files.`
    );
  }
  const ext = extractExtension(fileName);
  if (BLOCKED_EXECUTABLE_EXTENSIONS.has(ext)) {
    throw new Error(`.${ext} files are blocked for security reasons.`);
  }
  if (!isVoiceNote && !ALLOWED_EXTENSIONS.has(ext)) {
    throw new Error(`File type '.${ext}' is not in the ELITE GUARD safe allowlist.`);
  }
  return ext || (isVoiceNote ? "webm" : "bin");
}

export function formatFileSize(bytes) {
  const safe = Math.max(0, Number(bytes) || 0);
  if (safe < 1024) return `${safe} B`;
  if (safe < 1024 * 1024) return `${(safe / 1024).toFixed(1)} KB`;
  return `${(safe / (1024 * 1024)).toFixed(2)} MB`;
}

export function formatDuration(ms) {
  const totalSec = Math.max(0, Math.floor((Number(ms) || 0) / 1000));
  const mins = Math.floor(totalSec / 60);
  const secs = totalSec % 60;
  return `${mins}:${String(secs).padStart(2, "0")}`;
}

export function categoryIcon(cat) {
  switch (cat) {
    case "PHOTO": return "🖼️";
    case "PDF": return "📕";
    case "WORD": return "📘";
    case "EXCEL": return "📊";
    case "POWERPOINT": return "📽️";
    case "DOCUMENT": return "📄";
    case "AUDIO": return "🎵";
    case "VOICE_NOTE": return "🎤";
    case "VIDEO": return "🎬";
    default: return "🗜️";
  }
}

function uint8ToBase64(bytes) {
  let binary = "";
  const step = 0x8000;
  for (let i = 0; i < bytes.length; i += step) {
    binary += String.fromCharCode(...bytes.subarray(i, i + step));
  }
  return btoa(binary);
}

function base64ToUint8(b64) {
  const binary = atob(b64);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    out[i] = binary.charCodeAt(i);
  }
  return out;
}

export async function recordMediaAudit(db, convId, mediaId, actor, action, fileName) {
  try {
    await setDoc(doc(db, "conversations", convId, "media_audit", createId("aud")), {
      conversationId: convId,
      mediaId,
      actorUid: actor.uid,
      actorName: (actor.displayName || "Member").slice(0, 80),
      action,
      fileName: String(fileName || "").slice(0, 160),
      createdAt: serverTimestamp()
    });
  } catch (_) {}
}

export async function uploadWebChatMedia({
  db,
  conversation,
  currentUser,
  currentProfile,
  fileName,
  mimeType,
  bytes,
  allowDownload = false,
  isVoiceNote = false,
  audioDurationMs = 0,
  onProgress = () => {}
}) {
  const fallbackExt = isVoiceNote ? (String(mimeType).includes("mp4") ? "m4a" : "webm") : "bin";
  const safeName = sanitizeFileName(fileName, fallbackExt);
  const ext = validateWebFile(safeName, bytes.byteLength, isVoiceNote);
  const resolvedMime = resolveMimeType(safeName, mimeType);
  const category = classifyCategory(safeName, resolvedMime, isVoiceNote);
  const messageType = isVoiceNote ? "VOICE_NOTE" : (category === "PHOTO" ? "IMAGE_ATTACHMENT" : "DOC_ATTACHMENT");

  const totalChunks = Math.max(1, Math.ceil(bytes.byteLength / CHUNK_RAW_BYTES));
  if (totalChunks > MAX_CHUNKS) {
    throw new Error("File exceeds the 4 MB secure inline chunk limit.");
  }

  const mediaId = createId("med");
  const msgId = createId("msg");
  const mediaRef = doc(db, "conversations", conversation.id, "media", mediaId);
  const participants = Array.isArray(conversation.participantUids) && conversation.participantUids.length > 0
    ? conversation.participantUids
    : [currentUser.uid];
  const senderName = (currentProfile?.displayName || currentUser.displayName || "Member").slice(0, 80);

  await setDoc(mediaRef, {
    conversationId: conversation.id,
    messageId: msgId,
    uploaderId: currentUser.uid,
    uploaderName: senderName,
    participantUids: participants,
    fileName: safeName,
    mimeType: resolvedMime,
    fileExtension: ext,
    fileCategory: category,
    fileSizeBytes: bytes.byteLength,
    chunkCount: totalChunks,
    audioDurationMs: Math.max(0, Math.min(1_800_000, Math.round(audioDurationMs))),
    allowDownload: Boolean(allowDownload),
    forwardingRestricted: true,
    deleted: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  onProgress(0.08);

  for (let i = 0; i < totalChunks; i++) {
    const start = i * CHUNK_RAW_BYTES;
    const end = Math.min(start + CHUNK_RAW_BYTES, bytes.byteLength);
    const slice = bytes.subarray(start, end);
    const b64 = uint8ToBase64(slice);
    await setDoc(doc(db, "conversations", conversation.id, "media", mediaId, "chunks", String(i)), {
      index: i,
      uploaderId: currentUser.uid,
      data: b64,
      createdAt: serverTimestamp()
    });
    onProgress(0.08 + ((i + 1) / totalChunks) * 0.8);
  }

  const label = isVoiceNote
    ? `Voice Note (${formatDuration(audioDurationMs)})`
    : safeName;

  await setDoc(doc(db, "conversations", conversation.id, "messages", msgId), {
    conversationId: conversation.id,
    senderId: currentUser.uid,
    senderName,
    senderRole: currentProfile?.role || "ACADEMIC_STUDENT",
    participantUids: participants,
    messageType,
    ciphertext: label,
    iv: "",
    wrappedKeys: {},
    reactions: {},
    edited: false,
    deleted: false,
    deliveryStatus: "SENT",
    readByUids: [currentUser.uid],
    mediaId,
    fileName: safeName,
    mimeType: resolvedMime,
    fileExtension: ext,
    fileCategory: category,
    fileSizeBytes: bytes.byteLength,
    audioDurationMs: Math.max(0, Math.min(1_800_000, Math.round(audioDurationMs))),
    allowDownload: Boolean(allowDownload),
    forwardingRestricted: true,
    chunkCount: totalChunks,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  const previewText = isVoiceNote
    ? `Voice Note (${formatDuration(audioDurationMs)})`
    : `${category === "PHOTO" ? "Photo" : category}: ${safeName}`;
  await updateDoc(doc(db, "conversations", conversation.id), {
    lastMessagePreview: previewText.slice(0, 180),
    lastMessageSenderId: currentUser.uid,
    updatedAt: serverTimestamp()
  }).catch(() => {});

  await recordMediaAudit(
    db,
    conversation.id,
    mediaId,
    { uid: currentUser.uid, displayName: senderName },
    "UPLOADED",
    safeName
  );
  onProgress(1);
  return mediaId;
}

export async function fetchWebMediaBlob({ db, convId, message, actor, auditAction = "VIEWED" }) {
  if (!message?.mediaId) throw new Error("No attachment reference found.");
  const mediaRef = doc(db, "conversations", convId, "media", message.mediaId);
  const metaSnap = await getDoc(mediaRef);
  if (!metaSnap.exists()) throw new Error("This shared file is no longer available.");
  const meta = metaSnap.data();
  if (meta.deleted === true) throw new Error("This file was removed by the uploader or an admin.");

  const chunksSnap = await getDocs(collection(db, "conversations", convId, "media", message.mediaId, "chunks"));
  const docs = chunksSnap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => (a.index ?? Number(a.id) ?? 0) - (b.index ?? Number(b.id) ?? 0));
  if (docs.length === 0) throw new Error("File payload is unavailable.");

  const arrays = docs.map((d) => base64ToUint8(d.data || ""));
  const totalLen = arrays.reduce((sum, a) => sum + a.byteLength, 0);
  const merged = new Uint8Array(totalLen);
  let offset = 0;
  for (const arr of arrays) {
    merged.set(arr, offset);
    offset += arr.byteLength;
  }
  await recordMediaAudit(db, convId, message.mediaId, actor, auditAction, meta.fileName || message.fileName);
  return {
    blob: new Blob([merged], { type: meta.mimeType || message.mimeType || "application/octet-stream" }),
    bytes: merged,
    meta
  };
}

export async function toggleWebAllowDownload({ db, convId, message, actor, allowDownload }) {
  if (!message?.mediaId) throw new Error("No attachment reference found.");
  await updateDoc(doc(db, "conversations", convId, "media", message.mediaId), {
    allowDownload: Boolean(allowDownload),
    updatedAt: serverTimestamp()
  });
  await updateDoc(doc(db, "conversations", convId, "messages", message.id), {
    allowDownload: Boolean(allowDownload),
    updatedAt: serverTimestamp()
  });
  await recordMediaAudit(db, convId, message.mediaId, actor, "POLICY_UPDATED", message.fileName || "");
}

export async function deleteWebSharedMedia({ db, convId, message, actor }) {
  if (message?.mediaId) {
    const mediaRef = doc(db, "conversations", convId, "media", message.mediaId);
    const chunksSnap = await getDocs(collection(db, "conversations", convId, "media", message.mediaId, "chunks")).catch(() => null);
    if (chunksSnap) {
      for (const ch of chunksSnap.docs) {
        await deleteDoc(ch.ref).catch(() => {});
      }
    }
    await updateDoc(mediaRef, {
      deleted: true,
      updatedAt: serverTimestamp()
    }).catch(() => {});
    await recordMediaAudit(db, convId, message.mediaId, actor, "DELETED", message.fileName || "");
  }
  await updateDoc(doc(db, "conversations", convId, "messages", message.id), {
    ciphertext: "Message deleted",
    deleted: true,
    updatedAt: serverTimestamp()
  });
}

export async function fetchWebMediaAudit(db, convId, mediaId) {
  try {
    const snap = await getDocs(
      query(collection(db, "conversations", convId, "media_audit"), where("mediaId", "==", mediaId))
    );
    return snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
  } catch (_) {
    return [];
  }
}

// --- Voice Note Recorder (MediaRecorder: WebM/Opus preferred, fallback MP4/Ogg) ---
export class WebVoiceRecorder {
  constructor(onStateChange = () => {}) {
    this.onStateChange = onStateChange;
    this.mediaRecorder = null;
    this.stream = null;
    this.chunks = [];
    this.phase = "IDLE"; // IDLE | RECORDING | PAUSED | PREVIEW
    this.accumulatedMs = 0;
    this.segmentStart = 0;
    this.durationMs = 0;
    this.timer = null;
    this.previewBlob = null;
    this.previewUrl = null;
    this.mimeType = "audio/webm";
    this.error = "";
  }

  emit() {
    this.onStateChange({
      phase: this.phase,
      durationMs: this.durationMs,
      previewUrl: this.previewUrl,
      previewBlob: this.previewBlob,
      mimeType: this.mimeType,
      error: this.error
    });
  }

  pickMimeType() {
    const candidates = [
      "audio/webm;codecs=opus",
      "audio/webm",
      "audio/mp4",
      "audio/ogg;codecs=opus"
    ];
    if (typeof MediaRecorder === "undefined" || !MediaRecorder.isTypeSupported) return "";
    return candidates.find((m) => MediaRecorder.isTypeSupported(m)) || "";
  }

  async start() {
    this.cancel();
    this.error = "";
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
      this.error = "This browser does not support voice recording.";
      this.emit();
      return false;
    }
    try {
      this.stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const chosen = this.pickMimeType();
      this.mimeType = chosen ? chosen.split(";")[0] : "audio/webm";
      this.mediaRecorder = chosen
        ? new MediaRecorder(this.stream, { mimeType: chosen, audioBitsPerSecond: 48_000 })
        : new MediaRecorder(this.stream);
      this.chunks = [];
      this.mediaRecorder.ondataavailable = (ev) => {
        if (ev.data && ev.data.size > 0) this.chunks.push(ev.data);
      };
      this.mediaRecorder.start(250);
      this.accumulatedMs = 0;
      this.segmentStart = Date.now();
      this.durationMs = 0;
      this.phase = "RECORDING";
      this.timer = setInterval(() => {
        if (this.phase === "RECORDING") {
          this.durationMs = this.accumulatedMs + Math.max(0, Date.now() - this.segmentStart);
          this.emit();
        }
      }, 200);
      this.emit();
      return true;
    } catch (err) {
      this.error = err?.name === "NotAllowedError"
        ? "Microphone access was denied. Enable microphone permission in your browser settings."
        : (err?.message || "Unable to access microphone.");
      this.stopStream();
      this.phase = "IDLE";
      this.emit();
      return false;
    }
  }

  pause() {
    if (this.phase !== "RECORDING" || !this.mediaRecorder) return;
    try {
      this.mediaRecorder.pause();
      this.accumulatedMs += Math.max(0, Date.now() - this.segmentStart);
      this.durationMs = this.accumulatedMs;
      this.phase = "PAUSED";
      this.emit();
    } catch (_) {}
  }

  resume() {
    if (this.phase !== "PAUSED" || !this.mediaRecorder) return;
    try {
      this.mediaRecorder.resume();
      this.segmentStart = Date.now();
      this.phase = "RECORDING";
      this.emit();
    } catch (_) {}
  }

  stopForPreview() {
    return new Promise((resolve) => {
      if (!this.mediaRecorder || (this.phase !== "RECORDING" && this.phase !== "PAUSED")) {
        return resolve(null);
      }
      if (this.phase === "RECORDING") {
        this.accumulatedMs += Math.max(0, Date.now() - this.segmentStart);
      }
      this.durationMs = Math.max(500, this.accumulatedMs);
      clearInterval(this.timer);
      this.timer = null;

      this.mediaRecorder.onstop = () => {
        this.stopStream();
        const blob = new Blob(this.chunks, { type: this.mimeType || "audio/webm" });
        if (blob.size <= 0) {
          this.error = "Recording was empty.";
          this.phase = "IDLE";
          this.emit();
          return resolve(null);
        }
        if (this.previewUrl) URL.revokeObjectURL(this.previewUrl);
        this.previewBlob = blob;
        this.previewUrl = URL.createObjectURL(blob);
        this.phase = "PREVIEW";
        this.emit();
        resolve({ blob, durationMs: this.durationMs, mimeType: this.mimeType });
      };
      try {
        this.mediaRecorder.stop();
      } catch (_) {
        this.stopStream();
        this.phase = "IDLE";
        this.emit();
        resolve(null);
      }
    });
  }

  async consumePayload() {
    if (this.phase === "PREVIEW" && this.previewBlob) {
      return { blob: this.previewBlob, durationMs: this.durationMs, mimeType: this.mimeType };
    }
    return this.stopForPreview();
  }

  stopStream() {
    if (this.stream) {
      this.stream.getTracks().forEach((t) => t.stop());
      this.stream = null;
    }
  }

  cancel() {
    clearInterval(this.timer);
    this.timer = null;
    if (this.mediaRecorder && this.mediaRecorder.state !== "inactive") {
      try { this.mediaRecorder.onstop = null; this.mediaRecorder.stop(); } catch (_) {}
    }
    this.mediaRecorder = null;
    this.stopStream();
    if (this.previewUrl) {
      URL.revokeObjectURL(this.previewUrl);
      this.previewUrl = null;
    }
    this.previewBlob = null;
    this.chunks = [];
    this.accumulatedMs = 0;
    this.durationMs = 0;
    this.phase = "IDLE";
    this.error = "";
    this.emit();
  }
}

// --- Single-Active-Track Voice Playback Manager (no overlapping audio) ---
export class WebVoicePlaybackManager {
  constructor() {
    this.audio = new Audio();
    this.activeTrackId = null;
    this.blobCache = new Map(); // trackId -> objectUrl
    this.onChange = () => {};

    this.audio.addEventListener("timeupdate", () => this.notify());
    this.audio.addEventListener("play", () => this.notify());
    this.audio.addEventListener("pause", () => this.notify());
    this.audio.addEventListener("ended", () => {
      this.audio.currentTime = 0;
      this.notify();
    });
  }

  notify() {
    this.onChange({
      activeTrackId: this.activeTrackId,
      isPlaying: !this.audio.paused,
      currentTimeMs: (this.audio.currentTime || 0) * 1000,
      durationMs: Number.isFinite(this.audio.duration) ? this.audio.duration * 1000 : 0
    });
  }

  async toggle(trackId, blobLoader) {
    if (this.activeTrackId === trackId) {
      if (this.audio.paused) {
        await this.audio.play();
      } else {
        this.audio.pause();
      }
      this.notify();
      return;
    }
    this.stop();
    let url = this.blobCache.get(trackId);
    if (!url) {
      const blob = await blobLoader();
      url = URL.createObjectURL(blob);
      this.blobCache.set(trackId, url);
    }
    this.activeTrackId = trackId;
    this.audio.src = url;
    await this.audio.play();
    this.notify();
  }

  seek(trackId, ratio) {
    if (this.activeTrackId !== trackId || !Number.isFinite(this.audio.duration)) return;
    this.audio.currentTime = Math.max(0, Math.min(1, ratio)) * this.audio.duration;
    this.notify();
  }

  stop() {
    this.audio.pause();
    this.audio.currentTime = 0;
    this.activeTrackId = null;
    this.notify();
  }
}

export function renderAttachmentBubbleHtml(m) {
  const cat = m.fileCategory || "OTHER";
  const ext = String(m.fileExtension || "file").toUpperCase();
  const badge = m.allowDownload
    ? `<span class="chip chip-live" style="font-size:0.65rem;padding:2px 7px;">No Forward • Download OK</span>`
    : `<span class="chip chip-amber" style="font-size:0.65rem;padding:2px 7px;">View-Only • No Forward</span>`;
  return `
    <div class="attach-card" data-open-media="${escapeHtml(m.id)}" role="button" tabindex="0">
      <div class="attach-card-top">
        <span class="attach-icon" aria-hidden="true">${categoryIcon(cat)}</span>
        <div style="min-width:0;flex:1;">
          <div class="attach-name">${escapeHtml(m.fileName || "Protected File")}</div>
          <div class="attach-meta">${escapeHtml(ext)} • ${escapeHtml(formatFileSize(m.fileSizeBytes))}</div>
        </div>
      </div>
      <div class="attach-card-bottom">
        ${badge}
        <span class="attach-open-link">Open</span>
      </div>
    </div>
  `;
}

export function renderVoiceBubbleHtml(m, activeTrackId, isPlaying, posMs, totalMs) {
  const trackId = m.mediaId || m.id;
  const active = activeTrackId === trackId;
  const dur = Math.max(1000, active && totalMs > 0 ? totalMs : (Number(m.audioDurationMs) || 1000));
  const pct = active ? Math.max(0, Math.min(100, (posMs / dur) * 100)) : 0;
  return `
    <div class="voice-bubble" data-voice-msg="${escapeHtml(m.id)}">
      <button type="button" class="voice-play-btn" data-voice-toggle="${escapeHtml(m.id)}" aria-label="${active && isPlaying ? "Pause voice note" : "Play voice note"}">
        ${active && isPlaying ? "❚❚" : "▶"}
      </button>
      <div class="voice-track-wrap">
        <input type="range" class="voice-seek" min="0" max="100" value="${Math.round(pct)}" data-voice-seek="${escapeHtml(trackId)}" aria-label="Voice message progress" />
        <div class="voice-track-meta">
          <span>${active ? `${formatDuration(posMs)} / ${formatDuration(dur)}` : formatDuration(dur)}</span>
          <span>🔒 No forward</span>
        </div>
      </div>
    </div>
  `;
}
