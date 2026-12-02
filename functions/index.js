const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const admin = require("firebase-admin");

admin.initializeApp();

const db = admin.firestore();
const FIXED_STORE_ID = "mamo-main";
const ALLOWED_MEMBER_ROLES = new Set(["admin", "staff", "read_only"]);
const ALLOWED_MEMBER_STATUSES = new Set(["pending", "approved", "suspended", "rejected"]);

// Configured via `firebase functions:secrets:set OWNER_UID` (no private key or hardcoded UID in repo)
const OWNER_UID_SECRET = defineSecret("OWNER_UID");

function getConfiguredOwnerUid() {
  const raw = (OWNER_UID_SECRET.value() || process.env.OWNER_UID || "").trim();
  if (raw.length < 16 || raw === "YOUR_FIREBASE_OWNER_UID") {
    throw new HttpsError(
      "failed-precondition",
      "OWNER_UID is not configured on Firebase Functions. Owner actions are disabled."
    );
  }
  return raw;
}

function assertAuthenticated(request) {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }
  return request.auth;
}

async function assertSoleOwner(request) {
  const auth = assertAuthenticated(request);
  const ownerUid = getConfiguredOwnerUid();
  if (auth.uid !== ownerUid) {
    throw new HttpsError("permission-denied", "Only the configured store Owner can perform this action.");
  }
  const memberSnap = await db.doc(`stores/${FIXED_STORE_ID}/members/${auth.uid}`).get();
  if (memberSnap.exists) {
    const data = memberSnap.data() || {};
    if (data.role !== "owner" || data.status !== "approved") {
      throw new HttpsError("permission-denied", "Owner membership document is invalid.");
    }
  }
  return auth;
}

/**
 * Bootstraps the sole Owner membership and store settings document when caller UID === OWNER_UID.
 */
exports.bootstrapOwnerMembership = onCall(
  { secrets: [OWNER_UID_SECRET] },
  async (request) => {
    const auth = await assertSoleOwner(request);
    const email = (auth.token.email || "").slice(0, 160);
    const displayName = (auth.token.name || email || "المالك الرئيسي").slice(0, 120);
    const now = admin.firestore.FieldValue.serverTimestamp();

    const memberRef = db.doc(`stores/${FIXED_STORE_ID}/members/${auth.uid}`);
    const settingsRef = db.doc(`stores/${FIXED_STORE_ID}/settings/store`);

    await db.runTransaction(async (tx) => {
      const existingMember = await tx.get(memberRef);
      if (!existingMember.exists) {
        tx.set(memberRef, {
          uid: auth.uid,
          email,
          displayName,
          role: "owner",
          status: "approved",
          approvedBy: auth.uid,
          createdAt: now,
          approvedAt: now,
          updatedAt: now,
        });
      }
      const existingSettings = await tx.get(settingsRef);
      if (!existingSettings.exists) {
        tx.set(settingsRef, {
          storeId: FIXED_STORE_ID,
          ownerUid: auth.uid,
          storeName: "خردوات المامو",
          managerName: displayName,
          currencyCode: "SYP",
          costingMethod: "WEIGHTED_AVERAGE",
          createdAt: now,
          updatedAt: now,
        });
      }
    });

    return { ok: true, storeId: FIXED_STORE_ID, role: "owner", status: "approved" };
  }
);

/**
 * Creates a pending Staff membership request for a signed-in Google user.
 * Never grants admin or owner privileges.
 */
exports.requestStoreMembership = onCall(
  { secrets: [OWNER_UID_SECRET] },
  async (request) => {
    const auth = assertAuthenticated(request);
    const ownerUid = getConfiguredOwnerUid();
    if (auth.uid === ownerUid) {
      throw new HttpsError("failed-precondition", "Use bootstrapOwnerMembership for the primary Owner.");
    }

    const memberRef = db.doc(`stores/${FIXED_STORE_ID}/members/${auth.uid}`);
    const snap = await memberRef.get();
    if (snap.exists) {
      const existing = snap.data() || {};
      return {
        ok: true,
        alreadyExists: true,
        role: existing.role || "staff",
        status: existing.status || "pending",
      };
    }

    const email = (auth.token.email || "").slice(0, 160);
    const displayName = ((request.data && request.data.displayName) || auth.token.name || email || "مستخدم جديد")
      .toString()
      .trim()
      .slice(0, 120) || "مستخدم جديد";
    const now = admin.firestore.FieldValue.serverTimestamp();

    await memberRef.set({
      uid: auth.uid,
      email,
      displayName,
      role: "staff",
      status: "pending",
      approvedBy: "",
      createdAt: now,
      updatedAt: now,
    });

    return { ok: true, alreadyExists: false, role: "staff", status: "pending" };
  }
);

/**
 * Owner-only membership lifecycle action: approve, reject, suspend, reactivate, or change role.
 * Appends an immutable ADMIN_ACTION audit record in stores/mamo-main/ledger_entries.
 */
exports.manageStoreMember = onCall(
  { secrets: [OWNER_UID_SECRET] },
  async (request) => {
    const ownerAuth = await assertSoleOwner(request);
    const ownerUid = ownerAuth.uid;
    const payload = request.data || {};
    const targetUid = typeof payload.targetUid === "string" ? payload.targetUid.trim() : "";
    const newRole = typeof payload.role === "string" ? payload.role.trim() : "staff";
    const newStatus = typeof payload.status === "string" ? payload.status.trim() : "approved";

    if (!targetUid || targetUid === ownerUid) {
      throw new HttpsError("invalid-argument", "Invalid targetUid or cannot modify sole Owner.");
    }
    if (!ALLOWED_MEMBER_ROLES.has(newRole)) {
      throw new HttpsError("invalid-argument", "Unsupported target role.");
    }
    if (!ALLOWED_MEMBER_STATUSES.has(newStatus)) {
      throw new HttpsError("invalid-argument", "Unsupported target status.");
    }

    const targetRef = db.doc(`stores/${FIXED_STORE_ID}/members/${targetUid}`);
    const now = admin.firestore.FieldValue.serverTimestamp();
    const auditSyncId = `adm_${Date.now()}_${targetUid.slice(0, 12)}`;
    const auditRef = db.doc(`stores/${FIXED_STORE_ID}/ledger_entries/${auditSyncId}`);

    await db.runTransaction(async (tx) => {
      const snap = await tx.get(targetRef);
      if (!snap.exists) {
        throw new HttpsError("not-found", "Target membership request not found.");
      }
      const existing = snap.data() || {};
      const updates = {
        role: newRole,
        status: newStatus,
        approvedBy: ownerAuth.token.name || ownerAuth.token.email || ownerUid,
        updatedAt: now,
      };
      if (newStatus === "approved") {
        updates.approvedAt = now;
      }
      tx.update(targetRef, updates);

      tx.set(auditRef, {
        syncId: auditSyncId,
        entryKind: "ADMIN_ACTION",
        title: `إدارة عضو (${existing.displayName || existing.email || targetUid}): ${newStatus} / ${newRole}`.slice(0, 240),
        category: newRole.toUpperCase(),
        amount: 0,
        quantityDelta: 0,
        referenceId: targetUid.slice(0, 128),
        staffName: (ownerAuth.token.name || "المالك الرئيسي").slice(0, 120),
        occurredAtMs: Date.now(),
        updatedByUid: ownerUid,
        createdAt: now,
        updatedAt: now,
      });
    });

    return { ok: true, targetUid, role: newRole, status: newStatus };
  }
);
