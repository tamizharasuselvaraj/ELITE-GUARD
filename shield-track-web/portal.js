import {
  collection,
  doc,
  serverTimestamp,
  setDoc,
  updateDoc
} from "https://www.gstatic.com/firebasejs/11.0.1/firebase-firestore.js";
import {
  OPEN_LINK_PHONE_HASH,
  STANDARD_DEPARTMENTS,
  WEB_INVITE_BASE_URL,
  buildInvitationMessage,
  createId,
  escapeHtml,
  formatTimeShort,
  generateInviteToken,
  isPrimaryOwnerAccount,
  isValidHttpsUrl,
  maskPhone,
  normalizePhoneToE164,
  roleLabel,
  sha256Hex
} from "./firebase-loader.js";

export function populateDepartmentSelects(ids) {
  const optionsHtml = STANDARD_DEPARTMENTS
    .map((d) => `<option value="${escapeHtml(d)}">${escapeHtml(d)}</option>`)
    .join("");
  ids.forEach((id) => {
    const el = document.getElementById(id);
    if (el) el.innerHTML = optionsHtml;
  });
}

export function getEffectiveSharingMode(grp) {
  if (!grp) return "ALL_MEMBERS";
  if (["OWNER_ONLY", "OWNER_AND_ADMINS", "ALL_MEMBERS"].includes(grp.sharingPermission)) {
    return grp.sharingPermission;
  }
  return grp.adminOnlyMessaging === true ? "OWNER_AND_ADMINS" : "ALL_MEMBERS";
}

export function isGroupAdmin(grp, uid) {
  if (!grp || !uid) return false;
  const ownerUid = grp.adminUid || grp.groupOwnerId || "";
  const extra = [...(grp.additionalAdminUids || []), ...(grp.groupAdminIds || [])];
  return uid === ownerUid || extra.includes(uid);
}

