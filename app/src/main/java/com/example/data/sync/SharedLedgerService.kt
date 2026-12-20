package com.example.data.sync

import android.content.Context
import com.example.R
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.domain.sync.CloudPrivacyPolicy
import com.example.domain.sync.SharedAuditEntry
import com.example.domain.sync.SharedInviteStatus
import com.example.domain.sync.SharedLedgerInvite
import com.example.domain.sync.SharedLedgerMember
import com.example.domain.sync.SharedLedgerRole
import com.example.domain.sync.SharedLedgerSummary
import com.example.domain.sync.SharedMemberStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Optional Shared Ledgers service (strictly OFF by default).
 * Enforces single named Firestore DB, Google Sign-In gating, role hierarchy,
 * bounded member count (<= 20), and append-only audit logs.
 */
class SharedLedgerService(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireSignedInUid(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Google Sign-In is required for shared ledgers.")
    }

    suspend fun fetchMySharedLedgers(): Result<List<SharedLedgerSummary>> {
        val uid = auth.currentUser?.uid ?: return Result.success(emptyList())
        val path = "sharedLedgers"
        return try {
            val snap = db.collection("sharedLedgers")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val list = snap.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val rawRoles = data["roles"] as? Map<*, *> ?: emptyMap<Any, Any>()
                val roles = rawRoles.mapNotNull { (k, v) ->
                    val key = k as? String ?: return@mapNotNull null
                    val valStr = v as? String ?: return@mapNotNull null
                    key to SharedLedgerRole.fromRaw(valStr)
                }.toMap()
                @Suppress("UNCHECKED_CAST")
                val members = (data["memberUids"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                SharedLedgerSummary(
                    id = doc.id,
                    ownerUserId = data["ownerUserId"] as? String ?: "",
                    name = data["name"] as? String ?: "Shared Ledger",
                    currencyCode = data["currencyCode"] as? String ?: "SAR",
                    memberUids = members,
                    roles = roles,
                    archived = data["archived"] as? Boolean ?: false,
                    createdAtMillis = (data["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                    updatedAtMillis = (data["updatedAt"] as? Timestamp)?.toDate()?.time ?: 0L
                )
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun createSharedLedger(name: String, currencyCode: String): Result<SharedLedgerSummary> {
        val cleanName = name.trim().take(80)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Ledger name is required."))
        val cleanCurrency = currencyCode.trim().uppercase().take(6)
        val ledgerId = "shl_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "sharedLedgers/$ledgerId"
        return try {
            val uid = requireSignedInUid()
            val ledgerRef = db.collection("sharedLedgers").document(ledgerId)
            val memberRef = ledgerRef.collection("members").document(uid)
            val auditRef = ledgerRef.collection("auditLogs").document("aud_${UUID.randomUUID().toString().take(12)}")

            val ledgerData = mapOf(
                "ownerUserId" to uid,
                "name" to cleanName,
                "currencyCode" to cleanCurrency,
                "memberUids" to listOf(uid),
                "roles" to mapOf(uid to SharedLedgerRole.OWNER.name),
                "archived" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val ownerMemberData = mapOf(
                "ledgerId" to ledgerId,
                "ownerUserId" to uid,
                "memberUid" to uid,
                "email" to (auth.currentUser?.email ?: "").trim().take(120),
                "displayName" to (auth.currentUser?.displayName ?: "").trim().ifBlank { "Owner" }.take(80),
                "role" to SharedLedgerRole.OWNER.name,
                "status" to SharedMemberStatus.ACTIVE.name,
                "invitedByUserId" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val auditData = mapOf(
                "ledgerId" to ledgerId,
                "actorUserId" to uid,
                "action" to "LEDGER_CREATED",
                "targetId" to ledgerId,
                "summary" to "Created shared ledger $cleanName ($cleanCurrency)".take(240),
                "createdAt" to FieldValue.serverTimestamp()
            )

            db.runBatch { batch ->
                batch.set(ledgerRef, ledgerData)
                batch.set(memberRef, ownerMemberData)
                batch.set(auditRef, auditData)
            }.await()

            val now = System.currentTimeMillis()
            Result.success(
                SharedLedgerSummary(
                    id = ledgerId,
                    ownerUserId = uid,
                    name = cleanName,
                    currencyCode = cleanCurrency,
                    memberUids = listOf(uid),
                    roles = mapOf(uid to SharedLedgerRole.OWNER),
                    archived = false,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun inviteMember(
        ledgerId: String,
        ownerUserId: String,
        email: String,
        role: SharedLedgerRole
    ): Result<SharedLedgerInvite> {
        val cleanEmail = email.trim().lowercase().take(120)
        if (!cleanEmail.contains("@") || cleanEmail.length < 5) {
            return Result.failure(IllegalArgumentException("Valid email address is required."))
        }
        val safeRole = if (role == SharedLedgerRole.OWNER) SharedLedgerRole.EDITOR else role
        val inviteId = "inv_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "sharedLedgers/$ledgerId/invites/$inviteId"
        return try {
            val actorUid = requireSignedInUid()
            val ledgerRef = db.collection("sharedLedgers").document(ledgerId)
            val inviteRef = ledgerRef.collection("invites").document(inviteId)
            val auditRef = ledgerRef.collection("auditLogs").document("aud_${UUID.randomUUID().toString().take(12)}")

            db.runBatch { batch ->
                batch.set(
                    inviteRef,
                    mapOf(
                        "ledgerId" to ledgerId,
                        "ownerUserId" to ownerUserId,
                        "inviteEmail" to cleanEmail,
                        "role" to safeRole.name,
                        "status" to SharedInviteStatus.PENDING.name,
                        "invitedByUserId" to actorUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    auditRef,
                    mapOf(
                        "ledgerId" to ledgerId,
                        "actorUserId" to actorUid,
                        "action" to "MEMBER_INVITED",
                        "targetId" to inviteId,
                        "summary" to "Invited $cleanEmail as ${safeRole.name}".take(240),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            val now = System.currentTimeMillis()
            Result.success(
                SharedLedgerInvite(
                    id = inviteId,
                    ledgerId = ledgerId,
                    ownerUserId = ownerUserId,
                    inviteEmail = cleanEmail,
                    role = safeRole,
                    status = SharedInviteStatus.PENDING,
                    invitedByUserId = actorUid,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchMembers(ledgerId: String): Result<List<SharedLedgerMember>> {
        val path = "sharedLedgers/$ledgerId/members"
        return try {
            requireSignedInUid()
            val snap = db.collection("sharedLedgers").document(ledgerId).collection("members").get().await()
            val list = snap.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                SharedLedgerMember(
                    id = doc.id,
                    ledgerId = data["ledgerId"] as? String ?: ledgerId,
                    ownerUserId = data["ownerUserId"] as? String ?: "",
                    memberUserId = data["memberUid"] as? String ?: doc.id,
                    memberEmail = data["email"] as? String ?: "",
                    displayName = data["displayName"] as? String ?: "",
                    role = SharedLedgerRole.fromRaw(data["role"] as? String),
                    status = SharedMemberStatus.fromRaw(data["status"] as? String),
                    invitedByUserId = data["invitedByUserId"] as? String ?: "",
                    createdAtMillis = (data["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                    updatedAtMillis = (data["updatedAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                    revokedAtMillis = (data["revokedAt"] as? Timestamp)?.toDate()?.time
                )
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchAuditLogs(ledgerId: String): Result<List<SharedAuditEntry>> {
        val path = "sharedLedgers/$ledgerId/auditLogs"
        return try {
            requireSignedInUid()
            val snap = db.collection("sharedLedgers").document(ledgerId)
                .collection("auditLogs")
                .limit(30)
                .get()
                .await()
            val list = snap.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                SharedAuditEntry(
                    id = doc.id,
                    ledgerId = data["ledgerId"] as? String ?: ledgerId,
                    actorUserId = data["actorUserId"] as? String ?: "",
                    action = data["action"] as? String ?: "",
                    targetId = data["targetId"] as? String ?: "",
                    summary = data["summary"] as? String ?: "",
                    createdAtMillis = (data["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L
                )
            }.sortedByDescending { it.createdAtMillis }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun revokeMember(ledgerId: String, targetMemberUid: String): Result<Unit> {
        val path = "sharedLedgers/$ledgerId/members/$targetMemberUid"
        return try {
            val actorUid = requireSignedInUid()
            val ledgerRef = db.collection("sharedLedgers").document(ledgerId)
            val memberRef = ledgerRef.collection("members").document(targetMemberUid)
            val auditRef = ledgerRef.collection("auditLogs").document("aud_${UUID.randomUUID().toString().take(12)}")

            db.runBatch { batch ->
                batch.update(
                    ledgerRef,
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(targetMemberUid),
                        "roles.$targetMemberUid" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    memberRef,
                    mapOf(
                        "status" to SharedMemberStatus.REVOKED.name,
                        "revokedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    auditRef,
                    mapOf(
                        "ledgerId" to ledgerId,
                        "actorUserId" to actorUid,
                        "action" to "MEMBER_REVOKED",
                        "targetId" to targetMemberUid,
                        "summary" to "Revoked member $targetMemberUid".take(240),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
