const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const nodeCrypto = require("node:crypto");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_001";
const FACULTY_UID = "faculty_001";
const OTHER_FACULTY_UID = "faculty_002";
const ELITE_UID = "elite_001";
const ACADEMIC_UID = "acad_001";
const SUSPENDED_UID = "susp_001";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      const now = new Date(Date.now() - 5000);
      const users = [
        { uid: ADMIN_UID, name: "Super Admin", email: "pungudiselvam@gmail.com", role: "SUPER_ADMIN", status: "ACTIVE", reg: "ADM001", dept: "Administration" },
        { uid: FACULTY_UID, name: "Dr. Alan Turing", email: "turing@college.edu", role: "FACULTY", status: "ACTIVE", reg: "FAC101", dept: "Computer Science" },
        { uid: OTHER_FACULTY_UID, name: "Dr. Grace Hopper", email: "hopper@college.edu", role: "FACULTY", status: "ACTIVE", reg: "FAC102", dept: "Mathematics" },
        { uid: ELITE_UID, name: "Maya Lin", email: "maya@college.edu", role: "ELITE_STUDENT", status: "ACTIVE", reg: "CS2026E01", dept: "Computer Science" },
        { uid: ACADEMIC_UID, name: "Rahul Verma", email: "rahul@college.edu", role: "ACADEMIC_STUDENT", status: "ACTIVE", reg: "CS2026A12", dept: "Computer Science" },
        { uid: SUSPENDED_UID, name: "Suspended User", email: "susp@college.edu", role: "ELITE_STUDENT", status: "SUSPENDED", reg: "CS2026S99", dept: "Computer Science" },
      ];
      for (const u of users) {
        await db.collection("users").doc(u.uid).set({
          userId: u.uid,
          displayName: u.name,
          email: u.email,
          registerNumber: u.reg,
          department: u.dept,
          academicYear: "III Year",
          role: u.role,
          status: u.status,
          createdAt: now,
          updatedAt: now,
        });
        await db.collection("roles").doc(u.uid).set({
          userId: u.uid,
          role: u.role,
          department: u.dept,
          assignedBy: ADMIN_UID,
          updatedAt: now,
        });
      }
      await db.collection("system_settings").doc("global").set({
        emergencyLockActive: false,
        emergencyLockReason: "",
        sessionTimeoutMinutes: 15,
        updatedAt: now,
      });
    });
  }
});

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ELITE_UID).get());
  await assertFails(unauth.collection("papers").doc("paper_1").get());
  await assertFails(unauth.collection("paper_contents").doc("paper_1").get());
  await assertFails(unauth.collection("security_events").get());
});

test("TEST 1 & 5 & 6: Academic Student denied access to ELITE_RESTRICTED paper & paper_contents", async () => {
  const past = new Date(Date.now() - 5000);
  const future = new Date(Date.now() + 3600000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("papers").doc("paper_elite_1").set({
      title: "CS401 Cryptography Final",
      subjectName: "Applied Cryptography",
      subjectCode: "CS401",
      department: "Computer Science",
      academicYear: "III Year",
      semester: "Sem 6",
      examType: "End Semester",
      confidentialityLevel: "ELITE_RESTRICTED",
      authorizedUids: [FACULTY_UID, ELITE_UID],
      facultyId: FACULTY_UID,
      facultyName: "Dr. Alan Turing",
      status: "ACTIVE",
      malwareScanStatus: "VERIFIED_CLEAN",
      expiresAt: future,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("paper_contents").doc("paper_elite_1").set({
      paperId: "paper_elite_1",
      facultyId: FACULTY_UID,
      authorizedUids: [FACULTY_UID, ELITE_UID],
      confidentialityLevel: "ELITE_RESTRICTED",
      structuredText: "Q1. Prove RSA correctness...",
      createdAt: past,
    });
  });

  const acadDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();
  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();

  // Academic student cannot read paper or paper_contents (even guessing paperId)
  await assertFails(acadDb.collection("papers").doc("paper_elite_1").get());
  await assertFails(acadDb.collection("paper_contents").doc("paper_elite_1").get());
  await assertFails(acadDb.collection("paper_contents").get());

  // Authorized Elite student CAN read paper & paper_contents
  await assertSucceeds(eliteDb.collection("papers").doc("paper_elite_1").get());
  await assertSucceeds(eliteDb.collection("paper_contents").doc("paper_elite_1").get());
});

test("TEST 3 & 4: Student cannot attach or forward PAPER_CARD in messaging", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("conversations").doc("conv_1").set({
      type: "DIRECT",
      title: "Maya & Rahul",
      participantUids: [ELITE_UID, ACADEMIC_UID],
      createdAt: past,
      updatedAt: past,
    });
  });

  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();

  // Normal E2EE text message succeeds
  await assertSucceeds(
    eliteDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_ok").set({
      conversationId: "conv_1",
      senderId: ELITE_UID,
      senderName: "Maya Lin",
      participantUids: [ELITE_UID, ACADEMIC_UID],
      messageType: "E2EE_TEXT",
      ciphertext: "base64ciphertext==",
      iv: "base64iv==",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Forwarding restricted PAPER_CARD as student is BLOCKED by rules
  await assertFails(
    eliteDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_leak").set({
      conversationId: "conv_1",
      senderId: ELITE_UID,
      senderName: "Maya Lin",
      participantUids: [ELITE_UID, ACADEMIC_UID],
      messageType: "PAPER_CARD",
      ciphertext: "CS401 Final",
      paperId: "paper_elite_1",
      paperTitle: "CS401 Final",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("TEST 7 & 8: Super Admin cannot upload question papers; Faculty cannot read other faculty unauthorized papers", async () => {
  const past = new Date(Date.now() - 5000);
  const future = new Date(Date.now() + 3600000);

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: "pungudiselvam@gmail.com", email_verified: true }).firestore();
  await assertFails(
    adminDb.collection("papers").doc("paper_admin").set({
      title: "Admin Attempt",
      subjectName: "Sec",
      subjectCode: "SEC1",
      department: "Administration",
      academicYear: "I Year",
      semester: "Sem 1",
      examType: "Quiz",
      confidentialityLevel: "ELITE_RESTRICTED",
      authorizedUids: [ADMIN_UID],
      facultyId: ADMIN_UID,
      facultyName: "Super Admin",
      status: "ACTIVE",
      malwareScanStatus: "VERIFIED_CLEAN",
      expiresAt: future,
      createdAt: past,
      updatedAt: past,
    })
  );

  const facultyDb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  await assertSucceeds(
    facultyDb.collection("papers").doc("paper_fac_1").set({
      title: "Faculty Paper",
      subjectName: "Algorithms",
      subjectCode: "CS302",
      department: "Computer Science",
      academicYear: "II Year",
      semester: "Sem 4",
      examType: "Midterm",
      confidentialityLevel: "ELITE_RESTRICTED",
      authorizedUids: [FACULTY_UID, ELITE_UID],
      facultyId: FACULTY_UID,
      facultyName: "Dr. Alan Turing",
      status: "ACTIVE",
      malwareScanStatus: "VERIFIED_CLEAN",
      expiresAt: future,
      createdAt: past,
      updatedAt: past,
    })
  );

  const otherFacultyDb = testEnv.authenticatedContext(OTHER_FACULTY_UID).firestore();
  await assertFails(otherFacultyDb.collection("papers").doc("paper_fac_1").get());
});