export function renderAppDownloadCard(release) {
  const card = document.getElementById("webAppDownloadCard");
  const chip = document.getElementById("webReleaseChip");
  const desc = document.getElementById("webReleaseDesc");
  const apkLink = document.getElementById("webApkDownloadLink");
  const iosLink = document.getElementById("webIosDownloadLink");
  if (!card) return;

  const isIOS = /iphone|ipad|ipod/i.test(navigator.userAgent || "") ||
    (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
  const hasApk = release && isValidHttpsUrl(release.apkDownloadUrl);
  const hasIos = release && isValidHttpsUrl(release.iosDistributionUrl);

  card.classList.remove("hidden");
  if (isIOS) {
    apkLink.classList.add("hidden"); // Never offer APK on iOS
    if (hasIos) {
      chip.textContent = release.iosVersionName ? `iOS v${release.iosVersionName}` : "iOS Ready";
      chip.className = "chip chip-live";
      desc.textContent = "Use the official iOS TestFlight / App Store build (Android APKs cannot run on iPhone/iPad).";
      iosLink.href = release.iosDistributionUrl;
      iosLink.classList.remove("hidden");
    } else {
      chip.textContent = "iOS Pending";
      chip.className = "chip chip-idle";
      desc.textContent = "An iOS build link has not been published yet. Continue using the ELITE GUARD web app.";
      iosLink.classList.add("hidden");
    }
  } else {
    iosLink.classList.toggle("hidden", !hasIos);
    if (hasIos) iosLink.href = release.iosDistributionUrl;
    if (hasApk) {
      chip.textContent = release.versionName ? `v${release.versionName}` : "Latest APK";
      chip.className = "chip chip-live";
      desc.textContent = release.fileSizeLabel
        ? `Official verified HTTPS Android APK (${release.fileSizeLabel}).`
        : "Official verified HTTPS Android APK configured by the Owner.";
      apkLink.href = release.apkDownloadUrl;
      apkLink.classList.remove("hidden");
    } else {
      chip.textContent = "Awaiting URL";
      chip.className = "chip chip-amber";
      desc.textContent = "The Owner has not published an official HTTPS Android APK URL yet (Owner Portal → Invites & APK).";
      apkLink.classList.add("hidden");
    }
  }
}

export function renderGroupsAndAdminPortal(state, handlers) {
  const { currentUser, currentProfile, groups } = state;
  const groupsList = document.getElementById("groupsList");
  const createBtn = document.getElementById("toggleCreateGroupBtn");
  const adminList = document.getElementById("adminManagedGroupsList");
  const invGroupSelect = document.getElementById("invGroupSelect");
  const genInviteCard = document.getElementById("generateInviteCard");

  const isOwner = isPrimaryOwnerAccount(currentProfile);
  const canCreate = isOwner || currentProfile?.role === "FACULTY";
  createBtn?.classList.toggle("hidden", !canCreate);

  const manageable = groups.filter((g) => isGroupAdmin(g, currentUser?.uid));
  genInviteCard?.classList.toggle("hidden", manageable.length === 0);
  if (invGroupSelect) {
    const prev = invGroupSelect.value;
    invGroupSelect.innerHTML = manageable.length === 0
      ? `<option value="">No manageable groups</option>`
      : manageable.map((g) => `<option value="${escapeHtml(g.id)}">${escapeHtml(g.name)}</option>`).join("");
    if (prev && manageable.some((g) => g.id === prev)) invGroupSelect.value = prev;
  }

  if (groupsList) {
    if (groups.length === 0) {
      groupsList.innerHTML = `<div class="card"><p class="muted-text">You are not a member of any private groups yet.</p></div>`;
    } else {
      groupsList.innerHTML = groups.map((g) => {
        const mode = getEffectiveSharingMode(g);
        const memberCount = (g.memberUids || []).length;
        const adminBadge = isGroupAdmin(g, currentUser?.uid) ? `<span class="chip chip-gold">Admin</span>` : `<span class="chip chip-idle">Member</span>`;
        const shareBadge = mode === "OWNER_ONLY"
          ? `<span class="chip chip-amber">Owner Only</span>`
          : (mode === "OWNER_AND_ADMINS" ? `<span class="chip chip-amber">Owner + Admins</span>` : `<span class="chip chip-live">All Members</span>`);
        return `
          <div class="list-card">
            <div class="row-between">
              <strong style="color:var(--gold-bright);">${escapeHtml(g.name)}</strong>
              <div class="row">${adminBadge}${shareBadge}</div>
            </div>
            <div class="muted-text">${escapeHtml(g.description || "Private group")} • ${escapeHtml(g.department || "")}</div>
            <div class="row-between" style="margin-top:4px;">
              <span class="muted-text">${memberCount} member(s)${g.archived ? " • Archived" : ""}</span>
              <button class="btn-secondary btn-sm" type="button" data-open-group-chat="${escapeHtml(g.id)}">Open Chat</button>
            </div>
          </div>
        `;
      }).join("");
      groupsList.querySelectorAll("[data-open-group-chat]").forEach((btn) => {
        btn.addEventListener("click", () => handlers.onOpenGroupChat(btn.dataset.openGroupChat));
      });
    }
  }

  if (adminList) {
    if (manageable.length === 0) {
      adminList.innerHTML = `<div class="card"><p class="muted-text">No groups are assigned for you to administer.</p></div>`;
    } else {
      adminList.innerHTML = manageable.map((g) => `
        <div class="list-card">
          <div class="row-between">
            <strong style="color:var(--gold-bright);">${escapeHtml(g.name)}</strong>
            <span class="chip chip-gold">${(g.memberUids || []).length} members</span>
          </div>
          <div class="muted-text">${escapeHtml(g.department || "")} • Sharing: ${escapeHtml(getEffectiveSharingMode(g))}</div>
          <div class="row" style="margin-top:4px;">
            <button class="btn-primary btn-sm" type="button" data-admin-open="${escapeHtml(g.id)}">Open Group Chat</button>
            <button class="btn-secondary btn-sm" type="button" data-admin-invite="${escapeHtml(g.id)}">Invite Members</button>
          </div>
        </div>
      `).join("");
      adminList.querySelectorAll("[data-admin-open]").forEach((btn) => {
        btn.addEventListener("click", () => handlers.onOpenGroupChat(btn.dataset.adminOpen));
      });
      adminList.querySelectorAll("[data-admin-invite]").forEach((btn) => {
        btn.addEventListener("click", () => handlers.onJumpToInviteForGroup(btn.dataset.adminInvite));
      });
    }
  }
}

export function renderDirectory(state, handlers) {
  const { directory, currentUser, dirSearch, dirDeptFilter } = state;
  const listEl = document.getElementById("directoryList");
  const countEl = document.getElementById("dirCountChip");
  const filtersEl = document.getElementById("dirDeptFilters");
  if (!listEl || !filtersEl) return;

  const filterNames = ["All", ...STANDARD_DEPARTMENTS];
  filtersEl.innerHTML = filterNames.map((name) => {
    const label = name === "All" ? "All" : (name.match(/\(([^)]+)\)/)?.[1] || name);
    return `<button class="pill-btn ${dirDeptFilter === name ? "active" : ""}" type="button" data-dept-filter="${escapeHtml(name)}">${escapeHtml(label)}</button>`;
  }).join("");
  filtersEl.querySelectorAll("[data-dept-filter]").forEach((btn) => {
    btn.addEventListener("click", () => handlers.onChangeDeptFilter(btn.dataset.deptFilter));
  });

  const q = String(dirSearch || "").trim().toLowerCase();
  const filtered = directory.filter((entry) => {
    if (entry.userId === currentUser?.uid) return false;
    if (dirDeptFilter !== "All" && entry.department !== dirDeptFilter) return false;
    if (!q) return true;
    return [entry.displayName, entry.registerNumber, entry.department]
      .some((v) => String(v || "").toLowerCase().includes(q));
  });

  if (countEl) countEl.textContent = `${filtered.length}`;
  if (filtered.length === 0) {
    listEl.innerHTML = `<p class="muted-text">No matching active contacts found.</p>`;
    return;
  }

  listEl.innerHTML = filtered.map((peer) => `
    <div class="list-card">
      <div class="row-between">
        <div>
          <strong style="color:var(--text);">${escapeHtml(peer.displayName)}</strong>
          <div class="muted-text">${escapeHtml(roleLabel(peer.role))} • ${escapeHtml(peer.department || "General")} • ${escapeHtml(peer.registerNumber || "")}</div>
        </div>
        <button class="btn-secondary btn-sm" type="button" data-start-dm="${escapeHtml(peer.userId)}">Chat</button>
      </div>
    </div>
  `).join("");
  listEl.querySelectorAll("[data-start-dm]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const target = filtered.find((p) => p.userId === btn.dataset.startDm);
      if (target) handlers.onStartDirectChat(target);
    });
  });
}

