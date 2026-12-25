import { initializeApp } from "https://www.gstatic.com/firebasejs/11.0.1/firebase-app.js";
import {
  getAuth,
  getRedirectResult,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithPopup,
  signInWithRedirect,
  signOut
} from "https://www.gstatic.com/firebasejs/11.0.1/firebase-auth.js";
import {
  collection,
  doc,
  getDoc,
  getDocs,
  getFirestore,
  increment,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where
} from "https://www.gstatic.com/firebasejs/11.0.1/firebase-firestore.js";
import {
  PRIMARY_OWNER_EMAIL,
  STANDARD_DEPARTMENTS,
  createId,
  escapeHtml,
  isAuthorizedOwnerEmail,
  isPrimaryOwnerAccount,
  resolveFirebaseConfig,
  roleLabel
} from "./firebase-loader.js";
import {
  createWebGroup,
  createWebGroupInvitation,
  ensureDirectConversation,
  getEffectiveSharingMode,
  isGroupAdmin,
  markNotificationRead,
  populateDepartmentSelects,
  publishWebAppRelease,
  renderAlerts,
  renderAppDownloadCard,
  renderDirectory,
  renderGroupsAndAdminPortal,
  renderOwnerPortal,
  renderProfile,
  updateSafeProfile
} from "./portal.js";
import {
  ATTACHMENT_CATEGORIES,
  WebVoicePlaybackManager,
  WebVoiceRecorder,
  deleteWebSharedMedia,
  fetchWebMediaAudit,
  fetchWebMediaBlob,
  formatDuration,
  formatFileSize,
  renderAttachmentBubbleHtml,
  renderVoiceBubbleHtml,
  toggleWebAllowDownload,
  uploadWebChatMedia
} from "./chat-media.js";

// View registry matching Android AppTab architecture
const VIEW_META = {
  chats: { label: "Chats", icon: "💬", el: "viewChats" },
  groups: { label: "Groups", icon: "👥", el: "viewGroups" },
  contacts: { label: "Contacts", icon: "📇", el: "viewContacts" },
  vault: { label: "Vault", icon: "🔐", el: "viewVault" },
  shield: { label: "Shield", icon: "🛡️", el: "viewShield" },
  admin: { label: "Admin", icon: "⚙️", el: "viewAdminPortal" },
  owner: { label: "Owner", icon: "👑", el: "viewOwner" },
  alerts: { label: "Alerts", icon: "🔔", el: "viewAlerts" },
  profile: { label: "Profile", icon: "👤", el: "viewProfile" }
};

let db = null;
let auth = null;
let unsubs = [];
let sessionUnsubs = [];
let timerHandle = null;
let toastTimer = null;

const state = {
  currentUser: null,
  currentProfile: null,
  activeView: "chats",
  groups: [],
  groupsById: {},
  conversations: [],
  activeConv: null,
  directory: [],
  dirSearch: "",
  dirDeptFilter: "All",
  papers: [],
  notifications: [],
  allUsers: [],
  invitations: [],
  invitationUsages: [],
  latestRelease: null,
  systemSettings: { emergencyLockActive: false },
  lastCreatedInvite: null,
  activeSession: null,
  activePaper: null,
  pdfDoc: null,
  currentPageNum: 1,
  totalPages: 1,
  remainingSeconds: 900,
  elapsedSeconds: 0,
  activeMessages: [],
  previewMsg: null,
  previewBlob: null,
  voiceState: { activeTrackId: null, isPlaying: false, currentTimeMs: 0, durationMs: 0 }
};

const voicePlayback = new WebVoicePlaybackManager();
const voiceRecorder = new WebVoiceRecorder((recState) => {
  const bar = document.getElementById("voiceRecordingBar");
  const dot = document.getElementById("voiceRecDot");
  const statusEl = document.getElementById("voiceRecStatus");
  const durEl = document.getElementById("voiceRecDuration");
  const pauseBtn = document.getElementById("voicePauseResumeBtn");
  const stopBtn = document.getElementById("voiceStopPreviewBtn");
  const previewAudio = document.getElementById("voiceDraftPreviewAudio");
  if (!bar) return;

  if (recState.error) {
    showToast(recState.error);
  }
  const active = recState.phase !== "IDLE";
  bar.classList.toggle("hidden", !active);
  if (!active) {
    previewAudio?.classList.add("hidden");
    if (previewAudio) { previewAudio.pause(); previewAudio.removeAttribute("src"); }
    return;
  }
  dot?.classList.toggle("paused", recState.phase !== "RECORDING");
  statusEl.textContent = recState.phase === "RECORDING"
    ? "Recording voice note..."
    : recState.phase === "PAUSED"
      ? "Recording paused"
      : "Listen before sending";
  durEl.textContent = `${formatDuration(recState.durationMs)} • ${recState.mimeType.includes("mp4") ? "AAC" : "WebM/Opus"}`;
  if (pauseBtn) {
    pauseBtn.classList.toggle("hidden", recState.phase === "PREVIEW");
    pauseBtn.textContent = recState.phase === "PAUSED" ? "Resume" : "Pause";
  }
  if (stopBtn) stopBtn.classList.toggle("hidden", recState.phase === "PREVIEW");
  if (previewAudio) {
    if (recState.phase === "PREVIEW" && recState.previewUrl) {
      previewAudio.src = recState.previewUrl;
      previewAudio.classList.remove("hidden");
    } else {
      previewAudio.classList.add("hidden");
    }
  }
});

function showToast(msg) {
  const el = document.getElementById("toastBanner");
  if (!el) return;
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.add("hidden"), 3800);
}

function showRootScreen(screen) {
  document.getElementById("authView").classList.toggle("hidden", screen !== "auth");
  document.getElementById("onboardingView").classList.toggle("hidden", screen !== "onboarding");
  document.getElementById("gateView").classList.toggle("hidden", screen !== "gate");
  document.getElementById("appShell").classList.toggle("hidden", screen !== "app");
}

function clearStreams() {
  unsubs.forEach((u) => { try { u?.(); } catch (_) {} });
  unsubs = [];
}

function getAllowedTabs(profile) {
  const isOwner = isPrimaryOwnerAccount(profile);
  if (isOwner) return ["chats", "groups", "contacts", "vault", "shield", "owner", "alerts", "profile"];
  if (profile?.role === "FACULTY") return ["chats", "groups", "contacts", "admin", "vault", "shield", "alerts", "profile"];
  return ["chats", "groups", "contacts", "vault", "alerts", "profile"];
}

function renderNavigation() {
  const sideNav = document.getElementById("sideNav");
  const bottomNav = document.getElementById("bottomNav");
  const tabs = getAllowedTabs(state.currentProfile);
  const unread = state.notifications.filter((n) => !n.read).length;

  sideNav.innerHTML = tabs.map((key) => {
    const m = VIEW_META[key];
    const badge = key === "alerts" && unread > 0 ? `<span class="nav-badge">${unread > 99 ? "99+" : unread}</span>` : "";
    return `
      <button type="button" class="nav-item ${state.activeView === key ? "active" : ""}" data-view="${key}">
        <span class="nav-icon" aria-hidden="true">${m.icon}</span>
        <span class="nav-label">${m.label}</span>
        ${badge}
      </button>
    `;
  }).join("");

  // Mobile bottom nav keeps the 5 primary destinations (matching Android compactTabs)
  const mobileKeys = isPrimaryOwnerAccount(state.currentProfile)
    ? ["chats", "groups", "contacts", "vault", "owner"]
    : state.currentProfile?.role === "FACULTY"
      ? ["chats", "groups", "contacts", "admin", "vault"]
      : ["chats", "groups", "contacts", "vault", "alerts"];
  bottomNav.innerHTML = mobileKeys.map((key) => {
    const m = VIEW_META[key];
    const badge = key === "alerts" && unread > 0 ? `<span class="nav-badge" style="position:absolute;top:2px;right:8px;">${unread > 9 ? "9+" : unread}</span>` : "";
    return `
      <button type="button" class="bottom-nav-btn ${state.activeView === key ? "active" : ""}" data-view="${key}">
        <span class="nav-icon" aria-hidden="true">${m.icon}</span>
        <span>${m.label}</span>
        ${badge}
      </button>
    `;
  }).join("");

  document.querySelectorAll("[data-view]").forEach((btn) => {
    btn.addEventListener("click", () => switchView(btn.dataset.view));
  });
}

