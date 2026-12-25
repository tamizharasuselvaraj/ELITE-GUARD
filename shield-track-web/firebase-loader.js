// Shared Firebase Web config loader & ELITE GUARD constants.
// Never store Firebase Admin credentials or private service account keys here.

export const DEFAULT_PROJECT_ID = "elite-gaurd";
export const DEFAULT_DATABASE_ID = "ai-studio-android-papergua-86499d23-5a9d-4d1c-80aa-a32ce19f040d";

// Primary owner matches Android OwnerConfig & firestore.rules.
// Transition previous owner retained temporarily until manual transfer verification completes.
export const PRIMARY_OWNER_EMAIL = "tamizharasuselvaraj08@gmail.com";
export const TRANSITION_PREVIOUS_OWNER_EMAIL = "pungudiselvam@gmail.com";

export const STANDARD_DEPARTMENTS = [
  "Computer Science and Engineering (CSE)",
  "Electrical and Electronics Engineering (EEE)",
  "Electronics and Communication Engineering (ECE)",
  "Artificial Intelligence and Data Science (AI & DS)",
  "Artificial Intelligence and Mechine learning (AI & ME)",
  "Information Technology (IT)",
  "Mechanical Engineering (ME)"
];

export const OPEN_LINK_PHONE_HASH = "0".repeat(64);
export const WEB_INVITE_BASE_URL =
  window.location.origin && window.location.origin.startsWith("http")
    ? `${window.location.origin}/invite`
    : "https://ais-dev-a7wi4bqv2ro3wcyivwpgqf-1040023673149.asia-northeast1.run.app/invite.html";

export function isAuthorizedOwnerEmail(email) {
  const clean = String(email || "").trim().toLowerCase();
  return clean === PRIMARY_OWNER_EMAIL || clean === TRANSITION_PREVIOUS_OWNER_EMAIL;
}

export function isPrimaryOwnerAccount(profile) {
  return Boolean(profile && profile.role === "SUPER_ADMIN" && isAuthorizedOwnerEmail(profile.email));
}

export function isFacultyOrAdmin(profile) {
  return Boolean(profile && (profile.role === "FACULTY" || isPrimaryOwnerAccount(profile)));
}

export function roleLabel(role) {
  switch (role) {
    case "SUPER_ADMIN": return "Owner";
    case "FACULTY": return "Admin";
    case "ELITE_STUDENT":
    case "ACADEMIC_STUDENT":
    default:
      return "Elite Student";
  }
}

export function isValidHttpsUrl(raw) {
  const clean = String(raw || "").trim();
  if (!/^https:\/\/[^\s]+$/i.test(clean) || clean.length > 500) return false;
  try {
    const u = new URL(clean);
    return u.protocol === "https:" && u.hostname.includes(".");
  } catch (_) {
    return false;
  }
}

export function escapeHtml(str) {
  return String(str ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

export function createId(prefix) {
  const rand = crypto.randomUUID ? crypto.randomUUID().replaceAll("-", "") : Math.random().toString(16).slice(2);
  return `${prefix}_${rand.slice(0, 14)}`;
}

export function generateInviteToken() {
  const bytes = new Uint8Array(32);
  crypto.getRandomValues(bytes);
  let bin = "";
  bytes.forEach((b) => { bin += String.fromCharCode(b); });
  return btoa(bin).replaceAll("+", "-").replaceAll("/", "_").replaceAll("=", "");
}

export async function sha256Hex(input) {
  const buf = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", buf);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

export function normalizePhoneToE164(raw, defaultCountry = "+91") {
  const trimmed = String(raw || "").trim();
  if (!trimmed) return null;
  const startsPlus = trimmed.startsWith("+");
  const digits = trimmed.replace(/\D/g, "");
  if (digits.length < 7 || digits.length > 15) return null;
  let normalized = `+${digits}`;
  if (!startsPlus && digits.length === 10) normalized = `${defaultCountry}${digits}`;
  else if (!startsPlus && digits.startsWith("00") && digits.length > 9) normalized = `+${digits.slice(2)}`;
  else if (!startsPlus && digits.startsWith("0") && digits.length === 11) normalized = `${defaultCountry}${digits.slice(1)}`;
  const finalDigits = normalized.slice(1);
  return finalDigits.length >= 8 && finalDigits.length <= 15 ? normalized : null;
}

export function maskPhone(e164) {
  const clean = String(e164 || "").trim();
  if (clean.length <= 5) return "***";
  const prefix = clean.startsWith("+") && clean.length >= 10 ? clean.slice(0, clean.length - 10) : clean.slice(0, 3);
  return `${prefix} •••• ${clean.slice(-4)}`;
}

export function buildInvitationMessage(inviteLink, apkDownloadUrl = "", iosDistributionUrl = "") {
  const downloadLine = isValidHttpsUrl(apkDownloadUrl) ? apkDownloadUrl.trim() : WEB_INVITE_BASE_URL;
  const iosSection = isValidHttpsUrl(iosDistributionUrl)
    ? `\n\niOS App (TestFlight / App Store):\n${iosDistributionUrl.trim()}`
    : "";
  return `ELITE GUARD – You're Invited!\n\nDownload ELITE GUARD:\n${downloadLine}\n\nJoin Your Private Group:\n${inviteLink}${iosSection}\n\nInstall the app, verify your phone number, and open your invitation link to join the group.`;
}

export function formatTimeShort(ts) {
  if (!ts) return "—";
  const d = typeof ts.toDate === "function" ? ts.toDate() : new Date(ts);
  if (Number.isNaN(d.getTime())) return "—";
  return d.toLocaleString(undefined, { month: "short", day: "numeric", hour: "2-digit", minute: "2-digit" });
}

export async function resolveFirebaseConfig() {
  const globalCfg = window.SHIELD_TRACK_FIREBASE_CONFIG || {};
  if (globalCfg.apiKey && !String(globalCfg.apiKey).startsWith("REPLACE_WITH_")) {
    return {
      ...globalCfg,
      projectId: globalCfg.projectId || DEFAULT_PROJECT_ID,
      firestoreDatabaseId: globalCfg.firestoreDatabaseId || DEFAULT_DATABASE_ID
    };
  }
  // Auto-load Firebase Hosting runtime config when deployed to Firebase Hosting
  if (window.location.protocol.startsWith("http")) {
    try {
      const resp = await fetch("/__/firebase/init.json", { cache: "no-store" });
      if (resp.ok) {
        const hostingCfg = await resp.json();
        if (hostingCfg && hostingCfg.apiKey) {
          return {
            ...hostingCfg,
            projectId: hostingCfg.projectId || DEFAULT_PROJECT_ID,
            firestoreDatabaseId: hostingCfg.firestoreDatabaseId || DEFAULT_DATABASE_ID
          };
        }
      }
    } catch (_) {
      // Not served by Firebase Hosting; fall through to unconfigured banner
    }
  }
  return null;
}