export function renderOwnerPortal(state, handlers) {
  const { allUsers, groups, invitations, invitationUsages, latestRelease, systemSettings, currentUser } = state;
  const statsGrid = document.getElementById("ownerStatsGrid");
  const deptList = document.getElementById("ownerDeptStatsList");
  const usersList = document.getElementById("ownerUsersList");
  const invList = document.getElementById("ownerInvitationsList");
  const usageList = document.getElementById("ownerUsagesList");
  const lockBtn = document.getElementById("ownerEmergencyToggleBtn");

  if (lockBtn) {
    const locked = Boolean(systemSettings?.emergencyLockActive);
    lockBtn.textContent = locked ? "Disable Emergency Lock" : "Activate Emergency Lock";
    lockBtn.className = locked ? "btn-primary btn-sm" : "btn-danger btn-sm";
  }

  if (statsGrid) {
    const adminsCount = allUsers.filter((u) => u.role === "FACULTY").length;
    const activeCount = allUsers.filter((u) => u.status === "ACTIVE").length;
    const suspendedCount = allUsers.filter((u) => u.status === "SUSPENDED").length;
    statsGrid.innerHTML = [
      ["Total Users", allUsers.length],
      ["Administrators", adminsCount],
      ["Active", activeCount],
      ["Suspended", suspendedCount],
      ["My Groups", groups.length],
      ["Invitations", invitations.length]
    ].map(([label, val]) => `<div class="summary-tile"><span>${label}</span><strong>${val}</strong></div>`).join("");
  }

  if (deptList) {
    deptList.innerHTML = STANDARD_DEPARTMENTS.map((dept) => {
      const count = allUsers.filter((u) => u.department === dept).length;
      return `
        <div class="list-card" style="padding:10px 12px;">
          <div class="row-between">
            <span style="font-size:0.86rem;">${escapeHtml(dept)}</span>
            <span class="chip chip-gold">${count} user(s)</span>
          </div>
        </div>
      `;
    }).join("");
  }

  if (usersList) {
    usersList.innerHTML = allUsers.map((u) => {
      const isSelfOrOwner = u.userId === currentUser?.uid || u.role === "SUPER_ADMIN";
      const controls = isSelfOrOwner
        ? `<span class="chip chip-gold">${u.role === "SUPER_ADMIN" ? "Protected Owner" : "You"}</span>`
        : `
          <div class="row">
            <button class="btn-secondary btn-sm" type="button" data-gov-role="${escapeHtml(u.userId)}" data-next-role="${u.role === "FACULTY" ? "ACADEMIC_STUDENT" : "FACULTY"}">
              ${u.role === "FACULTY" ? "Set Student" : "Promote Admin"}
            </button>
            <button class="${u.status === "SUSPENDED" ? "btn-primary" : "btn-danger"} btn-sm" type="button" data-gov-status="${escapeHtml(u.userId)}" data-next-status="${u.status === "SUSPENDED" ? "ACTIVE" : "SUSPENDED"}">
              ${u.status === "SUSPENDED" ? "Restore" : "Suspend"}
            </button>
          </div>
        `;
      return `
        <div class="list-card">
          <div class="row-between">
            <div>
              <strong>${escapeHtml(u.displayName)}</strong>
              <div class="muted-text">${escapeHtml(u.email)} • ${escapeHtml(roleLabel(u.role))} • ${escapeHtml(u.status)}</div>
              <div class="muted-text">${escapeHtml(u.department || "")}</div>
            </div>
            ${controls}
          </div>
        </div>
      `;
    }).join("");

    usersList.querySelectorAll("[data-gov-role]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const user = allUsers.find((u) => u.userId === btn.dataset.govRole);
        if (user) handlers.onUpdateUserRole(user, btn.dataset.nextRole);
      });
    });
    usersList.querySelectorAll("[data-gov-status]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const user = allUsers.find((u) => u.userId === btn.dataset.govStatus);
        if (user) handlers.onUpdateUserStatus(user, btn.dataset.nextStatus);
      });
    });
  }

  // Prefill release form fields only if user isn't actively typing in them
  if (latestRelease) {
    const activeId = document.activeElement?.id || "";
    const setIfIdle = (id, val) => {
      const el = document.getElementById(id);
      if (el && activeId !== id) el.value = val ?? "";
    };
    setIfIdle("relVersionName", latestRelease.versionName || "1.0.0");
    setIfIdle("relVersionCode", latestRelease.versionCode || 1);
    setIfIdle("relApkUrl", latestRelease.apkDownloadUrl || "");
    setIfIdle("relFileSize", latestRelease.fileSizeLabel || "");
    setIfIdle("relIosVersion", latestRelease.iosVersionName || "");
    setIfIdle("relIosUrl", latestRelease.iosDistributionUrl || "");
    setIfIdle("relChecksum", latestRelease.sha256Checksum || "");
    setIfIdle("relNotes", latestRelease.releaseNotes || "");
  }

  if (invList) {
    if (invitations.length === 0) {
      invList.innerHTML = `<p class="muted-text">No invitations generated yet.</p>`;
    } else {
      invList.innerHTML = invitations.map((inv) => {
        const expired = inv.expiresAt && typeof inv.expiresAt.toMillis === "function" && inv.expiresAt.toMillis() < Date.now();
        const effStatus = inv.status === "PENDING" && expired ? "EXPIRED" : inv.status;
        const badgeClass = effStatus === "PENDING" ? "chip-amber" : (effStatus === "ACCEPTED" ? "chip-live" : "chip-warn");
        return `
          <div class="list-card">
            <div class="row-between">
              <strong>${escapeHtml(inv.groupName)}</strong>
              <span class="chip ${badgeClass}">${escapeHtml(effStatus)}</span>
            </div>
            <div class="muted-text">Ref: ${escapeHtml(inv.tokenPrefix)} • ${escapeHtml(inv.invitedContactName)} (${escapeHtml(inv.invitedPhoneMasked)})</div>
            <div class="muted-text">Uses: ${inv.useCount || 0} / ${inv.maxUses || 1} • Expires: ${formatTimeShort(inv.expiresAt)}</div>
            ${effStatus === "PENDING" ? `<button class="btn-danger btn-sm" style="align-self:flex-start;margin-top:4px;" type="button" data-revoke-inv="${escapeHtml(inv.id)}">Revoke Invitation</button>` : ""}
          </div>
        `;
      }).join("");
      invList.querySelectorAll("[data-revoke-inv]").forEach((btn) => {
        btn.addEventListener("click", () => handlers.onRevokeInvitation(btn.dataset.revokeInv));
      });
    }
  }

  if (usageList) {
    usageList.innerHTML = invitationUsages.length === 0
      ? `<p class="muted-text">No invitation redemptions recorded yet.</p>`
      : invitationUsages.map((u) => `
          <div class="list-card" style="padding:10px 12px;">
            <strong style="font-size:0.86rem;">${escapeHtml(u.userName)} joined ${escapeHtml(u.groupName)}</strong>
            <span class="muted-text">Phone: ${escapeHtml(u.phoneMasked)} • ${escapeHtml(u.platform || "ANDROID")} • ${formatTimeShort(u.usedAt)}</span>
          </div>
        `).join("");
  }
}