function switchView(viewKey) {
  if (!VIEW_META[viewKey]) return;
  state.activeView = viewKey;
  document.getElementById("activeViewTitle").textContent = VIEW_META[viewKey].label;
  Object.entries(VIEW_META).forEach(([k, m]) => {
    document.getElementById(m.el)?.classList.toggle("hidden", k !== viewKey);
  });
  renderNavigation();
}

// --- Browser Content Protection Guards ---
function installBrowserGuards() {
  document.addEventListener("contextmenu", (e) => {
    if (!state.activePaper) return;
    e.preventDefault();
    logBlockedAction("WEB_CONTEXT_MENU_BLOCKED", "Right-click blocked in web viewer", "SHARE_ATTEMPT");
  });
  document.addEventListener("dragstart", (e) => {
    if (state.activePaper) e.preventDefault();
  });
  document.addEventListener("copy", (e) => {
    if (!state.activePaper) return;
    e.preventDefault();
    logBlockedAction("WEB_COPY_BLOCKED", "Copy blocked in protected web viewer", "SHARE_ATTEMPT");
  });
  document.addEventListener("visibilitychange", () => {
    const stage = document.getElementById("protectedCanvasStage");
    if (stage && state.activePaper) {
      stage.classList.toggle("blurred", document.hidden);
    }
  });
  window.addEventListener("keydown", (e) => {
    if (!state.activePaper) return;
    const mod = e.ctrlKey || e.metaKey;
    const key = (e.key || "").toLowerCase();
    if (mod && (key === "s" || key === "p" || key === "u" || key === "c")) {
      e.preventDefault();
      const isPrintOrSave = key === "s" || key === "p";
      logBlockedAction(
        isPrintOrSave ? "WEB_EXPORT_PRINT_BLOCKED" : "WEB_COPY_INSPECT_BLOCKED",
        `Shortcut Ctrl/Cmd+${key.toUpperCase()} blocked`,
        isPrintOrSave ? "DOWNLOAD_ATTEMPT" : "SHARE_ATTEMPT"
      );
      showToast("Export, print, and copy are disabled in the protected viewer.");
    }
  }, true);
}

async function logBlockedAction(attemptedAction, reason, category) {
  if (!db || !state.currentUser || !state.currentProfile || !state.activePaper) return;
  try {
    const eventId = createId("evt");
    await setDoc(doc(db, "security_events", eventId), {
      studentId: state.currentUser.uid,
      studentName: state.currentProfile.displayName || "Member",
      registerNumber: state.currentProfile.registerNumber || "WEB",
      department: state.currentProfile.department || "Unknown",
      academicYear: state.currentProfile.academicYear || "Unknown",
      paperId: state.activePaper.id,
      paperTitle: state.activePaper.title,
      senderId: state.currentUser.uid,
      recipientId: "WEB_VIEWER",
      recipientName: "Protected Web Browser",
      sessionId: state.activeSession?.sessionId || "WEB_SESSION",
      deviceInfo: navigator.userAgent.slice(0, 120),
      attemptedAction,
      result: "BLOCKED",
      severity: "HIGH",
      classification: "BLOCKED_ATTEMPT",
      eventCategory: category,
      reasonForRejection: reason,
      responsibleFacultyId: state.activePaper.facultyId,
      createdAt: serverTimestamp()
    });
    const trackingId = `${state.activePaper.id}_${state.currentUser.uid}`.slice(0, 128);
    await updateDoc(doc(db, "recipient_tracking", trackingId), {
      [category === "DOWNLOAD_ATTEMPT" ? "blockedDownloadAttempts" : "blockedShareAttempts"]: increment(1),
      updatedAt: serverTimestamp()
    }).catch(() => {});
  } catch (_) {}
}

function renderWatermark() {
  if (!state.currentProfile || !state.activeSession || !state.activePaper) return;
  const nowStr = new Date().toISOString().replace("T", " ").slice(0, 19);
  const text = [
    "ELITE GUARD • SHIELD TRACK",
    `${escapeHtml(state.currentProfile.displayName)} (${escapeHtml(state.currentProfile.registerNumber)})`,
    `${escapeHtml(state.activePaper.id)} • ${escapeHtml(state.activeSession.sessionId)}`,
    `${nowStr} • NO EXPORT`
  ].join("<br/>");
  document.getElementById("watermarkOverlay").innerHTML = Array.from({ length: 12 })
    .map(() => `<div class="watermark-tile">${text}</div>`).join("");
}

async function renderPdfPage(num) {
  if (!state.pdfDoc) return;
  const safeNum = Math.max(1, Math.min(num, state.totalPages));
  state.currentPageNum = safeNum;
  const page = await state.pdfDoc.getPage(safeNum);
  const viewport = page.getViewport({ scale: 1.4 });
  const canvas = document.getElementById("pdfRenderCanvas");
  canvas.width = viewport.width;
  canvas.height = viewport.height;
  await page.render({ canvasContext: canvas.getContext("2d"), viewport }).promise;
  document.getElementById("pageIndicator").textContent = `Page ${safeNum} / ${state.totalPages}`;
}

async function endViewingSession(reason = "CLOSED") {
  clearInterval(timerHandle);
  timerHandle = null;
  sessionUnsubs.forEach((u) => { try { u?.(); } catch (_) {} });
  sessionUnsubs = [];
  const snap = state.activeSession;
  const paper = state.activePaper;
  const duration = state.elapsedSeconds;
  state.activeSession = null;
  state.activePaper = null;
  state.pdfDoc = null;

  document.getElementById("viewerShell").classList.add("hidden");
  document.getElementById("closePaperBtn").classList.add("hidden");
  const chip = document.getElementById("sessionTimerChip");
  chip.textContent = "Vault Idle";
  chip.className = "chip chip-idle";

  if (db && snap && paper && state.currentUser) {
    await updateDoc(doc(db, "viewing_sessions", snap.sessionId), {
      status: "EXPIRED",
      updatedAt: serverTimestamp()
    }).catch(() => {});
    if (duration > 0) {
      const trackingId = `${paper.id}_${state.currentUser.uid}`.slice(0, 128);
      await updateDoc(doc(db, "recipient_tracking", trackingId), {
        totalViewingDurationSeconds: increment(duration),
        updatedAt: serverTimestamp()
      }).catch(() => {});
    }
  }
}

