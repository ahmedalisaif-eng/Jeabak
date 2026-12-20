package com.example.data.remote

import androidx.annotation.Keep
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PersonItem
import com.example.domain.model.RelationshipType
import com.example.domain.model.SyncStatus
import com.example.domain.model.TransactionItem
import com.example.domain.model.TransactionType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val currencyCode: String = "SAR",
    val usageMode: String = "BOTH",
    val languageTag: String = "ar",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudPerson(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ledgerType: String = LedgerType.PERSONAL.name,
    val name: String = "",
    val phone: String? = null,
    val relationshipType: String = RelationshipType.PERSONAL.name,
    val creditLimitMinor: Long? = null,
    val notes: String? = null,
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): PersonItem {
        val createdMillis = createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val updatedMillis = updatedAt?.toDate()?.time ?: createdMillis
        return PersonItem(
            id = id,
            userId = userId,
            ledgerType = LedgerType.fromRaw(ledgerType),
            name = name.ifBlank { "Unnamed" },
            phone = phone,
            relationshipType = RelationshipType.fromRaw(relationshipType),
            creditLimitMinor = creditLimitMinor,
            notes = notes,
            archived = archived,
            createdAtMillis = createdMillis,
            updatedAtMillis = updatedMillis,
            syncStatus = SyncStatus.SYNCED
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudDebt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ledgerType: String = LedgerType.PERSONAL.name,
    val personId: String = "",
    val direction: String = DebtDirection.RECEIVABLE.name,
    val title: String = "",
    val principalMinor: Long = 0L,
    val remainingMinor: Long = 0L,
    val status: String = DebtStatus.ACTIVE.name,
    val dueDateMillis: Long? = null,
    val notes: String? = null,
    val hasInstallments: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): DebtItem {
        val createdMillis = createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val updatedMillis = updatedAt?.toDate()?.time ?: createdMillis
        return DebtItem(
            id = id,
            userId = userId,
            ledgerType = LedgerType.fromRaw(ledgerType),
            personId = personId,
            direction = DebtDirection.fromRaw(direction),
            title = title,
            principalMinor = principalMinor,
            remainingMinor = remainingMinor,
            status = DebtStatus.fromRaw(status),
            dueDateMillis = dueDateMillis,
            notes = notes,
            hasInstallments = hasInstallments,
            createdAtMillis = createdMillis,
            updatedAtMillis = updatedMillis,
            syncStatus = SyncStatus.SYNCED
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ledgerType: String = LedgerType.PERSONAL.name,
    val personId: String = "",
    val debtId: String = "",
    val type: String = TransactionType.PAYMENT_RECEIVED.name,
    val amountMinor: Long = 0L,
    val paymentMethod: String = PaymentMethod.BANK_TRANSFER.name,
    val balanceAfterMinor: Long = 0L,
    val referenceCode: String = "",
    val notes: String? = null,
    val occurredAtMillis: Long = 0L,
    val reversed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): TransactionItem {
        val createdMillis = createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val updatedMillis = updatedAt?.toDate()?.time ?: createdMillis
        return TransactionItem(
            id = id,
            userId = userId,
            ledgerType = LedgerType.fromRaw(ledgerType),
            personId = personId,
            debtId = debtId,
            type = TransactionType.fromRaw(type),
            amountMinor = amountMinor,
            paymentMethod = PaymentMethod.fromRaw(paymentMethod),
            balanceAfterMinor = balanceAfterMinor,
            referenceCode = referenceCode,
            notes = notes,
            occurredAtMillis = occurredAtMillis.takeIf { it > 0L } ?: createdMillis,
            reversed = reversed,
            createdAtMillis = createdMillis,
            updatedAtMillis = updatedMillis,
            syncStatus = SyncStatus.SYNCED
        )
    }
}

@Suppress("UNCHECKED_CAST")
fun PersonItem.toFirestoreCreateMap(): Map<String, Any> = mapOf(
    "userId" to userId,
    "ledgerType" to ledgerType.name,
    "name" to name.trim().ifBlank { "Unnamed" }.take(100),
    "phone" to phone?.trim()?.takeIf { it.isNotBlank() }?.take(30),
    "relationshipType" to relationshipType.name,
    "creditLimitMinor" to creditLimitMinor?.coerceAtLeast(0L),
    "notes" to notes?.trim()?.takeIf { it.isNotBlank() }?.take(500),
    "archived" to archived,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
).filterValues { it != null } as Map<String, Any>

@Suppress("UNCHECKED_CAST")
fun DebtItem.toFirestoreCreateMap(): Map<String, Any> = mapOf(
    "userId" to userId,
    "ledgerType" to ledgerType.name,
    "personId" to personId,
    "direction" to direction.name,
    "title" to title.trim().ifBlank { "Debt" }.take(140),
    "principalMinor" to principalMinor.coerceAtLeast(1L),
    "remainingMinor" to remainingMinor.coerceIn(0L, principalMinor.coerceAtLeast(1L)),
    "status" to status.name,
    "dueDateMillis" to dueDateMillis?.takeIf { it > 0L },
    "notes" to notes?.trim()?.takeIf { it.isNotBlank() }?.take(500),
    "hasInstallments" to hasInstallments,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
).filterValues { it != null } as Map<String, Any>

@Suppress("UNCHECKED_CAST")
fun TransactionItem.toFirestoreCreateMap(): Map<String, Any> {
    val safeRef = referenceCode.trim().let { raw ->
        when {
            raw.length >= 2 -> raw.take(32)
            raw.isEmpty() -> "TX-00"
            else -> "TX-$raw"
        }
    }
    return mapOf(
        "userId" to userId,
        "ledgerType" to ledgerType.name,
        "personId" to personId,
        "debtId" to debtId,
        "type" to type.name,
        "amountMinor" to amountMinor.coerceAtLeast(1L),
        "paymentMethod" to paymentMethod.name,
        "balanceAfterMinor" to balanceAfterMinor.coerceAtLeast(0L),
        "referenceCode" to safeRef,
        "notes" to notes?.trim()?.takeIf { it.isNotBlank() }?.take(500),
        "occurredAtMillis" to occurredAtMillis.coerceAtLeast(1L),
        "reversed" to reversed,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null } as Map<String, Any>
}