export function renderAlerts(notifications, onMarkRead) {
  const listEl = document.getElementById("alertsList");
  if (!listEl) return;
  if (notifications.length === 0) {
    listEl.innerHTML = `<p class="muted-text">No notifications yet.</p>`;
    return;
  }
  listEl.innerHTML = notifications.map((n) => `
    <div class="list-card" style="${n.read ? "" : "border-color:var(--gold-border);"}">
      <div class="row-between">
        <strong style="color:${n.read ? "var(--text)" : "var(--gold-bright)"};">${escapeHtml(n.title)}</strong>
        <span class="chip ${n.read ? "chip-idle" : "chip-amber"}">${n.read ? "Read" : "New"}</span>
      </div>
      <div class="muted-text">${escapeHtml(n.message)}</div>
      <div class="row-between">
        <span class="muted-text">${formatTimeShort(n.createdAt)}</span>
        ${n.read ? "" : `<button class="btn-secondary btn-sm" type="button" data-mark-read="${escapeHtml(n.id)}">Mark Read</button>`}
      </div>
    </div>
  `).join("");
  listEl.querySelectorAll("[data-mark-read]").forEach((btn) => {
    btn.addEventListener("click", () => onMarkRead(btn.dataset.markRead));
  });
}

export function renderProfile(profile) {
  if (!profile) return;
  document.getElementById("profileDisplayName").textContent = profile.displayName || "—";
  document.getElementById("profileEmail").textContent = profile.email || "";
  document.getElementById("profileRoleBadge").textContent = roleLabel(profile.role);
  document.getElementById("ownerProtectedBadge").classList.toggle("hidden", !isPrimaryOwnerAccount(profile));

  const setVal = (id, v) => { const el = document.getElementById(id); if (el) el.value = v || ""; };
  setVal("profNameInput", profile.displayName);
  setVal("profDesigInput", profile.designation);
  setVal("profDeptInput", profile.department || STANDARD_DEPARTMENTS[0]);
  setVal("profYearInput", profile.academicYear);
  setVal("profSectionInput", profile.section);
}