async function openSelectedPaper() {
  const id = document.getElementById("paperSelect").value;
  const paper = state.papers.find((p) => p.id === id);
  if (!paper) return showToast("Select an authorized paper first.");
  if (state.systemSettings?.emergencyLockActive) return showToast("Emergency Security Lock is active.");

  const trackingRef = doc(db, "recipient_tracking", `${paper.id}_${state.currentUser.uid}`.slice(0, 128));
  const trackingSnap = await getDoc(trackingRef).catch(() => null);
  if (trackingSnap?.exists() && trackingSnap.data().accessRevoked === true) {
    return showToast("Access to this document was revoked by Faculty/Admin.");
  }

  const contentSnap = await getDoc(doc(db, "paper_contents", paper.id));
  if (!contentSnap.exists()) return showToast("Access denied by Firestore security rules.");

  const sessionId = `WEB-${crypto.randomUUID().replaceAll("-", "").slice(0, 10).toUpperCase()}`;
  const expiresDate = new Date(Date.now() + 15 * 60_000);
  await setDoc(doc(db, "viewing_sessions", sessionId), {
    paperId: paper.id,
    paperTitle: paper.title,
    userId: state.currentUser.uid,
    userName: state.currentProfile.displayName,
    registerNumber: state.currentProfile.registerNumber || "WEB",
    department: state.currentProfile.department || "Unknown",
    status: "ACTIVE",
    deviceInfo: `Web (${navigator.platform || "Browser"})`.slice(0, 120),
    expiresAt: expiresDate,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  state.activePaper = paper;
  state.activeSession = { sessionId, expiresDate };
  state.remainingSeconds = 900;
  state.elapsedSeconds = 0;

  document.getElementById("paperBadge").textContent = paper.confidentialityLevel || "ELITE_RESTRICTED";
  document.getElementById("activePaperTitle").textContent = `${paper.title} (${paper.id})`;
  document.getElementById("viewerShell").classList.remove("hidden");
  document.getElementById("closePaperBtn").classList.remove("hidden");

  const payload = contentSnap.data();
  const structuredCard = document.getElementById("structuredPaperCard");
  if (payload.structuredText) {
    structuredCard.textContent = payload.structuredText;
    structuredCard.classList.remove("hidden");
  } else {
    structuredCard.classList.add("hidden");
  }

  const canvas = document.getElementById("pdfRenderCanvas");
  if (payload.pdfBase64 && window.pdfjsLib) {
    window.pdfjsLib.GlobalWorkerOptions.workerSrc =
      "https://cdnjs.cloudflare.com/ajax/libs/pdf.js/4.7.76/pdf.worker.min.mjs";
    const bin = Uint8Array.from(atob(payload.pdfBase64), (c) => c.charCodeAt(0));
    state.pdfDoc = await window.pdfjsLib.getDocument({ data: bin }).promise;
    state.totalPages = state.pdfDoc.numPages;
    canvas.classList.remove("hidden");
    await renderPdfPage(1);
  } else {
    canvas.classList.add("hidden");
    document.getElementById("pageIndicator").textContent = "Protected Text View";
  }

  renderWatermark();
  sessionUnsubs.push(onSnapshot(doc(db, "papers", paper.id), (s) => {
    if (!s.exists() || s.data().status !== "ACTIVE") endViewingSession("REVOKED");
  }));
  sessionUnsubs.push(onSnapshot(trackingRef, (s) => {
    if (s.exists() && s.data().accessRevoked === true) endViewingSession("REVOKED");
  }));

  clearInterval(timerHandle);
  timerHandle = setInterval(() => {
    state.remainingSeconds--;
    state.elapsedSeconds++;
    const m = String(Math.floor(state.remainingSeconds / 60)).padStart(2, "0");
    const s = String(state.remainingSeconds % 60).padStart(2, "0");
    const chip = document.getElementById("sessionTimerChip");
    chip.textContent = `Vault ${m}:${s}`;
    chip.className = "chip chip-live";
    if (state.elapsedSeconds % 10 === 0) renderWatermark();
    if (state.remainingSeconds <= 0) endViewingSession("EXPIRED");
  }, 1000);
}

// --- Chats & Messages ---
let unsubMessages = null;

function renderConversations() {
  const listEl = document.getElementById("conversationList");
  document.getElementById("convCountChip").textContent = `${state.conversations.length}`;
  if (state.conversations.length === 0) {
    listEl.innerHTML = `<p class="muted-text">No conversations yet. Start one from Contacts or Groups.</p>`;
    return;
  }
  listEl.innerHTML = state.conversations.map((c) => {
    const grp = c.groupId ? state.groupsById[c.groupId] : null;
    const mode = getEffectiveSharingMode(grp);
    const tag = mode === "OWNER_ONLY" ? " [Owner Only]" : (mode === "OWNER_AND_ADMINS" ? " [Owner+Admins]" : "");
    return `
      <button type="button" class="conv-item ${state.activeConv?.id === c.id ? "active" : ""}" data-conv-id="${escapeHtml(c.id)}">
        <div class="conv-item-title">${escapeHtml(c.title)}${tag}</div>
        <div class="conv-item-preview">${escapeHtml(c.lastMessagePreview || "Synced channel")}</div>
      </button>
    `;
  }).join("");
  listEl.querySelectorAll("[data-conv-id]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const target = state.conversations.find((c) => c.id === btn.dataset.convId);
      if (target) openConversation(target);
    });
  });
}

function updateThreadPermissionsUi() {
  if (!state.activeConv || !state.currentUser) return;
  const grp = state.activeConv.groupId ? state.groupsById[state.activeConv.groupId] : null;
  const mode = getEffectiveSharingMode(grp);
  const owner = grp && (grp.adminUid === state.currentUser.uid || grp.groupOwnerId === state.currentUser.uid);
  const admin = grp && isGroupAdmin(grp, state.currentUser.uid);
  const blocked = (mode === "OWNER_ONLY" && !owner) || (mode === "OWNER_AND_ADMINS" && !admin);

  const chip = document.getElementById("threadPolicyChip");
  const notice = document.getElementById("adminsOnlyNotice");
  const composer = document.getElementById("composerForm");
  chip.classList.toggle("hidden", mode === "ALL_MEMBERS");
  chip.textContent = mode === "OWNER_ONLY" ? "Owner Only" : "Owner + Admins";
  notice.classList.toggle("hidden", !blocked);
  if (blocked) {
    notice.textContent = mode === "OWNER_ONLY"
      ? "Only the Group Owner can share messages, media, or files in this group."
      : "Only Group Owner and Admins can share information in this group.";
  }
  composer.classList.toggle("hidden", blocked);
}

function renderMessageListDom() {
  const listEl = document.getElementById("messageList");
  if (!listEl) return;
  const msgs = state.activeMessages || [];
  const vs = state.voiceState;
  listEl.innerHTML = msgs.length === 0
    ? `<p class="muted-text">No messages yet.</p>`
    : msgs.map((m) => {
        const mine = m.senderId === state.currentUser?.uid;
        let innerHtml = "";
        if (m.deleted) {
          innerHtml = `<div style="color:var(--text-muted);font-style:italic;">Message deleted</div>`;
        } else if (m.mediaId && m.fileCategory === "VOICE_NOTE") {
          innerHtml = renderVoiceBubbleHtml(m, vs.activeTrackId, vs.isPlaying, vs.currentTimeMs, vs.durationMs);
        } else if (m.mediaId) {
          innerHtml = renderAttachmentBubbleHtml(m);
        } else {
          const body = m.iv ? "🔒 Encrypted on sender device (open on Android to decrypt)" : m.ciphertext;
          innerHtml = `<div>${escapeHtml(body)}</div>`;
        }
        return `
          <div class="msg-bubble ${mine ? "mine" : ""}">
            ${mine ? "" : `<div class="msg-sender">${escapeHtml(m.senderName)}</div>`}
            ${innerHtml}
            <div class="msg-meta">${mine ? escapeHtml(m.deliveryStatus || "SENT") : ""}${m.edited && !m.deleted ? " • Edited" : ""}</div>
          </div>
        `;
      }).join("");

  listEl.querySelectorAll("[data-open-media]").forEach((el) => {
    el.addEventListener("click", () => {
      const target = state.activeMessages.find((x) => x.id === el.dataset.openMedia);
      if (target) openWebFilePreview(target);
    });
  });
  listEl.querySelectorAll("[data-voice-toggle]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const target = state.activeMessages.find((x) => x.id === btn.dataset.voiceToggle);
      if (!target || !state.activeConv) return;
      const trackId = target.mediaId || target.id;
      try {
        await voicePlayback.toggle(trackId, async () => {
          const res = await fetchWebMediaBlob({
            db,
            convId: state.activeConv.id,
            message: target,
            actor: { uid: state.currentUser.uid, displayName: state.currentProfile?.displayName || "Member" },
            auditAction: "VIEWED"
          });
          return res.blob;
        });
      } catch (err) {
        showToast(err.message || "Unable to play voice message.");
      }
    });
  });
  listEl.querySelectorAll("[data-voice-seek]").forEach((slider) => {
    slider.addEventListener("input", () => {
      voicePlayback.seek(slider.dataset.voiceSeek, Number(slider.value) / 100);
    });
  });
}