test("TEST 9 & 10 & 11: Suspended student, expired paper, and Emergency Lock block paper_contents & viewing_sessions", async () => {
  const past = new Date(Date.now() - 10000);
  const expired = new Date(Date.now() - 1000);
  const future = new Date(Date.now() + 3600000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("papers").doc("paper_expired").set({
      title: "Expired Paper",
      subjectName: "Networks",
      subjectCode: "CS305",
      department: "Computer Science",
      academicYear: "III Year",
      semester: "Sem 5",
      examType: "Midterm",
      confidentialityLevel: "ELITE_RESTRICTED",
      authorizedUids: [FACULTY_UID, ELITE_UID, SUSPENDED_UID],
      facultyId: FACULTY_UID,
      facultyName: "Dr. Alan Turing",
      status: "ACTIVE",
      malwareScanStatus: "VERIFIED_CLEAN",
      expiresAt: expired,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("paper_contents").doc("paper_expired").set({
      paperId: "paper_expired",
      facultyId: FACULTY_UID,
      authorizedUids: [FACULTY_UID, ELITE_UID, SUSPENDED_UID],
      confidentialityLevel: "ELITE_RESTRICTED",
      structuredText: "Expired content",
      createdAt: past,
    });
    await db.collection("papers").doc("paper_live").set({
      title: "Live Paper",
      subjectName: "AI Security",
      subjectCode: "CS410",
      department: "Computer Science",
      academicYear: "III Year",
      semester: "Sem 6",
      examType: "Final",
      confidentialityLevel: "ELITE_RESTRICTED",
      authorizedUids: [FACULTY_UID, ELITE_UID, SUSPENDED_UID],
      facultyId: FACULTY_UID,
      facultyName: "Dr. Alan Turing",
      status: "ACTIVE",
      malwareScanStatus: "VERIFIED_CLEAN",
      expiresAt: future,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("paper_contents").doc("paper_live").set({
      paperId: "paper_live",
      facultyId: FACULTY_UID,
      authorizedUids: [FACULTY_UID, ELITE_UID, SUSPENDED_UID],
      confidentialityLevel: "ELITE_RESTRICTED",
      structuredText: "Live content",
      createdAt: past,
    });
  });

  const suspDb = testEnv.authenticatedContext(SUSPENDED_UID).firestore();
  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: "pungudiselvam@gmail.com", email_verified: true }).firestore();

  // TEST 9: Suspended student denied
  await assertFails(suspDb.collection("paper_contents").doc("paper_live").get());

  // TEST 10: Expired paper denied
  await assertFails(eliteDb.collection("paper_contents").doc("paper_expired").get());

  // TEST 11: Emergency Lock blocks live paper_contents & viewing_sessions immediately
  await assertSucceeds(eliteDb.collection("paper_contents").doc("paper_live").get());
  await assertSucceeds(
    adminDb.collection("system_settings").doc("global").update({
      emergencyLockActive: true,
      emergencyLockReason: "Suspected leak containment",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(eliteDb.collection("paper_contents").doc("paper_live").get());
  await assertFails(
    eliteDb.collection("viewing_sessions").doc("sess_1").set({
      paperId: "paper_live",
      paperTitle: "Live Paper",
      userId: ELITE_UID,
      userName: "Maya Lin",
      registerNumber: "CS2026E01",
      department: "Computer Science",
      status: "ACTIVE",
      expiresAt: future,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("TEST 12: Student cannot modify their own role or tamper with audit_logs / security_events", async () => {
  const past = new Date(Date.now() - 5000);
  const acadDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();

  // Cannot escalate role on /users or /roles
  await assertFails(
    acadDb.collection("users").doc(ACADEMIC_UID).update({
      role: "FACULTY",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    acadDb.collection("roles").doc(ACADEMIC_UID).set({
      userId: ACADEMIC_UID,
      role: "SUPER_ADMIN",
      assignedBy: ACADEMIC_UID,
      updatedAt: past,
    })
  );

  // Self-registration as new student can activate immediately as ACADEMIC_STUDENT but CANNOT escalate to FACULTY or SUPER_ADMIN
  const newStudentDb = testEnv.authenticatedContext("new_stud_99").firestore();
  await assertFails(
    newStudentDb.collection("users").doc("new_stud_99").set({
      userId: "new_stud_99",
      displayName: "Sneaky Student",
      email: "sneaky@college.edu",
      registerNumber: "CS999",
      department: "Computer Science",
      role: "FACULTY",
      status: "ACTIVE",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    newStudentDb.collection("users").doc("new_stud_99").set({
      userId: "new_stud_99",
      displayName: "Valid Student",
      email: "valid@college.edu",
      registerNumber: "CS100",
      department: "Computer Science",
      role: "ACADEMIC_STUDENT",
      status: "ACTIVE",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Cannot tamper with security_events or audit_logs
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("security_events").doc("evt_1").set({
      studentId: ELITE_UID,
      studentName: "Maya Lin",
      registerNumber: "CS2026E01",
      paperId: "paper_1",
      paperTitle: "Paper 1",
      attemptedAction: "FORWARD_ATTEMPT",
      result: "BLOCKED",
      severity: "HIGH",
      classification: "BLOCKED_ATTEMPT",
      reasonForRejection: "Restricted document",
      responsibleFacultyId: FACULTY_UID,
      createdAt: past,
    });
  });
  await assertFails(acadDb.collection("security_events").doc("evt_1").get());
  await assertFails(acadDb.collection("security_events").doc("evt_1").delete());
});

test("TEST 13 & 14: Per-recipient Shield Track record & individual revocation enforcement", async () => {
  const past = new Date(Date.now() - 10000);
  const future = new Date(Date.now() + 3600000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("papers").doc("paper_shield_1").set({
      title: "Physics Internal Exam",
      subjectName: "Quantum Physics",
      subjectCode: "EP2026",
      department: "Computer Science",
      academicYear: "III Year",
      semester: "Sem 6",
      examType: "Internal",
      confidentialityLevel: "ELITE_RESTRICTED",
      authorizedUids: [FACULTY_UID, ELITE_UID],
      facultyId: FACULTY_UID,
      facultyName: "Dr. Alan Turing",
      status: "ACTIVE",
      malwareScanStatus: "VERIFIED_CLEAN",
      expiresAt: future,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("paper_contents").doc("paper_shield_1").set({
      paperId: "paper_shield_1",
      facultyId: FACULTY_UID,
      authorizedUids: [FACULTY_UID, ELITE_UID],
      confidentialityLevel: "ELITE_RESTRICTED",
      structuredText: "Q1. State Heisenberg Uncertainty Principle.",
      createdAt: past,
    });
  });

  const facultyDb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();
  const acadDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();
  const trackingId = `paper_shield_1_${ELITE_UID}`;

  // Faculty creates individual recipient tracking record
  await assertSucceeds(
    facultyDb.collection("recipient_tracking").doc(trackingId).set({
      paperId: "paper_shield_1",
      paperTitle: "Physics Internal Exam",
      facultyId: FACULTY_UID,
      studentId: ELITE_UID,
      studentName: "Maya Lin",
      registerNumber: "CS2026E01",
      department: "Computer Science",
      academicYear: "III Year",
      assignedGroups: ["Elite Group"],
      sentStatus: "SENT",
      deliveryStatus: "DELIVERED",
      readStatus: "UNSEEN",
      firstViewedAt: null,
      lastViewedAt: null,
      totalViewCount: 0,
      totalViewingDurationSeconds: 0,
      screenshotDetectedCount: 0,
      screenshotBlockedObservableCount: 0,
      captureProtectionState: "SCREENSHOT_BLOCKED",
      blockedShareAttempts: 0,
      blockedDownloadAttempts: 0,
      accessRevoked: false,
      sessionExpiresAt: future,
      lastSessionId: null,
      lastDeviceInfo: null,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Unrelated student cannot read or forge another recipient's tracking record
  await assertFails(acadDb.collection("recipient_tracking").doc(trackingId).get());
  await assertFails(
    acadDb.collection("recipient_tracking").doc(`paper_shield_1_${ACADEMIC_UID}`).set({
      paperId: "paper_shield_1",
      paperTitle: "Physics Internal Exam",
      facultyId: FACULTY_UID,
      studentId: ACADEMIC_UID,
      studentName: "Rahul Verma",
      registerNumber: "CS2026A12",
      sentStatus: "SENT",
      deliveryStatus: "DELIVERED",
      readStatus: "UNSEEN",
      totalViewCount: 0,
      totalViewingDurationSeconds: 0,
      screenshotDetectedCount: 0,
      blockedShareAttempts: 0,
      blockedDownloadAttempts: 0,
      accessRevoked: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Student updates own monotonic viewing count
  await assertSucceeds(
    eliteDb.collection("recipient_tracking").doc(trackingId).update({
      readStatus: "SEEN",
      totalViewCount: 1,
      totalViewingDurationSeconds: 120,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Student cannot decrement view count
  await assertFails(
    eliteDb.collection("recipient_tracking").doc(trackingId).update({
      totalViewCount: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Faculty revokes this student's individual access
  await assertSucceeds(
    facultyDb.collection("recipient_tracking").doc(trackingId).update({
      accessRevoked: true,
      deliveryStatus: "REVOKED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Student CANNOT un-revoke themselves
  await assertFails(
    eliteDb.collection("recipient_tracking").doc(trackingId).update({
      accessRevoked: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Revoked student is denied paper_contents get and viewing_sessions create immediately at backend level
  await assertFails(eliteDb.collection("paper_contents").doc("paper_shield_1").get());
  await assertFails(
    eliteDb.collection("viewing_sessions").doc("sess_revoked").set({
      paperId: "paper_shield_1",
      paperTitle: "Physics Internal Exam",
      userId: ELITE_UID,
      userName: "Maya Lin",
      registerNumber: "CS2026E01",
      department: "Computer Science",
      status: "ACTIVE",
      expiresAt: future,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("TEST 15: Shield Track telemetry & security_events category logging", async () => {
  const past = new Date(Date.now() - 5000);
  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();

  await assertSucceeds(
    eliteDb.collection("paper_access").doc("acc_page_1").set({
      paperId: "paper_shield_1",
      paperTitle: "Physics Internal Exam",
      userId: ELITE_UID,
      userName: "Maya Lin",
      registerNumber: "CS2026E01",
      facultyId: FACULTY_UID,
      sessionId: "SES-12345",
      action: "PAGE_CHANGED",
      pageNumber: 2,
      totalPages: 5,
      durationSeconds: 35,
      accessStatus: "ACTIVE",
      deviceInfo: "Pixel 8",
      captureState: "SCREENSHOT_BLOCKED",
      createdAt: past,
    })
  );

  await assertSucceeds(
    eliteDb.collection("security_events").doc("evt_dl_1").set({
      studentId: ELITE_UID,
      studentName: "Maya Lin",
      registerNumber: "CS2026E01",
      paperId: "paper_shield_1",
      paperTitle: "Physics Internal Exam",
      attemptedAction: "DOWNLOAD_BUTTON_ATTEMPT",
      result: "BLOCKED",
      severity: "CRITICAL",
      classification: "BLOCKED_ATTEMPT",
      eventCategory: "DOWNLOAD_ATTEMPT",
      reasonForRejection: "Confidential PDF downloads blocked",
      responsibleFacultyId: FACULTY_UID,
      createdAt: past,
    })
  );
});

test("TEST 16: Admins-Only group messaging enforced in Firestore rules; unauthorized members blocked from posting or editing settings", async () => {
  const past = new Date(Date.now() - 5000);
  const facultyDb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();
  const acadDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();

  await assertSucceeds(
    facultyDb.collection("groups").doc("grp_admins_only").set({
      name: "Exam Announcements",
      description: "Official faculty notices",
      category: "ANNOUNCEMENTS",
      department: "Computer Science",
      adminUid: FACULTY_UID,
      additionalAdminUids: [],
      memberUids: [FACULTY_UID, ELITE_UID, ACADEMIC_UID],
      restrictedOnly: false,
      adminOnlyMessaging: true,
      allowAttachments: false,
      allowDocumentSharing: true,
      restrictForwarding: true,
      mutedByUids: [],
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    facultyDb.collection("conversations").doc("conv_grp_admins_only").set({
      type: "GROUP",
      title: "Exam Announcements",
      groupId: "grp_admins_only",
      participantUids: [FACULTY_UID, ELITE_UID, ACADEMIC_UID],
      pinnedByUids: [],
      archivedByUids: [],
      mutedByUids: [],
      typingUids: [],
      lastMessagePreview: "Admins-Only group",
      lastMessageSenderId: FACULTY_UID,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Ordinary members CANNOT send text messages when adminOnlyMessaging == true
  await assertFails(
    eliteDb.collection("conversations").doc("conv_grp_admins_only").collection("messages").doc("msg_member_try").set({
      conversationId: "conv_grp_admins_only",
      senderId: ELITE_UID,
      senderName: "Maya Lin",
      participantUids: [FACULTY_UID, ELITE_UID, ACADEMIC_UID],
      messageType: "E2EE_TEXT",
      ciphertext: "Hello",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Ordinary member CANNOT turn off adminOnlyMessaging
  await assertFails(
    acadDb.collection("groups").doc("grp_admins_only").update({
      adminOnlyMessaging: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Group Admin CAN send in Admins-Only group
  await assertSucceeds(
    facultyDb.collection("conversations").doc("conv_grp_admins_only").collection("messages").doc("msg_admin_ok").set({
      conversationId: "conv_grp_admins_only",
      senderId: FACULTY_UID,
      senderName: "Dr. Alan Turing",
      participantUids: [FACULTY_UID, ELITE_UID, ACADEMIC_UID],
      messageType: "E2EE_TEXT",
      ciphertext: "Exam Hall B-201 at 09:00",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("TEST 17: Multiple independent groups (16 groups) maintain strict message & membership isolation", async () => {
  const past = new Date(Date.now() - 5000);
  const facultyDb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();
  const acadDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();

  for (let i = 1; i <= 16; i++) {
    const gid = `grp_multi_${i}`;
    const members = i % 2 === 0 ? [FACULTY_UID, ELITE_UID] : [FACULTY_UID, ACADEMIC_UID];
    await assertSucceeds(
      facultyDb.collection("groups").doc(gid).set({
        name: `Department Group ${i}`,
        description: `Independent group #${i}`,
        category: "SUBJECT",
        department: "Computer Science",
        adminUid: FACULTY_UID,
        additionalAdminUids: [],
        memberUids: members,
        restrictedOnly: false,
        adminOnlyMessaging: false,
        allowAttachments: true,
        mutedByUids: [],
        createdAt: past,
        updatedAt: past,
      })
    );
    await assertSucceeds(
      facultyDb.collection("conversations").doc(`conv_${gid}`).set({
        type: "GROUP",
        title: `Department Group ${i}`,
        groupId: gid,
        participantUids: members,
        pinnedByUids: [],
        archivedByUids: [],
        mutedByUids: [],
        typingUids: [],
        lastMessagePreview: `Init ${i}`,
        lastMessageSenderId: FACULTY_UID,
        createdAt: past,
        updatedAt: past,
      })
    );
  }

  // ELITE_UID is member of group 2 (even), NOT group 1 (odd)
  await assertSucceeds(eliteDb.collection("groups").doc("grp_multi_2").get());
  await assertFails(eliteDb.collection("groups").doc("grp_multi_1").get());
  await assertFails(
    acadDb.collection("conversations").doc("conv_grp_multi_2").collection("messages").doc("msg_cross").set({
      conversationId: "conv_grp_multi_2",
      senderId: ACADEMIC_UID,
      senderName: "Rahul Verma",
      participantUids: [FACULTY_UID, ELITE_UID],
      messageType: "E2EE_TEXT",
      ciphertext: "Cross group leak",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("TEST 18: Message editing & read receipts rules work properly while preventing cross-sender edits", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("conversations").doc("conv_dm_edit").set({
      type: "DIRECT",
      title: "Maya & Rahul",
      participantUids: [ELITE_UID, ACADEMIC_UID],
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("conversations").doc("conv_dm_edit").collection("messages").doc("msg_e1").set({
      conversationId: "conv_dm_edit",
      senderId: ELITE_UID,
      senderName: "Maya Lin",
      participantUids: [ELITE_UID, ACADEMIC_UID],
      messageType: "E2EE_TEXT",
      ciphertext: "v1_cipher",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      readByUids: [ELITE_UID],
      createdAt: past,
      updatedAt: past,
    });
  });

  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();
  const acadDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();

  // Sender can edit own message
  await assertSucceeds(
    eliteDb.collection("conversations").doc("conv_dm_edit").collection("messages").doc("msg_e1").update({
      ciphertext: "v2_cipher",
      edited: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Recipient cannot overwrite sender's ciphertext
  await assertFails(
    acadDb.collection("conversations").doc("conv_dm_edit").collection("messages").doc("msg_e1").update({
      ciphertext: "tampered_cipher",
      edited: true,
      updatedAt: new Date(Date.now() - 800),
    })
  );
  // Recipient CAN update readByUids / deliveryStatus to READ
  await assertSucceeds(
    acadDb.collection("conversations").doc("conv_dm_edit").collection("messages").doc("msg_e1").update({
      readByUids: [ELITE_UID, ACADEMIC_UID],
      deliveryStatus: "READ",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("TEST 19: Section 12 normalized Shield Track collections enforce role & ownership checks", async () => {
  const past = new Date(Date.now() - 5000);
  const facultyDb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();
  const acadDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();

  await assertSucceeds(
    facultyDb.collection("paper_recipient_tracking").doc("p1_elite_001").set({
      paper_id: "p1",
      recipient_id: ELITE_UID,
      sender_id: FACULTY_UID,
      sent_at: past,
      delivered_at: past,
      first_viewed_at: null,
      last_viewed_at: null,
      view_count: 0,
      total_view_duration: 0,
      access_status: "DELIVERED",
      updated_at: past,
    })
  );
  await assertFails(acadDb.collection("paper_recipient_tracking").doc("p1_elite_001").get());
  await assertSucceeds(
    eliteDb.collection("document_security_events").doc("evt_sec12").set({
      paper_id: "p1",
      student_id: ELITE_UID,
      faculty_id: FACULTY_UID,
      event_type: "SCREENSHOT_DETECTED_PLATFORM_API",
      event_timestamp: past,
      session_id: "SES-1",
      device_type: "Pixel 8",
      event_result: "BLOCKED",
      blocking_reason: "Android 14 ScreenCaptureCallback fired",
      evidence_source: "Android 14+ ScreenCaptureCallback",
      verification_status: "VERIFIED_PLATFORM",
    })
  );
  await assertFails(acadDb.collection("document_security_events").doc("evt_sec12").get());
});

test("TEST 20: Suspended account cannot send messages or read conversations/messages", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("conversations").doc("conv_susp").set({
      type: "DIRECT",
      title: "Suspended & Faculty",
      participantUids: [FACULTY_UID, SUSPENDED_UID],
      createdAt: past,
      updatedAt: past,
    });
  });

  const suspDb = testEnv.authenticatedContext(SUSPENDED_UID).firestore();
  await assertFails(
    suspDb.collection("conversations").doc("conv_susp").collection("messages").doc("msg_susp").set({
      conversationId: "conv_susp",
      senderId: SUSPENDED_UID,
      senderName: "Suspended User",
      participantUids: [FACULTY_UID, SUSPENDED_UID],
      messageType: "E2EE_TEXT",
      ciphertext: "Should fail",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("TEST 21: Private group_members directory blocks unrelated faculty & non-admin members while allowing group admin and self", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("groups").doc("grp_private_dir").set({
      name: "CS Private Group",
      description: "Private roster",
      category: "ELITE_STUDENTS",
      department: "Computer Science",
      adminUid: FACULTY_UID,
      additionalAdminUids: [],
      memberUids: [FACULTY_UID, ELITE_UID, ACADEMIC_UID],
      restrictedOnly: true,
      adminOnlyMessaging: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("group_members").doc("grp_private_dir_elite_001").set({
      groupId: "grp_private_dir",
      userId: ELITE_UID,
      displayName: "Maya Lin",
      status: "APPROVED",
      approvedBy: FACULTY_UID,
      createdAt: past,
      updatedAt: past,
    });
  });

  const facultyDb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  const otherFacultyDb = testEnv.authenticatedContext(OTHER_FACULTY_UID).firestore();
  const acadDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();
  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();

  // Group admin and self can read membership
  await assertSucceeds(facultyDb.collection("group_members").doc("grp_private_dir_elite_001").get());
  await assertSucceeds(eliteDb.collection("group_members").doc("grp_private_dir_elite_001").get());

  // Other member and unrelated faculty CANNOT read another member's record or modify membership
  await assertFails(acadDb.collection("group_members").doc("grp_private_dir_elite_001").get());
  await assertFails(otherFacultyDb.collection("group_members").doc("grp_private_dir_elite_001").get());
  await assertFails(
    otherFacultyDb.collection("group_members").doc("grp_private_dir_acad_001").set({
      groupId: "grp_private_dir",
      userId: ACADEMIC_UID,
      displayName: "Rahul Verma",
      status: "APPROVED",
      approvedBy: OTHER_FACULTY_UID,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("TEST 22: Non-admin cannot edit/delete own legacy message in Admins-Only group and new eventCategory values pass rules", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("groups").doc("grp_ao_edit").set({
      name: "Notice Board",
      category: "ANNOUNCEMENTS",
      department: "Computer Science",
      adminUid: FACULTY_UID,
      additionalAdminUids: [],
      memberUids: [FACULTY_UID, ELITE_UID],
      restrictedOnly: false,
      adminOnlyMessaging: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("conversations").doc("conv_ao_edit").set({
      type: "GROUP",
      title: "Notice Board",
      groupId: "grp_ao_edit",
      participantUids: [FACULTY_UID, ELITE_UID],
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("conversations").doc("conv_ao_edit").collection("messages").doc("msg_legacy").set({
      conversationId: "conv_ao_edit",
      senderId: ELITE_UID,
      senderName: "Maya Lin",
      participantUids: [FACULTY_UID, ELITE_UID],
      messageType: "E2EE_TEXT",
      ciphertext: "Original message",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      readByUids: [ELITE_UID],
      createdAt: past,
      updatedAt: past,
    });
  });

  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();

  // Ordinary member cannot edit or delete content in an Admins-Only group
  await assertFails(
    eliteDb.collection("conversations").doc("conv_ao_edit").collection("messages").doc("msg_legacy").update({
      ciphertext: "Edited text",
      edited: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    eliteDb.collection("conversations").doc("conv_ao_edit").collection("messages").doc("msg_legacy").update({
      deleted: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ordinary member CAN still update readByUids/deliveryStatus/reactions
  await assertSucceeds(
    eliteDb.collection("conversations").doc("conv_ao_edit").collection("messages").doc("msg_legacy").update({
      readByUids: [ELITE_UID, FACULTY_UID],
      deliveryStatus: "READ",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Expanded eventCategory values are accepted alongside legacy values
  await assertSucceeds(
    eliteDb.collection("security_events").doc("evt_new_cat_1").set({
      studentId: ELITE_UID,
      studentName: "Maya Lin",
      registerNumber: "CS2026E01",
      paperId: "paper_shield_1",
      paperTitle: "Physics Internal Exam",
      attemptedAction: "UNAUTHORIZED_MESSAGE_ATTEMPT",
      result: "BLOCKED",
      severity: "MEDIUM",
      classification: "BLOCKED_ATTEMPT",
      eventCategory: "UNAUTHORIZED_MESSAGE_BLOCKED",
      reasonForRejection: "Group restricts messaging to authorized administrators",
      responsibleFacultyId: FACULTY_UID,
      createdAt: past,
    })
  );
});

test("TEST 16: Private group invitations, phone-verified single-use redemption, self-leave & block enforcement", async () => {
  const crypto = require("node:crypto");
  const sha256 = (s) => crypto.createHash("sha256").update(s, "utf8").digest("hex");

  const past = new Date(Date.now() - 10000);
  const future = new Date(Date.now() + 3600000);
  const expired = new Date(Date.now() - 1000);

  const invitedPhone = "+919876543210";
  const wrongPhone = "+919999999999";
  const invitedPhoneHash = sha256(`eliteguard_phone:${invitedPhone}`);
  const validTokenHash = sha256("super_secret_token_alpha_123456");
  const expiredTokenHash = sha256("super_secret_token_expired_123456");

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("groups").doc("grp_invite_1").set({
      name: "Elite Guard Private Squad",
      category: "ELITE_STUDENTS",
      department: "Computer Science",
      adminUid: FACULTY_UID,
      additionalAdminUids: [],
      memberUids: [FACULTY_UID],
      blockedMemberUids: ["blocked_user_1"],
      restrictedOnly: true,
      adminOnlyMessaging: true,
      isPrivateInviteOnly: true,
      requireApproval: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("conversations").doc("conv_grp_invite_1").set({
      type: "GROUP",
      title: "Elite Guard Private Squad",
      groupId: "grp_invite_1",
      participantUids: [FACULTY_UID],
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("group_invitations").doc(expiredTokenHash).set({
      tokenHash: expiredTokenHash,
      tokenPrefix: "EXPIRE",
      groupId: "grp_invite_1",
      groupName: "Elite Guard Private Squad",
      invitedPhoneHash,
      invitedPhoneMasked: "+91 •••• 3210",
      invitedContactName: "Invited User",
      invitedByUid: FACULTY_UID,
      invitedByName: "Dr. Alan Turing",
      status: "PENDING",
      expiresAt: expired,
      redeemedByUid: null,
      redeemedAt: null,
      createdAt: past,
      updatedAt: past,
    });
  });

  const facultyDb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  const acadDbNoPhone = testEnv.authenticatedContext(ACADEMIC_UID).firestore();
  const acadDbWrongPhone = testEnv.authenticatedContext(ACADEMIC_UID, { phone_number: wrongPhone }).firestore();
  const acadDbRightPhone = testEnv.authenticatedContext(ACADEMIC_UID, { phone_number: invitedPhone }).firestore();
  const blockedDb = testEnv.authenticatedContext("blocked_user_1", { phone_number: invitedPhone }).firestore();

  // Ordinary student CANNOT create invitations or list all invitations
  await assertFails(
    acadDbNoPhone.collection("group_invitations").doc(validTokenHash).set({
      tokenHash: validTokenHash,
      tokenPrefix: "AB12CD",
      groupId: "grp_invite_1",
      groupName: "Elite Guard Private Squad",
      invitedPhoneHash,
      invitedPhoneMasked: "+91 •••• 3210",
      invitedContactName: "Invited User",
      invitedByUid: ACADEMIC_UID,
      invitedByName: "Sneaky",
      status: "PENDING",
      expiresAt: future,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(acadDbNoPhone.collection("group_invitations").get());

  // Group admin CAN create a hashed single-use invitation
  await assertSucceeds(
    facultyDb.collection("group_invitations").doc(validTokenHash).set({
      tokenHash: validTokenHash,
      tokenPrefix: "AB12CD",
      groupId: "grp_invite_1",
      groupName: "Elite Guard Private Squad",
      invitedPhoneHash,
      invitedPhoneMasked: "+91 •••• 3210",
      invitedContactName: "Invited User",
      invitedByUid: FACULTY_UID,
      invitedByName: "Dr. Alan Turing",
      status: "PENDING",
      expiresAt: future,
      redeemedByUid: null,
      redeemedAt: null,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Guessing groupId without redeemed invitation proof CANNOT join group
  await assertFails(
    acadDbRightPhone.collection("groups").doc("grp_invite_1").update({
      memberUids: [FACULTY_UID, ACADEMIC_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Wrong phone number or missing phone claim CANNOT redeem invite
  await assertFails(
    acadDbNoPhone.collection("group_invitations").doc(validTokenHash).update({
      status: "ACCEPTED",
      redeemedByUid: ACADEMIC_UID,
      redeemedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    acadDbWrongPhone.collection("group_invitations").doc(validTokenHash).update({
      status: "ACCEPTED",
      redeemedByUid: ACADEMIC_UID,
      redeemedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Expired invite CANNOT be redeemed even with matching phone
  await assertFails(
    acadDbRightPhone.collection("group_invitations").doc(expiredTokenHash).update({
      status: "ACCEPTED",
      redeemedByUid: ACADEMIC_UID,
      redeemedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Matching verified phone CANNOT self-approve membership_request without proof doc
  await assertFails(
    acadDbRightPhone.collection("membership_requests").doc("req_spoof").set({
      groupId: "grp_invite_1",
      userId: ACADEMIC_UID,
      status: "APPROVED",
    })
  );

  // Phone verification update on users/{uid} requires matching phone_number auth claim
  await assertFails(
    acadDbNoPhone.collection("users").doc(ACADEMIC_UID).update({
      phoneE164: invitedPhone,
      phoneVerified: true,
      phoneVerifiedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    acadDbRightPhone.collection("users").doc(ACADEMIC_UID).update({
      phoneE164: invitedPhone,
      phoneVerified: true,
      phoneVerifiedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Matching verified phone CAN redeem valid invitation ONCE
  await assertSucceeds(
    acadDbRightPhone.collection("group_invitations").doc(validTokenHash).update({
      status: "ACCEPTED",
      redeemedByUid: ACADEMIC_UID,
      redeemedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Replay / second redemption of the SAME invite is DENIED
  await assertFails(
    acadDbRightPhone.collection("group_invitations").doc(validTokenHash).update({
      status: "ACCEPTED",
      redeemedByUid: ACADEMIC_UID,
      redeemedAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Redemption proof doc allows joining private group & paired conversation
  await assertSucceeds(
    acadDbRightPhone.collection("group_invites_redeemed").doc(`grp_invite_1_${ACADEMIC_UID}`).set({
      groupId: "grp_invite_1",
      userId: ACADEMIC_UID,
      tokenHash: validTokenHash,
      createdAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    acadDbRightPhone.collection("groups").doc("grp_invite_1").update({
      memberUids: [FACULTY_UID, ACADEMIC_UID],
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertSucceeds(
    acadDbRightPhone.collection("conversations").doc("conv_grp_invite_1").update({
      participantUids: [FACULTY_UID, ACADEMIC_UID],
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Blocked user CANNOT join even if they forge/obtain a proof doc
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("group_invites_redeemed").doc("grp_invite_1_blocked_user_1").set({
      groupId: "grp_invite_1",
      userId: "blocked_user_1",
      tokenHash: validTokenHash,
      createdAt: past,
    });
  });
  await assertFails(
    blockedDb.collection("groups").doc("grp_invite_1").update({
      memberUids: [FACULTY_UID, ACADEMIC_UID, "blocked_user_1"],
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Voluntary member leave (removing ONLY self) succeeds
  await assertSucceeds(
    acadDbRightPhone.collection("groups").doc("grp_invite_1").update({
      memberUids: [FACULTY_UID],
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertSucceeds(
    acadDbRightPhone.collection("conversations").doc("conv_grp_invite_1").update({
      participantUids: [FACULTY_UID],
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("TEST 17: Promoted Super Admin & non-Faculty co-admin can manage group membership and paired conversation without permission errors", async () => {
  const past = new Date(Date.now() - 10000);
  const future = new Date(Date.now() + 86400000);
  const promotedAdminUid = "promoted_super_admin_1";
  const coAdminUid = "elite_coadmin_1";
  const targetStudentUid = "student_target_1";
  const outsiderUid = "outsider_user_1";
  const groupId = "grp_coadmin_test";
  const convId = `conv_${groupId}`;
  const inviteHash = "b".repeat(64);
  const phoneHash = nodeCrypto.createHash("sha256").update("eliteguard_phone:+919900112233").digest("hex");

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("roles").doc(promotedAdminUid).set({
      userId: promotedAdminUid,
      role: "SUPER_ADMIN",
      updatedAt: past,
    });
    await db.collection("users").doc(promotedAdminUid).set({
      userId: promotedAdminUid,
      displayName: "Promoted Admin",
      email: "promoted@campus.edu",
      registerNumber: "ADM002",
      department: "Administration",
      role: "SUPER_ADMIN",
      status: "ACTIVE",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("roles").doc(coAdminUid).set({
      userId: coAdminUid,
      role: "ELITE_STUDENT",
      updatedAt: past,
    });
    await db.collection("users").doc(coAdminUid).set({
      userId: coAdminUid,
      displayName: "Co-Admin Student",
      email: "coadmin@campus.edu",
      registerNumber: "CS900",
      department: "Computer Science",
      role: "ELITE_STUDENT",
      status: "ACTIVE",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("groups").doc(groupId).set({
      name: "Co-Admin Squad",
      description: "Managed by group co-admin",
      category: "ELITE_STUDENTS",
      department: "Computer Science",
      adminUid: FACULTY_UID,
      additionalAdminUids: [coAdminUid],
      memberUids: [FACULTY_UID, coAdminUid],
      blockedMemberUids: [],
      restrictedOnly: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("conversations").doc(convId).set({
      type: "GROUP",
      title: "Co-Admin Squad",
      groupId,
      participantUids: [FACULTY_UID, coAdminUid],
      createdBy: FACULTY_UID,
      lastMessagePreview: "Ready",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("conversations").doc(convId).collection("messages").doc("msg_1").set({
      conversationId: convId,
      senderId: FACULTY_UID,
      senderName: "Dr. Alan Turing",
      senderRole: "FACULTY",
      messageType: "E2EE_TEXT",
      ciphertext: "Group-only secret",
      participantUids: [FACULTY_UID, coAdminUid],
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: past,
      updatedAt: past,
    });
  });

  const promotedDb = testEnv.authenticatedContext(promotedAdminUid).firestore();
  const coAdminDb = testEnv.authenticatedContext(coAdminUid).firestore();
  const outsiderDb = testEnv.authenticatedContext(outsiderUid).firestore();

  // Non-owner account with SUPER_ADMIN role string CANNOT claim primary Owner powers or list all groups/users/audit_logs
  await assertFails(promotedDb.collection("users").get());
  await assertFails(promotedDb.collection("groups").get());
  await assertFails(promotedDb.collection("notifications").get());
  await assertFails(promotedDb.collection("audit_logs").get());

  // Non-Faculty co-admin CAN add targetStudentUid to group, paired conversation, and group_members
  await assertSucceeds(
    coAdminDb.collection("groups").doc(groupId).update({
      memberUids: [FACULTY_UID, coAdminUid, targetStudentUid],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    coAdminDb.collection("conversations").doc(convId).update({
      participantUids: [FACULTY_UID, coAdminUid, targetStudentUid],
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertSucceeds(
    coAdminDb.collection("group_members").doc(`${groupId}_${targetStudentUid}`).set({
      groupId,
      userId: targetStudentUid,
      displayName: "Target Student",
      status: "APPROVED",
      approvedBy: coAdminUid,
      createdAt: new Date(Date.now() - 800),
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Co-admin can create and list scoped invitations (invitedByUid == coAdminUid)
  await assertSucceeds(
    coAdminDb.collection("group_invitations").doc(inviteHash).set({
      tokenHash: inviteHash,
      tokenPrefix: "BBBBBB",
      groupId,
      groupName: "Co-Admin Squad",
      invitedPhoneHash: phoneHash,
      invitedPhoneMasked: "+91 •••• 2233",
      invitedContactName: "Invited Peer",
      invitedByUid: coAdminUid,
      invitedByName: "Co-Admin Student",
      status: "PENDING",
      expiresAt: future,
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    coAdminDb.collection("group_invitations").where("invitedByUid", "==", coAdminUid).get()
  );

  // Non-member outsider CANNOT read group messages or add themselves
  await assertFails(outsiderDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").get());
  await assertFails(
    outsiderDb.collection("groups").doc(groupId).update({
      memberUids: [FACULTY_UID, coAdminUid, targetStudentUid, outsiderUid],
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("TEST 23: Final Master Update — Single Primary OWNER, Multiple Admins, Strict Group Privacy (Admin A / Admin B / Owner)", async () => {
  const past = new Date(Date.now() - 10000);
  const now = new Date(Date.now() - 2000);

  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "pungudiselvam@gmail.com",
    email_verified: true,
  }).firestore();
  const adminADb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  const adminBDb = testEnv.authenticatedContext(OTHER_FACULTY_UID).firestore();
  const studentDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();

  // 1. Primary OWNER can appoint multiple FACULTY Admins (and manage departments & global settings)
  await assertSucceeds(
    ownerDb.collection("roles").doc(ELITE_UID).set({
      userId: ELITE_UID,
      role: "FACULTY",
      department: "Artificial Intelligence and Mechine learning (AI & ME)",
      assignedBy: ADMIN_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("departments").doc("dept_ai_me").set({
      name: "Artificial Intelligence and Mechine learning (AI & ME)",
      code: "AI & ME",
      active: true,
      createdBy: ADMIN_UID,
      createdAt: past,
    })
  );
  await assertSucceeds(
    ownerDb.collection("system_settings").doc("global").update({
      sessionTimeoutMinutes: 30,
      updatedAt: now,
    })
  );

  // 2. Primary OWNER CANNOT appoint a second SUPER_ADMIN (only one primary OWNER allowed)
  await assertFails(
    ownerDb.collection("roles").doc(FACULTY_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: now,
    })
  );
  await assertFails(
    ownerDb.collection("users").doc(FACULTY_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: now,
    })
  );

  // 3. Appointed Admin (FACULTY) CANNOT edit roles, departments, or global settings
  await assertFails(
    adminADb.collection("roles").doc(ACADEMIC_UID).update({
      role: "FACULTY",
      updatedAt: now,
    })
  );
  await assertFails(
    adminADb.collection("departments").doc("dept_rogue").set({
      name: "Rogue Dept",
      code: "ROG",
      active: true,
      createdBy: FACULTY_UID,
      createdAt: past,
    })
  );
  await assertFails(
    adminADb.collection("system_settings").doc("global").update({
      sessionTimeoutMinutes: 5,
      updatedAt: now,
    })
  );

  // 4. Student CANNOT create groups or escalate roles
  await assertFails(
    studentDb.collection("groups").doc("grp_student_denied").set({
      name: "Unauthorized Student Group",
      description: "Should fail",
      category: "DEPARTMENT",
      department: "Computer Science and Engineering (CSE)",
      adminUid: ACADEMIC_UID,
      additionalAdminUids: [],
      memberUids: [ACADEMIC_UID],
      restrictedOnly: true,
      createdAt: past,
      updatedAt: now,
    })
  );

  // 5. Admin A creates Group Alpha; Admin B creates Group Beta
  await assertSucceeds(
    adminADb.collection("groups").doc("grp_alpha").set({
      name: "Group Alpha",
      description: "Admin A private group",
      category: "DEPARTMENT",
      department: "Computer Science and Engineering (CSE)",
      adminUid: FACULTY_UID,
      additionalAdminUids: [],
      memberUids: [FACULTY_UID, ACADEMIC_UID],
      restrictedOnly: true,
      createdAt: past,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminBDb.collection("groups").doc("grp_beta").set({
      name: "Group Beta",
      description: "Admin B private group",
      category: "DEPARTMENT",
      department: "Mechanical Engineering (ME)",
      adminUid: OTHER_FACULTY_UID,
      additionalAdminUids: [],
      memberUids: [OTHER_FACULTY_UID],
      restrictedOnly: true,
      createdAt: past,
      updatedAt: now,
    })
  );

  // 6. Strict cross-admin privacy: Admin A sees Alpha only; Admin B sees Beta only
  await assertSucceeds(adminADb.collection("groups").doc("grp_alpha").get());
  await assertFails(adminADb.collection("groups").doc("grp_beta").get());
  await assertFails(
    adminADb.collection("groups").doc("grp_beta").update({
      name: "Hijacked Beta",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(adminADb.collection("groups").doc("grp_beta").delete());

  await assertSucceeds(adminBDb.collection("groups").doc("grp_beta").get());
  await assertFails(adminBDb.collection("groups").doc("grp_alpha").get());

  // 7. STRICT OWNER PRIVACY: Primary OWNER CANNOT read, list all, edit, or delete Alpha or Beta before being added!
  await assertFails(ownerDb.collection("groups").get());
  await assertFails(ownerDb.collection("groups").doc("grp_alpha").get());
  await assertFails(ownerDb.collection("groups").doc("grp_beta").get());
  await assertFails(
    ownerDb.collection("groups").doc("grp_alpha").update({
      name: "Owner Override Denied",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(ownerDb.collection("groups").doc("grp_alpha").delete());

  // 8. After Admin A explicitly adds Primary OWNER as a member of Group Alpha:
  //    OWNER CAN read Group Alpha, still DENIED Group Beta, and still CANNOT edit Group Alpha unless made co-admin
  await assertSucceeds(
    adminADb.collection("groups").doc("grp_alpha").update({
      memberUids: [FACULTY_UID, ACADEMIC_UID, ADMIN_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(ownerDb.collection("groups").doc("grp_alpha").get());
  await assertFails(ownerDb.collection("groups").doc("grp_beta").get());
  await assertFails(
    ownerDb.collection("groups").doc("grp_alpha").update({
      name: "Member Only Cannot Edit",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertSucceeds(
    ownerDb.collection("groups").where("memberUids", "array-contains", ADMIN_UID).get()
  );
});

test("TEST 24: Group Creation, Owner Control, Protected Owner Profile Editing & 3-Tier Sharing Permissions", async () => {
  const past = new Date(Date.now() - 10000);
  const now = new Date(Date.now() - 2000);
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "pungudiselvam@gmail.com",
    email_verified: true,
  }).firestore();
  const adminADb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  const adminBDb = testEnv.authenticatedContext(OTHER_FACULTY_UID).firestore();
  const studentDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();
  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();

  // 1. Unauthorized members / ordinary admins CANNOT edit primary Owner's protected profile
  await assertFails(
    studentDb.collection("users").doc(ADMIN_UID).update({
      displayName: "Hacked Owner",
      updatedAt: now,
    })
  );
  await assertFails(
    adminADb.collection("users").doc(ADMIN_UID).update({
      department: "Fake Dept",
      designation: "Hijacked",
      updatedAt: now,
    })
  );

  // 2. Owner edits own protected profile and explicitly authorizes adminA (FACULTY_UID)
  await assertSucceeds(
    ownerDb.collection("users").doc(ADMIN_UID).update({
      designation: "Founder & Chief Guardian",
      profileEditAuthorizedUids: [FACULTY_UID],
      updatedAt: now,
    })
  );

  // Authorized adminA CAN edit safe profile fields of Owner, CANNOT modify role/status/authorizedList
  await assertSucceeds(
    adminADb.collection("users").doc(ADMIN_UID).update({
      designation: "Principal Security Guardian",
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertFails(
    adminADb.collection("users").doc(ADMIN_UID).update({
      profileEditAuthorizedUids: [FACULTY_UID, ACADEMIC_UID],
      updatedAt: new Date(Date.now() - 1400),
    })
  );
  await assertFails(
    adminBDb.collection("users").doc(ADMIN_UID).update({
      designation: "Unauthorized Admin Edit",
      updatedAt: new Date(Date.now() - 1300),
    })
  );

  // 3. Owner creates a group with OWNER_AND_ADMINS default sharing and appoints multiple Group Admins
  const manyAdmins = Array.from({ length: 25 }, (_, i) => `co_admin_${i}`);
  manyAdmins[0] = FACULTY_UID;
  await assertSucceeds(
    ownerDb.collection("groups").doc("grp_owner_ctrl").set({
      name: "Executive Vault",
      description: "Owner controlled channel",
      category: "ANNOUNCEMENTS",
      department: "Computer Science and Engineering (CSE)",
      adminUid: ADMIN_UID,
      groupOwnerId: ADMIN_UID,
      additionalAdminUids: manyAdmins,
      groupAdminIds: manyAdmins,
      memberUids: [ADMIN_UID, FACULTY_UID, ACADEMIC_UID, ELITE_UID, ...manyAdmins],
      restrictedOnly: true,
      adminOnlyMessaging: true,
      sharingPermission: "OWNER_AND_ADMINS",
      archived: false,
      createdAt: past,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("conversations").doc("conv_grp_owner_ctrl").set({
      type: "GROUP",
      title: "Executive Vault",
      groupId: "grp_owner_ctrl",
      participantUids: [ADMIN_UID, FACULTY_UID, ACADEMIC_UID, ELITE_UID, ...manyAdmins],
      createdAt: past,
      updatedAt: now,
    })
  );

  // 4. Group Admin CANNOT change Group Owner, remove Group Owner, archive, or delete the group
  await assertFails(
    adminADb.collection("groups").doc("grp_owner_ctrl").update({
      adminUid: FACULTY_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    adminADb.collection("groups").doc("grp_owner_ctrl").update({
      archived: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(adminADb.collection("groups").doc("grp_owner_ctrl").delete());

  // 5. OWNER_AND_ADMINS: Owner & Group Admin CAN share; normal member DENIED even via direct API write
  const allParts = [ADMIN_UID, FACULTY_UID, ACADEMIC_UID, ELITE_UID, ...manyAdmins];
  await assertSucceeds(
    ownerDb.collection("conversations").doc("conv_grp_owner_ctrl").collection("messages").doc("msg_owner_ok").set({
      conversationId: "conv_grp_owner_ctrl",
      senderId: ADMIN_UID,
      senderName: "Owner",
      participantUids: allParts,
      messageType: "E2EE_TEXT",
      ciphertext: "Official owner directive",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminADb.collection("conversations").doc("conv_grp_owner_ctrl").collection("messages").doc("msg_admin_ok").set({
      conversationId: "conv_grp_owner_ctrl",
      senderId: FACULTY_UID,
      senderName: "Admin A",
      participantUids: allParts,
      messageType: "E2EE_TEXT",
      ciphertext: "Admin announcement",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    studentDb.collection("conversations").doc("conv_grp_owner_ctrl").collection("messages").doc("msg_stud_blocked").set({
      conversationId: "conv_grp_owner_ctrl",
      senderId: ACADEMIC_UID,
      senderName: "Student",
      participantUids: allParts,
      messageType: "E2EE_TEXT",
      ciphertext: "Bypass attempt",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 6. Switch to OWNER_ONLY: even Group Admin is DENIED posting; only Group Owner can post!
  await assertSucceeds(
    ownerDb.collection("groups").doc("grp_owner_ctrl").update({
      sharingPermission: "OWNER_ONLY",
      adminOnlyMessaging: true,
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertFails(
    adminADb.collection("conversations").doc("conv_grp_owner_ctrl").collection("messages").doc("msg_admin_blocked").set({
      conversationId: "conv_grp_owner_ctrl",
      senderId: FACULTY_UID,
      senderName: "Admin A",
      participantUids: allParts,
      messageType: "E2EE_TEXT",
      ciphertext: "Admin blocked in owner-only",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("conversations").doc("conv_grp_owner_ctrl").collection("messages").doc("msg_owner_only_ok").set({
      conversationId: "conv_grp_owner_ctrl",
      senderId: ADMIN_UID,
      senderName: "Owner",
      participantUids: allParts,
      messageType: "E2EE_TEXT",
      ciphertext: "Owner-only notice",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 7. Switch to ALL_MEMBERS: normal member CAN now post!
  await assertSucceeds(
    ownerDb.collection("groups").doc("grp_owner_ctrl").update({
      sharingPermission: "ALL_MEMBERS",
      adminOnlyMessaging: false,
      updatedAt: new Date(Date.now() - 600),
    })
  );
  await assertSucceeds(
    eliteDb.collection("conversations").doc("conv_grp_owner_ctrl").collection("messages").doc("msg_all_ok").set({
      conversationId: "conv_grp_owner_ctrl",
      senderId: ELITE_UID,
      senderName: "Maya Lin",
      participantUids: allParts,
      messageType: "E2EE_TEXT",
      ciphertext: "Member discussion allowed",
      edited: false,
      deleted: false,
      deliveryStatus: "SENT",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 8. Group Owner CAN archive and permanently delete paired conversation + group
  await assertSucceeds(
    ownerDb.collection("groups").doc("grp_owner_ctrl").update({
      archived: true,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(ownerDb.collection("conversations").doc("conv_grp_owner_ctrl").delete());
  await assertSucceeds(ownerDb.collection("groups").doc("grp_owner_ctrl").delete());
});

test("TEST 25: Official app_releases/latest, multi-use open-link invitations, immutable invitation_usages & MEMBER-only join", async () => {
  const past = new Date(Date.now() - 10000);
  const now = new Date(Date.now() - 2000);
  const future = new Date(Date.now() + 86400000);
  const openPhoneHash = "0".repeat(64);
  const multiTokenHash = nodeCrypto.createHash("sha256").update("multi_use_open_invite_token_32bytes_ok").digest("hex");
  const revokeTokenHash = nodeCrypto.createHash("sha256").update("revoke_me_invite_token_32bytes_ok_01").digest("hex");

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "pungudiselvam@gmail.com",
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  const user1Db = testEnv.authenticatedContext(ELITE_UID, { phone_number: "+919876500001" }).firestore();
  const user2Db = testEnv.authenticatedContext(ACADEMIC_UID, { phone_number: "+919876500002" }).firestore();
  const userNoPhoneDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();
  const user3Uid = "third_verified_user";
  const user3Db = testEnv.authenticatedContext(user3Uid, { phone_number: "+919876500003" }).firestore();

  // 1. Seed group & user3
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(user3Uid).set({
      userId: user3Uid,
      displayName: "Third User",
      email: "third@campus.edu",
      registerNumber: "CS303",
      department: "Computer Science and Engineering (CSE)",
      role: "ACADEMIC_STUDENT",
      status: "ACTIVE",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("roles").doc(user3Uid).set({
      userId: user3Uid,
      role: "ACADEMIC_STUDENT",
      updatedAt: past,
    });
    await db.collection("groups").doc("grp_smart_inv").set({
      name: "Smart Invite Squad",
      category: "ELITE_STUDENTS",
      department: "Computer Science and Engineering (CSE)",
      adminUid: FACULTY_UID,
      additionalAdminUids: [],
      memberUids: [FACULTY_UID],
      blockedMemberUids: [],
      restrictedOnly: true,
      adminOnlyMessaging: true,
      isPrivateInviteOnly: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("conversations").doc("conv_grp_smart_inv").set({
      type: "GROUP",
      title: "Smart Invite Squad",
      groupId: "grp_smart_inv",
      participantUids: [FACULTY_UID],
      createdAt: past,
      updatedAt: past,
    });
  });

  // 2. app_releases/latest security
  // Non-owner cannot publish release
  await assertFails(
    adminDb.collection("app_releases").doc("latest").set({
      appName: "Elite Guard",
      versionName: "1.2.0",
      versionCode: 2,
      apkDownloadUrl: "https://example.com/elite-guard-1.2.0.apk",
      updatedAt: now,
    })
  );
  // Owner CANNOT publish insecure http:// URL
  await assertFails(
    ownerDb.collection("app_releases").doc("latest").set({
      appName: "Elite Guard",
      versionName: "1.2.0",
      versionCode: 2,
      apkDownloadUrl: "http://insecure.example.com/app.apk",
      updatedAt: now,
    })
  );
  // Owner CAN publish valid HTTPS release
  await assertSucceeds(
    ownerDb.collection("app_releases").doc("latest").set({
      appName: "Elite Guard",
      versionName: "1.2.0",
      versionCode: 2,
      apkDownloadUrl: "https://github.com/org/elite-guard/releases/download/v1.2.0/elite-guard.apk",
      fileSizeLabel: "28 MB",
      releaseNotes: "Crown emblem and smart group invites.",
      iosDistributionUrl: "https://testflight.apple.com/join/eliteguard",
      iosVersionName: "1.2.0",
      updatedByUid: ADMIN_UID,
      updatedByName: "Primary Owner",
      updatedAt: now,
    })
  );
  // Public get on `latest` succeeds; list denied
  await assertSucceeds(unauthDb.collection("app_releases").doc("latest").get());
  await assertFails(unauthDb.collection("app_releases").get());

  // 3. Create multi-use open-link invite (maxUses: 2, phoneRestricted: false) & revocable invite
  await assertSucceeds(
    adminDb.collection("group_invitations").doc(multiTokenHash).set({
      tokenHash: multiTokenHash,
      tokenPrefix: "MULTI2",
      groupId: "grp_smart_inv",
      groupName: "Smart Invite Squad",
      invitedPhoneHash: openPhoneHash,
      invitedPhoneMasked: "Any verified phone",
      invitedContactName: "Open Group Invite",
      invitedByUid: FACULTY_UID,
      invitedByName: "Dr. Alan Turing",
      status: "PENDING",
      maxUses: 2,
      useCount: 0,
      phoneRestricted: false,
      expiresAt: future,
      redeemedByUid: null,
      redeemedAt: null,
      revokedByUid: null,
      revokedAt: null,
      createdAt: past,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("group_invitations").doc(revokeTokenHash).set({
      tokenHash: revokeTokenHash,
      tokenPrefix: "REVOK1",
      groupId: "grp_smart_inv",
      groupName: "Smart Invite Squad",
      invitedPhoneHash: openPhoneHash,
      invitedPhoneMasked: "Any verified phone",
      invitedContactName: "Revocable Invite",
      invitedByUid: FACULTY_UID,
      invitedByName: "Dr. Alan Turing",
      status: "PENDING",
      maxUses: 5,
      useCount: 0,
      phoneRestricted: false,
      expiresAt: future,
      redeemedByUid: null,
      redeemedAt: null,
      revokedByUid: null,
      revokedAt: null,
      createdAt: past,
      updatedAt: now,
    })
  );

  // 4. Forged invitation_usages WITHOUT redeeming invitation is DENIED
  await assertFails(
    user1Db.collection("invitation_usages").doc(`${multiTokenHash}_${ELITE_UID}`).set({
      tokenHash: multiTokenHash,
      groupId: "grp_smart_inv",
      groupName: "Smart Invite Squad",
      userId: ELITE_UID,
      userName: "Maya Lin",
      phoneMasked: "+91 •••• 0001",
      platform: "ANDROID",
      usedAt: now,
    })
  );

  // 5. Unverified phone user CANNOT redeem open-link invite
  await assertFails(
    userNoPhoneDb.collection("group_invitations").doc(multiTokenHash).update({
      status: "PENDING",
      useCount: 1,
      redeemedByUid: ACADEMIC_UID,
      redeemedAt: now,
      updatedAt: now,
    })
  );

  // 6. User 1 redeems use 1/2 -> status stays PENDING
  await assertSucceeds(
    user1Db.collection("group_invitations").doc(multiTokenHash).update({
      status: "PENDING",
      useCount: 1,
      redeemedByUid: ELITE_UID,
      redeemedAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    user1Db.collection("invitation_usages").doc(`${multiTokenHash}_${ELITE_UID}`).set({
      tokenHash: multiTokenHash,
      groupId: "grp_smart_inv",
      groupName: "Smart Invite Squad",
      userId: ELITE_UID,
      userName: "Maya Lin",
      phoneMasked: "+91 •••• 0001",
      platform: "ANDROID",
      usedAt: now,
    })
  );
  // invitation_usages is strictly immutable (update/delete denied)
  await assertFails(
    user1Db.collection("invitation_usages").doc(`${multiTokenHash}_${ELITE_UID}`).update({
      userName: "Tampered",
    })
  );
  await assertFails(
    user1Db.collection("invitation_usages").doc(`${multiTokenHash}_${ELITE_UID}`).delete()
  );

  // Duplicate redemption by User 1 is DENIED even though invite still has remaining uses
  await assertFails(
    user1Db.collection("group_invitations").doc(multiTokenHash).update({
      status: "ACCEPTED",
      useCount: 2,
      redeemedByUid: ELITE_UID,
      redeemedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Proof doc allows joining group_members with role MEMBER only (ADMIN denied!)
  await assertSucceeds(
    user1Db.collection("group_invites_redeemed").doc(`grp_smart_inv_${ELITE_UID}`).set({
      groupId: "grp_smart_inv",
      userId: ELITE_UID,
      tokenHash: multiTokenHash,
      createdAt: now,
    })
  );
  await assertFails(
    user1Db.collection("group_members").doc(`grp_smart_inv_${ELITE_UID}`).set({
      groupId: "grp_smart_inv",
      userId: ELITE_UID,
      displayName: "Maya Lin",
      role: "ADMIN",
      status: "APPROVED",
      approvedBy: FACULTY_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    user1Db.collection("group_members").doc(`grp_smart_inv_${ELITE_UID}`).set({
      groupId: "grp_smart_inv",
      userId: ELITE_UID,
      displayName: "Maya Lin",
      role: "MEMBER",
      status: "APPROVED",
      approvedBy: FACULTY_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 7. User 2 redeems use 2/2 -> transitions to ACCEPTED (exhausted)
  await assertSucceeds(
    user2Db.collection("group_invitations").doc(multiTokenHash).update({
      status: "ACCEPTED",
      useCount: 2,
      redeemedByUid: ACADEMIC_UID,
      redeemedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // User 3 CANNOT redeem exhausted invite
  await assertFails(
    user3Db.collection("group_invitations").doc(multiTokenHash).update({
      status: "ACCEPTED",
      useCount: 3,
      redeemedByUid: user3Uid,
      redeemedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 8. Owner can list all invitations & revoke pending invite; revoked invite cannot be redeemed
  await assertSucceeds(ownerDb.collection("group_invitations").get());
  await assertSucceeds(
    ownerDb.collection("group_invitations").doc(revokeTokenHash).update({
      status: "REVOKED",
      revokedByUid: ADMIN_UID,
      revokedAt: new Date(Date.now() - 800),
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertFails(
    user3Db.collection("group_invitations").doc(revokeTokenHash).update({
      status: "PENDING",
      useCount: 1,
      redeemedByUid: user3Uid,
      redeemedAt: new Date(Date.now() - 400),
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("TEST 26: Primary Owner transfer to tamizharasuselvaraj08@gmail.com preserves old owner safely and blocks unverified/unauthorized emails", async () => {
  const past = new Date(Date.now() - 10000);
  const now = new Date(Date.now() - 2000);
  const newOwnerUid = "new_owner_001";

  // Seed pre-existing regular user doc for new owner email (tests safe promotion of existing account)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(newOwnerUid).set({
      userId: newOwnerUid,
      displayName: "Tamizharasu",
      email: "tamizharasuselvaraj08@gmail.com",
      registerNumber: "EG-OWNER-02",
      department: "Computer Science and Engineering (CSE)",
      role: "ACADEMIC_STUDENT",
      status: "ACTIVE",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("directory").doc(newOwnerUid).set({
      userId: newOwnerUid,
      displayName: "Tamizharasu",
      registerNumber: "EG-OWNER-02",
      department: "Computer Science and Engineering (CSE)",
      role: "ACADEMIC_STUDENT",
      status: "ACTIVE",
      updatedAt: past,
    });
  });

  const newOwnerDb = testEnv.authenticatedContext(newOwnerUid, {
    email: "TamizharasuSelvaraj08@gmail.com",
    email_verified: true,
  }).firestore();
  const unverifiedNewOwnerDb = testEnv.authenticatedContext(newOwnerUid, {
    email: "tamizharasuselvaraj08@gmail.com",
    email_verified: false,
  }).firestore();
  const oldOwnerDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "pungudiselvam@gmail.com",
    email_verified: true,
  }).firestore();
  const randomDb = testEnv.authenticatedContext("random_001", {
    email: "attacker@gmail.com",
    email_verified: true,
  }).firestore();

  // 1. Unverified new owner email & random email CANNOT access Owner resources
  await assertFails(unverifiedNewOwnerDb.collection("users").get());
  await assertFails(randomDb.collection("users").get());

  // 2. Verified new owner CAN safely elevate their own existing account to SUPER_ADMIN
  await assertSucceeds(
    newOwnerDb.collection("users").doc(newOwnerUid).update({
      role: "SUPER_ADMIN",
      status: "ACTIVE",
      updatedAt: now,
    })
  );
  await assertSucceeds(
    newOwnerDb.collection("directory").doc(newOwnerUid).update({
      role: "SUPER_ADMIN",
      status: "ACTIVE",
      updatedAt: now,
    })
  );
  await assertSucceeds(
    newOwnerDb.collection("roles").doc(newOwnerUid).set({
      userId: newOwnerUid,
      role: "SUPER_ADMIN",
      department: "Computer Science and Engineering (CSE)",
      assignedBy: newOwnerUid,
      updatedAt: now,
    })
  );

  // 3. Verified new owner has full Owner governance permissions
  await assertSucceeds(newOwnerDb.collection("users").get());
  await assertSucceeds(
    newOwnerDb.collection("departments").doc("dept_owner_check").set({
      name: "Information Technology (IT)",
      code: "IT",
      active: true,
      createdBy: newOwnerUid,
      createdAt: past,
    })
  );
  await assertSucceeds(
    newOwnerDb.collection("system_settings").doc("global").update({
      sessionTimeoutMinutes: 25,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    newOwnerDb.collection("app_releases").doc("latest").set({
      appName: "Elite Guard",
      versionName: "1.2.1",
      versionCode: 3,
      apkDownloadUrl: "https://github.com/org/elite-guard/releases/download/v1.2.1/app.apk",
      updatedAt: now,
    })
  );

  // 4. Transition safety: old owner remains accessible until manual verification completes
  await assertSucceeds(oldOwnerDb.collection("users").get());

  // 5. Neither owner can overwrite/demote the other owner's SUPER_ADMIN account
  await assertFails(
    newOwnerDb.collection("users").doc(ADMIN_UID).update({
      role: "ACADEMIC_STUDENT",
      updatedAt: now,
    })
  );
  await assertFails(
    oldOwnerDb.collection("roles").doc(newOwnerUid).update({
      role: "FACULTY",
      updatedAt: now,
    })
  );
});

test("Chat Media & Voice Notes: allowlist, 4MB cap, no-forward, role-scoped policy toggle, and immutable audit", async () => {
  const past = new Date(Date.now() - 5000);
  const now = new Date();
  const convId = "conv_grp_media_1";
  const groupId = "grp_media_1";
  const mediaId = "med_valid_1";
  const outsiderUid = OTHER_FACULTY_UID;

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("groups").doc(groupId).set({
      name: "Universe",
      description: "Protected group",
      category: "CLASS_GROUP",
      department: "Computer Science and Engineering (CSE)",
      adminUid: FACULTY_UID,
      groupOwnerId: FACULTY_UID,
      adminUids: [FACULTY_UID],
      memberUids: [FACULTY_UID, ELITE_UID, ACADEMIC_UID],
      sharingPermission: "ALL_MEMBERS",
      adminOnlyMessaging: false,
      allowAttachments: true,
      allowDocumentSharing: true,
      restrictForwarding: true,
      archived: false,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("conversations").doc(convId).set({
      type: "GROUP",
      groupId,
      title: "Universe",
      participantUids: [FACULTY_UID, ELITE_UID, ACADEMIC_UID],
      createdAt: past,
      updatedAt: past,
    });
  });

  const eliteDb = testEnv.authenticatedContext(ELITE_UID).firestore();
  const acadDb = testEnv.authenticatedContext(ACADEMIC_UID).firestore();
  const facultyDb = testEnv.authenticatedContext(FACULTY_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(outsiderUid).firestore();

  const validMedia = {
    conversationId: convId,
    messageId: "msg_media_1",
    uploaderId: ELITE_UID,
    uploaderName: "Maya Lin",
    participantUids: [FACULTY_UID, ELITE_UID, ACADEMIC_UID],
    fileName: "notes.pdf",
    mimeType: "application/pdf",
    fileExtension: "pdf",
    fileCategory: "PDF",
    fileSizeBytes: 12000,
    chunkCount: 1,
    audioDurationMs: 0,
    allowDownload: false,
    forwardingRestricted: true,
    deleted: false,
    createdAt: past,
    updatedAt: now,
  };

  // 1. Authorized participant can upload valid media & chunk
  await assertSucceeds(eliteDb.collection("conversations").doc(convId).collection("media").doc(mediaId).set(validMedia));
  await assertSucceeds(
    eliteDb.collection("conversations").doc(convId).collection("media").doc(mediaId).collection("chunks").doc("0").set({
      index: 0,
      uploaderId: ELITE_UID,
      data: "JVBERi0xLjQK",
      createdAt: now,
    })
  );

  // 2. Non-participant cannot read or write media or chunks
  await assertFails(outsiderDb.collection("conversations").doc(convId).collection("media").doc(mediaId).get());
  await assertFails(outsiderDb.collection("conversations").doc(convId).collection("media").doc(mediaId).collection("chunks").doc("0").get());

  // 3. Dangerous executable (.apk / .exe) is rejected
  await assertFails(
    eliteDb.collection("conversations").doc(convId).collection("media").doc("med_bad_ext").set({
      ...validMedia,
      fileName: "malware.apk",
      fileExtension: "apk",
      mimeType: "application/vnd.android.package-archive",
    })
  );

  // 4. Oversized file (>4 MB) is rejected
  await assertFails(
    eliteDb.collection("conversations").doc(convId).collection("media").doc("med_too_big").set({
      ...validMedia,
      fileSizeBytes: 4194305,
    })
  );

  // 5. forwardingRestricted: false is rejected
  await assertFails(
    eliteDb.collection("conversations").doc(convId).collection("media").doc("med_fwd").set({
      ...validMedia,
      forwardingRestricted: false,
    })
  );

  // 6. Another normal member CANNOT toggle allowDownload; uploader & group admin CAN
  await assertFails(
    acadDb.collection("conversations").doc(convId).collection("media").doc(mediaId).update({
      allowDownload: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    facultyDb.collection("conversations").doc(convId).collection("media").doc(mediaId).update({
      allowDownload: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    eliteDb.collection("conversations").doc(convId).collection("media").doc(mediaId).update({
      allowDownload: false,
      updatedAt: now,
    })
  );

  // 7. media_audit is append-only / immutable
  const auditRef = acadDb.collection("conversations").doc(convId).collection("media_audit").doc("aud_1");
  await assertSucceeds(auditRef.set({
    conversationId: convId,
    mediaId,
    actorUid: ACADEMIC_UID,
    actorName: "Rahul Verma",
    action: "VIEWED",
    fileName: "notes.pdf",
    createdAt: now,
  }));
  await assertFails(auditRef.update({ action: "DOWNLOADED" }));
  await assertFails(facultyDb.collection("conversations").doc(convId).collection("media_audit").doc("aud_1").delete());
});