export async function createWebGroupInvitation({ db, currentUser, currentProfile, group, contactName, rawPhone, expiryHours, maxUses, phoneRestricted, latestRelease }) {
  let phoneHash = OPEN_LINK_PHONE_HASH;
  let phoneMasked = "Any verified phone";
  if (phoneRestricted) {
    const e164 = normalizePhoneToE164(rawPhone);
    if (!e164) throw new Error("Enter a valid phone number (with country code, e.g. +919876543210).");
    phoneHash = await sha256Hex(`eliteguard_phone:${e164}`);
    phoneMasked = maskPhone(e164);
  }
  const rawToken = generateInviteToken();
  const tokenHash = await sha256Hex(rawToken);
  const expiresAt = new Date(Date.now() + Number(expiryHours) * 3_600_000);
  await setDoc(doc(db, "group_invitations", tokenHash), {
    tokenHash,
    tokenPrefix: rawToken.slice(0, 6).toUpperCase(),
    groupId: group.id,
    groupName: group.name,
    invitedPhoneHash: phoneHash,
    invitedPhoneMasked: phoneMasked,
    invitedContactName: (contactName || (phoneRestricted ? "Invited Contact" : "Open Group Invite")).trim().slice(0, 80),
    invitedByUid: currentUser.uid,
    invitedByName: (currentProfile.displayName || "Admin").slice(0, 80),
    status: "PENDING",
    maxUses: Math.max(1, Math.min(50, Number(maxUses) || 1)),
    useCount: 0,
    phoneRestricted: Boolean(phoneRestricted),
    expiresAt,
    redeemedByUid: null,
    redeemedAt: null,
    revokedByUid: null,
    revokedAt: null,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  const inviteLink = `${WEB_INVITE_BASE_URL}?token=${encodeURIComponent(rawToken)}`;
  const apkUrl = latestRelease?.apkDownloadUrl || "";
  const iosUrl = latestRelease?.iosDistributionUrl || "";
  const message = buildInvitationMessage(inviteLink, apkUrl, iosUrl);
  return { inviteLink, apkUrl, message };
}

export async function createWebGroup({ db, currentUser, name, description, department, sharingPermission }) {
  const groupId = createId("grp");
  const cleanName = name.trim().slice(0, 80);
  const adminOnly = sharingPermission !== "ALL_MEMBERS";
  await setDoc(doc(db, "groups", groupId), {
    name: cleanName,
    description: description.trim().slice(0, 200),
    category: "DEPARTMENT",
    department,
    adminUid: currentUser.uid,
    groupOwnerId: currentUser.uid,
    additionalAdminUids: [],
    groupAdminIds: [],
    memberUids: [currentUser.uid],
    blockedMemberUids: [],
    restrictedOnly: true,
    adminOnlyMessaging: adminOnly,
    sharingPermission,
    archived: false,
    isPrivateInviteOnly: true,
    allowAttachments: true,
    allowDocumentSharing: true,
    restrictForwarding: true,
    mutedByUids: [],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  await setDoc(doc(db, "conversations", `conv_${groupId}`), {
    type: "GROUP",
    title: cleanName,
    groupId,
    participantUids: [currentUser.uid],
    pinnedByUids: [],
    archivedByUids: [],
    mutedByUids: [],
    typingUids: [],
    lastMessagePreview: "Group created on ELITE GUARD Web",
    lastMessageSenderId: currentUser.uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  return groupId;
}

export async function publishWebAppRelease({ db, currentUser, currentProfile, data }) {
  const apkUrl = data.apkUrl.trim();
  const iosUrl = data.iosUrl.trim();
  if (apkUrl && !isValidHttpsUrl(apkUrl)) throw new Error("Android APK URL must be a valid https:// URL.");
  if (iosUrl && !isValidHttpsUrl(iosUrl)) throw new Error("iOS URL must be a valid https:// URL.");
  await setDoc(doc(db, "app_releases", "latest"), {
    appName: "Elite Guard",
    versionName: data.versionName.trim().slice(0, 40),
    versionCode: Math.max(1, parseInt(data.versionCode, 10) || 1),
    apkDownloadUrl: apkUrl,
    fileSizeLabel: data.fileSize.trim().slice(0, 40),
    releaseNotes: data.notes.trim().slice(0, 1000),
    sha256Checksum: data.checksum.trim().slice(0, 128),
    iosDistributionUrl: iosUrl,
    iosVersionName: data.iosVersion.trim().slice(0, 40),
    updatedByUid: currentUser.uid,
    updatedByName: (currentProfile.displayName || "Primary Owner").slice(0, 80),
    updatedAt: serverTimestamp()
  });
}

export async function updateSafeProfile({ db, currentUser, currentProfile, fields }) {
  const cleanName = fields.displayName.trim().slice(0, 80) || currentProfile.displayName;
  const cleanDesig = fields.designation.trim().slice(0, 60);
  const cleanDept = fields.department;
  const cleanYear = fields.academicYear.trim().slice(0, 30);
  const cleanSection = fields.section.trim().slice(0, 20);
  await updateDoc(doc(db, "users", currentUser.uid), {
    displayName: cleanName,
    designation: cleanDesig,
    department: cleanDept,
    academicYear: cleanYear,
    section: cleanSection,
    updatedAt: serverTimestamp()
  });
  await updateDoc(doc(db, "directory", currentUser.uid), {
    displayName: cleanName,
    designation: cleanDesig,
    department: cleanDept,
    academicYear: cleanYear,
    updatedAt: serverTimestamp()
  }).catch(() => {});
}

export async function ensureDirectConversation({ db, currentUser, peer }) {
  const ids = [currentUser.uid, peer.userId].sort();
  const convId = `dm_${ids[0]}_${ids[1]}`.slice(0, 128);
  await setDoc(doc(db, "conversations", convId), {
    type: "DIRECT",
    title: peer.displayName,
    participantUids: ids,
    pinnedByUids: [],
    archivedByUids: [],
    mutedByUids: [],
    typingUids: [],
    lastMessagePreview: "Direct chat started",
    lastMessageSenderId: currentUser.uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  }, { merge: true }).catch(() => {});
  return { id: convId, type: "DIRECT", title: peer.displayName, participantUids: ids };
}

export async function markNotificationRead(db, notifId) {
  await updateDoc(doc(db, "notifications", notifId), { read: true });
}

export async function listPendingCollectionRef(db, name) {
  return collection(db, name);
}