async function openWebFilePreview(msg) {
  if (!state.activeConv || !state.currentUser) return;
  state.previewMsg = msg;
  state.previewBlob = null;
  const modal = document.getElementById("filePreviewModal");
  const titleEl = document.getElementById("previewFileTitle");
  const metaEl = document.getElementById("previewFileMeta");
  const stageEl = document.getElementById("filePreviewStage");
  const policyEl = document.getElementById("previewPolicyControls");
  const allowToggle = document.getElementById("previewAllowDownloadToggle");
  const dlBtn = document.getElementById("previewDownloadBtn");
  const auditEl = document.getElementById("previewAuditList");

  const grp = state.activeConv.groupId ? state.groupsById[state.activeConv.groupId] : null;
  const canManage = msg.senderId === state.currentUser.uid || (grp && isGroupAdmin(grp, state.currentUser.uid));

  titleEl.textContent = msg.fileName || "Protected File";
  metaEl.textContent = `${String(msg.fileExtension || "").toUpperCase()} • ${formatFileSize(msg.fileSizeBytes)} • Shared by ${msg.senderName}`;
  stageEl.innerHTML = `<p class="muted-text">Loading authenticated file...</p>`;
  policyEl.classList.toggle("hidden", !canManage);
  allowToggle.checked = Boolean(msg.allowDownload);
  dlBtn.classList.add("hidden");
  auditEl.classList.add("hidden");
  auditEl.innerHTML = "";
  modal.classList.remove("hidden");

  try {
    const res = await fetchWebMediaBlob({
      db,
      convId: state.activeConv.id,
      message: msg,
      actor: { uid: state.currentUser.uid, displayName: state.currentProfile?.displayName || "Member" },
      auditAction: "VIEWED"
    });
    state.previewBlob = res.blob;
    const objUrl = URL.createObjectURL(res.blob);
    const cat = msg.fileCategory || "OTHER";
    const ext = String(msg.fileExtension || "").toLowerCase();

    if (cat === "PHOTO") {
      stageEl.innerHTML = `<img src="${objUrl}" alt="${escapeHtml(msg.fileName || "Shared photo")}" draggable="false" />`;
    } else if (cat === "PDF" && window.pdfjsLib) {
      window.pdfjsLib.GlobalWorkerOptions.workerSrc =
        "https://cdnjs.cloudflare.com/ajax/libs/pdf.js/4.7.76/pdf.worker.min.mjs";
      const pdf = await window.pdfjsLib.getDocument({ data: res.bytes }).promise;
      stageEl.innerHTML = `<div class="muted-text" style="font-size:0.75rem;">${pdf.numPages} page(s) • View-Only Canvas</div>`;
      const maxPages = Math.min(pdf.numPages, 6);
      for (let p = 1; p <= maxPages; p++) {
        const page = await pdf.getPage(p);
        const vp = page.getViewport({ scale: 1.15 });
        const canvas = document.createElement("canvas");
        canvas.width = vp.width;
        canvas.height = vp.height;
        canvas.addEventListener("contextmenu", (e) => e.preventDefault());
        await page.render({ canvasContext: canvas.getContext("2d"), viewport: vp }).promise;
        stageEl.appendChild(canvas);
      }
    } else if (["txt", "csv", "json"].includes(ext)) {
      const txt = await res.blob.text();
      stageEl.innerHTML = `<pre class="file-preview-text">${escapeHtml(txt.slice(0, 24000))}</pre>`;
    } else if (cat === "VIDEO") {
      stageEl.innerHTML = `<video src="${objUrl}" controls controlsList="nodownload" disablePictureInPicture style="max-height:360px;"></video>`;
    } else if (cat === "AUDIO" || cat === "VOICE_NOTE") {
      stageEl.innerHTML = `<audio src="${objUrl}" controls controlsList="nodownload" style="width:100%;"></audio>`;
    } else {
      stageEl.innerHTML = `<p class="muted-text" style="text-align:center;">Inline preview isn't available for <strong>.${escapeHtml(ext)}</strong> files.${msg.allowDownload ? " Use Download Authorized Copy below." : " This file is View-Only."}</p>`;
    }

    dlBtn.classList.toggle("hidden", !msg.allowDownload);
  } catch (err) {
    stageEl.innerHTML = `<p class="muted-text" style="color:var(--red);">${escapeHtml(err.message || "Unable to load preview.")}</p>`;
  }
}

function openConversation(conv) {
  voicePlayback.stop();
  voiceRecorder.cancel();
  state.activeConv = conv;
  renderConversations();
  document.getElementById("threadTitle").textContent = conv.title || "Conversation";
  document.getElementById("threadSubtitle").textContent = `${(conv.participantUids || []).length} participant(s) • Synced with Android`;
  updateThreadPermissionsUi();

  unsubMessages?.();
  const msgQ = query(
    collection(db, "conversations", conv.id, "messages"),
    where("participantUids", "array-contains", state.currentUser.uid)
  );
  unsubMessages = onSnapshot(msgQ, (snap) => {
    state.activeMessages = snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (a.createdAt?.seconds || 0) - (b.createdAt?.seconds || 0));
    renderMessageListDom();
    const listEl = document.getElementById("messageList");
    if (listEl) listEl.scrollTop = listEl.scrollHeight;

    // Keep open preview modal synced with live allowDownload/deleted changes
    if (state.previewMsg) {
      const live = state.activeMessages.find((x) => x.id === state.previewMsg.id);
      if (live) {
        state.previewMsg = live;
        document.getElementById("previewAllowDownloadToggle").checked = Boolean(live.allowDownload);
        document.getElementById("previewDownloadBtn").classList.toggle("hidden", !live.allowDownload || !state.previewBlob || live.deleted);
      }
    }
  });
}

// --- Safe Owner Auto-Promotion if New Primary Owner Already Had Regular Account ---
async function ensurePrimaryOwnerElevatedIfNeeded(fbUser, profile) {
  if (!fbUser.emailVerified) return profile;
  if (fbUser.email.toLowerCase() !== PRIMARY_OWNER_EMAIL) return profile;
  if (profile.role === "SUPER_ADMIN" && profile.status === "ACTIVE") return profile;
  try {
    await updateDoc(doc(db, "users", fbUser.uid), {
      role: "SUPER_ADMIN",
      status: "ACTIVE",
      updatedAt: serverTimestamp()
    });
    await updateDoc(doc(db, "directory", fbUser.uid), {
      role: "SUPER_ADMIN",
      status: "ACTIVE",
      updatedAt: serverTimestamp()
    }).catch(() => {});
    await setDoc(doc(db, "roles", fbUser.uid), {
      userId: fbUser.uid,
      role: "SUPER_ADMIN",
      department: profile.department || STANDARD_DEPARTMENTS[0],
      assignedBy: fbUser.uid,
      updatedAt: serverTimestamp()
    });
    return { ...profile, role: "SUPER_ADMIN", status: "ACTIVE" };
  } catch (_) {
    return profile;
  }
}

function getPortalHandlers() {
  return {
    onOpenGroupChat: (groupId) => {
      const conv = state.conversations.find((c) => c.groupId === groupId || c.id === `conv_${groupId}`);
      if (conv) {
        switchView("chats");
        openConversation(conv);
      } else {
        showToast("Group chat is syncing. Please try again in a moment.");
      }
    },
    onJumpToInviteForGroup: (groupId) => {
      switchView("contacts");
      const sel = document.getElementById("invGroupSelect");
      if (sel) sel.value = groupId;
      document.getElementById("generateInviteCard")?.scrollIntoView({ behavior: "smooth" });
    },
    onChangeDeptFilter: (dept) => {
      state.dirDeptFilter = dept;
      renderDirectory(state, getPortalHandlers());
    },
    onStartDirectChat: async (peer) => {
      const conv = await ensureDirectConversation({ db, currentUser: state.currentUser, peer });
      switchView("chats");
      openConversation(conv);
    },
    onUpdateUserRole: async (user, nextRole) => {
      try {
        await updateDoc(doc(db, "users", user.userId), { role: nextRole, updatedAt: serverTimestamp() });
        await setDoc(doc(db, "roles", user.userId), {
          userId: user.userId,
          role: nextRole,
          department: user.department || STANDARD_DEPARTMENTS[0],
          assignedBy: state.currentUser.uid,
          updatedAt: serverTimestamp()
        });
        await updateDoc(doc(db, "directory", user.userId), { role: nextRole, updatedAt: serverTimestamp() }).catch(() => {});
        showToast(`Updated ${user.displayName} to ${roleLabel(nextRole)}.`);
      } catch (err) {
        showToast(`Update failed: ${err.message}`);
      }
    },
    onUpdateUserStatus: async (user, nextStatus) => {
      try {
        await updateDoc(doc(db, "users", user.userId), { status: nextStatus, updatedAt: serverTimestamp() });
        await updateDoc(doc(db, "directory", user.userId), { status: nextStatus, updatedAt: serverTimestamp() }).catch(() => {});
        showToast(`${user.displayName} set to ${nextStatus}.`);
      } catch (err) {
        showToast(`Status update failed: ${err.message}`);
      }
    },
    onRevokeInvitation: async (inviteId) => {
      try {
        await updateDoc(doc(db, "group_invitations", inviteId), {
          status: "REVOKED",
          revokedByUid: state.currentUser.uid,
          revokedAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        });
        showToast("Invitation revoked.");
      } catch (err) {
        showToast(`Revoke failed: ${err.message}`);
      }
    }
  };
}

function startWorkspaceStreams(user, profile) {
  clearStreams();
  const isOwner = isPrimaryOwnerAccount(profile);
  const handlers = getPortalHandlers();

  // Global settings (Emergency Lock)
  unsubs.push(onSnapshot(doc(db, "system_settings", "global"), (snap) => {
    state.systemSettings = snap.exists() ? snap.data() : { emergencyLockActive: false };
    const locked = Boolean(state.systemSettings.emergencyLockActive);
    document.getElementById("emergencyChip").classList.toggle("hidden", !locked);
    if (locked && state.activePaper) endViewingSession("EMERGENCY_LOCK");
    if (isOwner) renderOwnerPortal(state, handlers);
  }));

  // Latest app release (APK / iOS links)
  unsubs.push(onSnapshot(doc(db, "app_releases", "latest"), (snap) => {
    state.latestRelease = snap.exists() ? snap.data() : null;
    renderAppDownloadCard(state.latestRelease);
    if (isOwner) renderOwnerPortal(state, handlers);
  }));

  // Conversations
  unsubs.push(onSnapshot(query(collection(db, "conversations"), where("participantUids", "array-contains", user.uid)), (snap) => {
    state.conversations = snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (b.updatedAt?.seconds || 0) - (a.updatedAt?.seconds || 0));
    renderConversations();
  }));

  // Groups (strictly member-scoped, matching Firestore privacy rules)
  unsubs.push(onSnapshot(query(collection(db, "groups"), where("memberUids", "array-contains", user.uid)), (snap) => {
    state.groups = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    state.groupsById = {};
    state.groups.forEach((g) => { state.groupsById[g.id] = g; });
    renderGroupsAndAdminPortal(state, handlers);
    renderConversations();
    updateThreadPermissionsUi();
    if (isOwner) renderOwnerPortal(state, handlers);
  }));

  // Directory
  unsubs.push(onSnapshot(query(collection(db, "directory"), where("status", "==", "ACTIVE")), (snap) => {
    state.directory = snap.docs.map((d) => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (a.displayName || "").localeCompare(b.displayName || ""));
    renderDirectory(state, handlers);
  }));

  // Authorized Question Papers
  unsubs.push(onSnapshot(query(collection(db, "papers"), where("authorizedUids", "array-contains", user.uid)), (snap) => {
    state.papers = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    const sel = document.getElementById("paperSelect");
    sel.innerHTML = state.papers.length === 0
      ? `<option value="">No authorized papers available</option>`
      : state.papers.map((p) => `<option value="${escapeHtml(p.id)}">${escapeHtml(p.title)} (${escapeHtml(p.id)})</option>`).join("");
  }));

  // Notifications
  unsubs.push(onSnapshot(query(collection(db, "notifications"), where("recipientUid", "==", user.uid)), (snap) => {
    state.notifications = snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
    renderAlerts(state.notifications, (id) => markNotificationRead(db, id));
    renderNavigation();
  }));

  // SHIELD TRACK Summary & Events
  const trackQ = isOwner
    ? collection(db, "recipient_tracking")
    : profile.role === "FACULTY"
      ? query(collection(db, "recipient_tracking"), where("facultyId", "==", user.uid))
      : query(collection(db, "recipient_tracking"), where("studentId", "==", user.uid));
  unsubs.push(onSnapshot(trackQ, (snap) => {
    const items = snap.docs.map((d) => d.data());
    document.getElementById("shieldSummaryGrid").innerHTML = [
      ["Tracked Recipients", items.length],
      ["Seen", items.filter((r) => r.readStatus === "SEEN").length],
      ["Revoked", items.filter((r) => r.accessRevoked === true).length],
      ["Blocked Shares", items.reduce((a, r) => a + (r.blockedShareAttempts || 0), 0)],
      ["Blocked Downloads", items.reduce((a, r) => a + (r.blockedDownloadAttempts || 0), 0)],
      ["Screenshot Events", items.reduce((a, r) => a + (r.screenshotDetectedCount || 0), 0)]
    ].map(([l, v]) => `<div class="summary-tile"><span>${l}</span><strong>${v}</strong></div>`).join("");
  }));

  const evtQ = isOwner
    ? collection(db, "security_events")
    : profile.role === "FACULTY"
      ? query(collection(db, "security_events"), where("responsibleFacultyId", "==", user.uid))
      : query(collection(db, "security_events"), where("studentId", "==", user.uid));
  unsubs.push(onSnapshot(evtQ, (snap) => {
    const evts = snap.docs.map((d) => d.data()).slice(0, 25);
    document.getElementById("shieldEventsList").innerHTML = evts.length === 0
      ? `<p class="muted-text">No security events recorded.</p>`
      : evts.map((ev) => `
          <div class="event-row">
            <strong>${escapeHtml(ev.attemptedAction)}</strong> (${escapeHtml(ev.result)}) —
            ${escapeHtml(ev.studentName)} • ${escapeHtml(ev.paperTitle)}
          </div>
        `).join("");
  }));

  // Owner-only governance streams (strictly matches isOwnerAccount() in firestore.rules)
  if (isOwner) {
    unsubs.push(onSnapshot(collection(db, "users"), (snap) => {
      state.allUsers = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      renderOwnerPortal(state, handlers);
    }));
    unsubs.push(onSnapshot(collection(db, "group_invitations"), (snap) => {
      state.invitations = snap.docs.map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
      renderOwnerPortal(state, handlers);
    }));
    unsubs.push(onSnapshot(collection(db, "invitation_usages"), (snap) => {
      state.invitationUsages = snap.docs.map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (b.usedAt?.seconds || 0) - (a.usedAt?.seconds || 0));
      renderOwnerPortal(state, handlers);
    }));
  }
}

function wireUiEvents() {
  document.getElementById("googleSignInBtn").addEventListener("click", async () => {
    const errEl = document.getElementById("authErrorMsg");
    errEl.textContent = "";
    if (!auth) return;
    const provider = new GoogleAuthProvider();
    try {
      await signInWithPopup(auth, provider);
    } catch (err) {
      if (err?.code === "auth/popup-blocked" || err?.code === "auth/operation-not-supported-in-this-environment") {
        await signInWithRedirect(auth, provider);
      } else {
        errEl.textContent = err?.message || "Google sign-in failed.";
      }
    }
  });

  const doSignOut = async () => {
    await endViewingSession("SIGNED_OUT");
    clearStreams();
    unsubMessages?.();
    if (auth) await signOut(auth);
  };
  ["sidebarSignOutBtn", "profileSignOutBtn", "onboardSignOutBtn", "gateSignOutBtn"].forEach((id) => {
    document.getElementById(id)?.addEventListener("click", doSignOut);
  });

  // Onboarding
  document.getElementById("onboardingForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const user = state.currentUser;
    if (!user) return;
    const errEl = document.getElementById("onboardErrorMsg");
    errEl.textContent = "";
    const isOwnerEmail = isAuthorizedOwnerEmail(user.email) && user.emailVerified;
    const role = isOwnerEmail ? "SUPER_ADMIN" : "ACADEMIC_STUDENT";
    const name = document.getElementById("onboardName").value.trim().slice(0, 80);
    const regNo = document.getElementById("onboardRegNo").value.trim().slice(0, 40);
    const dept = document.getElementById("onboardDept").value;
    const year = document.getElementById("onboardYear").value.trim().slice(0, 30);
    const section = document.getElementById("onboardSection").value.trim().slice(0, 20);
    try {
      await setDoc(doc(db, "users", user.uid), {
        userId: user.uid,
        displayName: name,
        email: user.email,
        registerNumber: regNo,
        department: dept,
        academicYear: year,
        section,
        role,
        requestedRole: isOwnerEmail ? "ACADEMIC_STUDENT" : "ELITE_STUDENT",
        status: "ACTIVE",
        publicKeyPem: "",
        keyVersion: 1,
        lastSeenText: "Online",
        online: true,
        blockedUids: [],
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
      await setDoc(doc(db, "directory", user.uid), {
        userId: user.uid,
        displayName: name,
        registerNumber: regNo,
        department: dept,
        academicYear: year,
        role,
        status: "ACTIVE",
        publicKeyPem: "",
        online: true,
        updatedAt: serverTimestamp()
      });
      if (isOwnerEmail) {
        await setDoc(doc(db, "roles", user.uid), {
          userId: user.uid,
          role: "SUPER_ADMIN",
          department: dept,
          assignedBy: user.uid,
          updatedAt: serverTimestamp()
        });
      }
      window.location.reload();
    } catch (err) {
      errEl.textContent = err.message || "Registration failed.";
    }
  });

  // Chats composer
  document.getElementById("composerForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const input = document.getElementById("messageInput");
    const text = input.value.trim();
    if (!text || !state.activeConv || !state.currentUser) return;
    input.value = "";
    try {
      await setDoc(doc(db, "conversations", state.activeConv.id, "messages", createId("msg")), {
        conversationId: state.activeConv.id,
        senderId: state.currentUser.uid,
        senderName: state.currentProfile.displayName || "Member",
        senderRole: state.currentProfile.role || "ACADEMIC_STUDENT",
        participantUids: state.activeConv.participantUids || [state.currentUser.uid],
        messageType: "TEXT",
        ciphertext: text,
        iv: "",
        wrappedKeys: {},
        reactions: {},
        edited: false,
        deleted: false,
        deliveryStatus: "SENT",
        readByUids: [state.currentUser.uid],
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
      await updateDoc(doc(db, "conversations", state.activeConv.id), {
        lastMessagePreview: text.slice(0, 140),
        lastMessageSenderId: state.currentUser.uid,
        updatedAt: serverTimestamp()
      }).catch(() => {});
    } catch (err) {
      showToast(`Message blocked: ${err.message}`);
    }
  });

  // Wire single-active voice playback updates into chat bubbles
  voicePlayback.onChange = (vs) => {
    state.voiceState = vs;
    renderMessageListDom();
  };

  // Attachment picker modal (9 options) + real upload progress
  const attachGrid = document.getElementById("attachCategoryGrid");
  const fileInput = document.getElementById("chatFileInput");
  const allowDlToggle = document.getElementById("attachAllowDownloadToggle");
  const allowDlHint = document.getElementById("attachAllowDownloadHint");
  allowDlToggle?.addEventListener("change", () => {
    allowDlHint.textContent = allowDlToggle.checked
      ? "Authorized members may download a copy"
      : "View-Only mode (download blocked in app)";
  });
  if (attachGrid) {
    attachGrid.innerHTML = ATTACHMENT_CATEGORIES.map((c) => `
      <button type="button" class="attach-cat-btn" data-attach-accept="${escapeHtml(c.accept)}">
        <span style="font-size:1.3rem;" aria-hidden="true">${c.icon}</span>
        <span>${escapeHtml(c.label)}</span>
      </button>
    `).join("");
    attachGrid.querySelectorAll("[data-attach-accept]").forEach((btn) => {
      btn.addEventListener("click", () => {
        document.getElementById("attachPickerModal").classList.add("hidden");
        fileInput.accept = btn.dataset.attachAccept;
        fileInput.value = "";
        fileInput.click();
      });
    });
  }
  document.getElementById("chatAttachBtn")?.addEventListener("click", () => {
    if (!state.activeConv) return showToast("Select a conversation first.");
    document.getElementById("attachPickerModal").classList.remove("hidden");
  });
  document.getElementById("closeAttachPickerBtn")?.addEventListener("click", () => {
    document.getElementById("attachPickerModal").classList.add("hidden");
  });

  const setUploadProgress = (visible, label = "", pct = 0) => {
    const bar = document.getElementById("mediaUploadProgress");
    if (!bar) return;
    bar.classList.toggle("hidden", !visible);
    if (visible) {
      document.getElementById("uploadProgressLabel").textContent = label;
      document.getElementById("uploadProgressPct").textContent = `${Math.round(pct * 100)}%`;
      document.getElementById("uploadProgressFill").style.width = `${Math.round(pct * 100)}%`;
    }
  };

  fileInput?.addEventListener("change", async () => {
    const file = fileInput.files?.[0];
    if (!file || !state.activeConv || !state.currentUser) return;
    try {
      const buf = new Uint8Array(await file.arrayBuffer());
      setUploadProgress(true, `Uploading ${file.name} (${formatFileSize(file.size)})`, 0.04);
      await uploadWebChatMedia({
        db,
        conversation: state.activeConv,
        currentUser: state.currentUser,
        currentProfile: state.currentProfile,
        fileName: file.name,
        mimeType: file.type,
        bytes: buf,
        allowDownload: Boolean(allowDlToggle?.checked),
        isVoiceNote: false,
        onProgress: (f) => setUploadProgress(true, `Uploading ${file.name} (${formatFileSize(file.size)})`, f)
      });
      setUploadProgress(false);
      showToast(`Shared ${file.name} securely.`);
    } catch (err) {
      setUploadProgress(false);
      showToast(err.message || "File upload failed.");
    }
  });

  // Voice Note Recorder controls
  document.getElementById("chatMicBtn")?.addEventListener("click", async () => {
    if (!state.activeConv) return showToast("Select a conversation first.");
    voicePlayback.stop();
    await voiceRecorder.start();
  });
  document.getElementById("voicePauseResumeBtn")?.addEventListener("click", () => {
    if (voiceRecorder.phase === "RECORDING") voiceRecorder.pause();
    else if (voiceRecorder.phase === "PAUSED") voiceRecorder.resume();
  });
  document.getElementById("voiceStopPreviewBtn")?.addEventListener("click", async () => {
    await voiceRecorder.stopForPreview();
  });
  document.getElementById("voiceCancelBtn")?.addEventListener("click", () => {
    voiceRecorder.cancel();
  });
  document.getElementById("voiceSendBtn")?.addEventListener("click", async () => {
    if (!state.activeConv || !state.currentUser) return;
    const payload = await voiceRecorder.consumePayload();
    if (!payload) return;
    try {
      const buf = new Uint8Array(await payload.blob.arrayBuffer());
      const ext = payload.mimeType.includes("mp4") ? "m4a" : (payload.mimeType.includes("ogg") ? "ogg" : "webm");
      const name = `voice_${Date.now()}.${ext}`;
      setUploadProgress(true, `Uploading voice note (${formatDuration(payload.durationMs)})`, 0.05);
      await uploadWebChatMedia({
        db,
        conversation: state.activeConv,
        currentUser: state.currentUser,
        currentProfile: state.currentProfile,
        fileName: name,
        mimeType: payload.mimeType,
        bytes: buf,
        allowDownload: Boolean(allowDlToggle?.checked),
        isVoiceNote: true,
        audioDurationMs: payload.durationMs,
        onProgress: (f) => setUploadProgress(true, `Uploading voice note (${formatDuration(payload.durationMs)})`, f)
      });
      setUploadProgress(false);
      voiceRecorder.cancel();
      showToast(`Voice note sent (${formatDuration(payload.durationMs)}).`);
    } catch (err) {
      setUploadProgress(false);
      showToast(err.message || "Voice note upload failed.");
    }
  });

  // File Preview Modal controls
  document.getElementById("closeFilePreviewBtn")?.addEventListener("click", () => {
    document.getElementById("filePreviewModal").classList.add("hidden");
    state.previewMsg = null;
    state.previewBlob = null;
  });
  document.getElementById("previewAllowDownloadToggle")?.addEventListener("change", async (e) => {
    if (!state.previewMsg || !state.activeConv) return;
    try {
      await toggleWebAllowDownload({
        db,
        convId: state.activeConv.id,
        message: state.previewMsg,
        actor: { uid: state.currentUser.uid, displayName: state.currentProfile?.displayName || "Member" },
        allowDownload: e.target.checked
      });
      showToast(e.target.checked ? "Downloads enabled." : "Switched to View-Only mode.");
    } catch (err) {
      e.target.checked = !e.target.checked;
      showToast(err.message || "Permission denied.");
    }
  });
  document.getElementById("previewDeleteFileBtn")?.addEventListener("click", async () => {
    if (!state.previewMsg || !state.activeConv) return;
    try {
      await deleteWebSharedMedia({
        db,
        convId: state.activeConv.id,
        message: state.previewMsg,
        actor: { uid: state.currentUser.uid, displayName: state.currentProfile?.displayName || "Member" }
      });
      document.getElementById("filePreviewModal").classList.add("hidden");
      state.previewMsg = null;
      state.previewBlob = null;
      showToast("Shared file deleted.");
    } catch (err) {
      showToast(err.message || "Delete failed.");
    }
  });
  document.getElementById("previewDownloadBtn")?.addEventListener("click", async () => {
    const msg = state.previewMsg;
    if (!msg || !state.activeConv) return;
    if (!msg.allowDownload) return showToast("Downloads are disabled for this file.");
    try {
      const res = await fetchWebMediaBlob({
        db,
        convId: state.activeConv.id,
        message: msg,
        actor: { uid: state.currentUser.uid, displayName: state.currentProfile?.displayName || "Member" },
        auditAction: "DOWNLOADED"
      });
      const url = URL.createObjectURL(res.blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = msg.fileName || "elite_guard_file";
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 4000);
      showToast(`Downloaded ${msg.fileName || "file"}.`);
    } catch (err) {
      showToast(err.message || "Download blocked.");
    }
  });
  document.getElementById("previewToggleAuditBtn")?.addEventListener("click", async () => {
    const listEl = document.getElementById("previewAuditList");
    if (!state.previewMsg?.mediaId || !state.activeConv) return;
    const isHidden = listEl.classList.contains("hidden");
    listEl.classList.toggle("hidden", !isHidden);
    if (isHidden) {
      listEl.innerHTML = "Loading audit trail...";
      const entries = await fetchWebMediaAudit(db, state.activeConv.id, state.previewMsg.mediaId);
      listEl.innerHTML = entries.length === 0
        ? "No audit events recorded yet."
        : entries.map((en) => `<div>${escapeHtml(en.actorName)} • <strong>${escapeHtml(en.action)}</strong> • ${escapeHtml(en.fileName || "")}</div>`).join("");
    }
  });

  // Groups
  document.getElementById("toggleCreateGroupBtn").addEventListener("click", () => {
    document.getElementById("createGroupCard").classList.toggle("hidden");
  });
  document.getElementById("createGroupForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      await createWebGroup({
        db,
        currentUser: state.currentUser,
        name: document.getElementById("newGroupName").value,
        description: document.getElementById("newGroupDesc").value,
        department: document.getElementById("newGroupDept").value,
        sharingPermission: document.getElementById("newGroupSharing").value
      });
      e.target.reset();
      document.getElementById("createGroupCard").classList.add("hidden");
      showToast("Private group created.");
    } catch (err) {
      showToast(`Create group failed: ${err.message}`);
    }
  });

  // Directory search & Invitations
  document.getElementById("dirSearchInput").addEventListener("input", (e) => {
    state.dirSearch = e.target.value;
    renderDirectory(state, getPortalHandlers());
  });
  document.getElementById("invPhoneRestrict").addEventListener("change", (e) => {
    document.getElementById("invPhoneWrap").classList.toggle("hidden", !e.target.checked);
  });
  document.getElementById("generateInviteForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const grpId = document.getElementById("invGroupSelect").value;
    const grp = state.groupsById[grpId];
    if (!grp) return showToast("Select a manageable group first.");
    try {
      const res = await createWebGroupInvitation({
        db,
        currentUser: state.currentUser,
        currentProfile: state.currentProfile,
        group: grp,
        contactName: document.getElementById("invContactName").value,
        rawPhone: document.getElementById("invPhoneInput").value,
        expiryHours: document.getElementById("invExpiryHours").value,
        maxUses: document.getElementById("invMaxUses").value,
        phoneRestricted: document.getElementById("invPhoneRestrict").checked,
        latestRelease: state.latestRelease
      });
      state.lastCreatedInvite = res;
      document.getElementById("createdInviteUrl").value = res.inviteLink;
      document.getElementById("createdInviteBox").classList.remove("hidden");
      showToast("Secure invitation generated.");
    } catch (err) {
      showToast(err.message);
    }
  });
  const copyText = async (txt, okMsg) => {
    if (!txt) return showToast("Nothing to copy yet.");
    await navigator.clipboard.writeText(txt);
    showToast(okMsg);
  };
  document.getElementById("shareWaBtn").addEventListener("click", () => {
    if (state.lastCreatedInvite) window.open(`https://wa.me/?text=${encodeURIComponent(state.lastCreatedInvite.message)}`, "_blank", "noopener");
  });
  document.getElementById("shareEmailBtn").addEventListener("click", () => {
    if (state.lastCreatedInvite) window.location.href = `mailto:?subject=${encodeURIComponent("ELITE GUARD – Group Invitation")}&body=${encodeURIComponent(state.lastCreatedInvite.message)}`;
  });
  document.getElementById("copyInviteOnlyBtn").addEventListener("click", () => copyText(state.lastCreatedInvite?.inviteLink, "Invitation link copied."));
  document.getElementById("copyApkOnlyBtn").addEventListener("click", () => {
    if (!state.lastCreatedInvite?.apkUrl) return showToast("No official APK URL configured yet.");
    copyText(state.lastCreatedInvite.apkUrl, "Official APK link copied.");
  });
  document.getElementById("shareBothBtn").addEventListener("click", () => copyText(state.lastCreatedInvite?.message, "Invitation + download message copied."));

  // Vault controls
  document.getElementById("openPaperBtn").addEventListener("click", openSelectedPaper);
  document.getElementById("closePaperBtn").addEventListener("click", () => endViewingSession("CLOSED"));
  document.getElementById("prevPageBtn").addEventListener("click", () => renderPdfPage(state.currentPageNum - 1));
  document.getElementById("nextPageBtn").addEventListener("click", () => renderPdfPage(state.currentPageNum + 1));

  // Owner sub-tabs, Emergency Lock & APK Release
  document.querySelectorAll("[data-owner-tab]").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll("[data-owner-tab]").forEach((b) => b.classList.toggle("active", b === btn));
      const t = btn.dataset.ownerTab;
      document.getElementById("ownerOverviewPane").classList.toggle("hidden", t !== "overview");
      document.getElementById("ownerUsersPane").classList.toggle("hidden", t !== "users");
      document.getElementById("ownerInvitesPane").classList.toggle("hidden", t !== "invites");
    });
  });
  document.getElementById("ownerEmergencyToggleBtn").addEventListener("click", async () => {
    const next = !state.systemSettings?.emergencyLockActive;
    try {
      await setDoc(doc(db, "system_settings", "global"), {
        emergencyLockActive: next,
        emergencyLockReason: next ? "Triggered from ELITE GUARD Web Owner Portal" : "",
        activatedByUid: state.currentUser.uid,
        activatedByName: state.currentProfile.displayName || "Owner",
        sessionTimeoutMinutes: 15,
        updatedAt: serverTimestamp()
      });
      showToast(next ? "Emergency Security Lock ACTIVATED." : "Emergency Security Lock released.");
    } catch (err) {
      showToast(`Lock toggle failed: ${err.message}`);
    }
  });
  document.getElementById("ownerReleaseForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      await publishWebAppRelease({
        db,
        currentUser: state.currentUser,
        currentProfile: state.currentProfile,
        data: {
          versionName: document.getElementById("relVersionName").value,
          versionCode: document.getElementById("relVersionCode").value,
          apkUrl: document.getElementById("relApkUrl").value,
          fileSize: document.getElementById("relFileSize").value,
          iosVersion: document.getElementById("relIosVersion").value,
          iosUrl: document.getElementById("relIosUrl").value,
          checksum: document.getElementById("relChecksum").value,
          notes: document.getElementById("relNotes").value
        }
      });
      showToast("Official app release saved.");
    } catch (err) {
      showToast(err.message);
    }
  });

  // Profile & Theme
  document.getElementById("profileForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      await updateSafeProfile({
        db,
        currentUser: state.currentUser,
        currentProfile: state.currentProfile,
        fields: {
          displayName: document.getElementById("profNameInput").value,
          designation: document.getElementById("profDesigInput").value,
          department: document.getElementById("profDeptInput").value,
          academicYear: document.getElementById("profYearInput").value,
          section: document.getElementById("profSectionInput").value
        }
      });
      showToast("Profile updated.");
    } catch (err) {
      showToast(err.message);
    }
  });
  document.getElementById("themeToggleBtn").addEventListener("click", () => {
    const isCream = document.body.classList.toggle("theme-cream");
    localStorage.setItem("elite_guard_theme", isCream ? "cream" : "dark");
    document.getElementById("themeToggleBtn").textContent = isCream
      ? "Switch to Black & Metallic Gold"
      : "Switch to Light Cream Theme";
  });
}

// --- Boot ---
async function boot() {
  populateDepartmentSelects(["onboardDept", "newGroupDept", "profDeptInput"]);
  if (localStorage.getItem("elite_guard_theme") === "cream") {
    document.body.classList.add("theme-cream");
    document.getElementById("themeToggleBtn").textContent = "Switch to Black & Metallic Gold";
  }
  installBrowserGuards();
  wireUiEvents();

  const cfg = await resolveFirebaseConfig();
  if (!cfg) {
    document.getElementById("googleSignInBtn").disabled = true;
    document.getElementById("authNotice").innerHTML =
      `<strong>Firebase Web Configuration Required:</strong> Deploy with Firebase Hosting (auto-loads <code>/__/firebase/init.json</code>) or add your public Firebase Web App config from Project Settings → Web App to <code>shield-track-web/firebase-config.example.js</code> for project <code>elite-gaurd</code>.`;
    return;
  }

  const app = initializeApp(cfg);
  auth = getAuth(app);
  db = getFirestore(app, cfg.firestoreDatabaseId);
  await getRedirectResult(auth).catch(() => {});

  onAuthStateChanged(auth, async (user) => {
    clearStreams();
    unsubMessages?.();
    state.currentUser = user;
    if (!user) {
      state.currentProfile = null;
      showRootScreen("auth");
      return;
    }

    const userSnap = await getDoc(doc(db, "users", user.uid)).catch(() => null);
    if (!userSnap || !userSnap.exists()) {
      document.getElementById("onboardEmailText").textContent = `Signed in as ${user.email}`;
      document.getElementById("onboardName").value = user.displayName || "";
      if (isAuthorizedOwnerEmail(user.email)) {
        document.getElementById("onboardRegNo").value = "ADMIN-001";
        document.getElementById("onboardYear").value = "Owner";
      }
      showRootScreen("onboarding");
      return;
    }

    let profile = userSnap.data();
    profile = await ensurePrimaryOwnerElevatedIfNeeded(user, profile);
    state.currentProfile = profile;

    if (profile.status !== "ACTIVE") {
      document.getElementById("gateTitle").textContent = profile.status === "SUSPENDED" ? "Account Suspended" : "Pending Approval";
      document.getElementById("gateMessage").textContent = profile.status === "SUSPENDED"
        ? "Your account has been suspended by the ELITE GUARD Owner."
        : "Your account is awaiting approval before entering the workspace.";
      showRootScreen("gate");
      return;
    }

    document.getElementById("sidebarUserName").textContent = profile.displayName || user.email;
    document.getElementById("sidebarUserRole").textContent = roleLabel(profile.role);
    renderProfile(profile);
    showRootScreen("app");
    switchView(state.activeView);
    startWorkspaceStreams(user, profile);
  });
}

boot();
