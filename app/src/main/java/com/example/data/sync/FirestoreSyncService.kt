package com.example.data.sync

import android.content.Context
import com.example.R
import com.example.data.remote.CloudDebt
import com.example.data.remote.CloudPerson
import com.example.data.remote.CloudTransaction
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.data.remote.toFirestoreCreateMap
import com.example.domain.model.DebtItem
import com.example.domain.model.PersonItem
import com.example.domain.model.TransactionItem
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncService(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun isSignedInAs(expectedUserId: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return uid == expectedUserId
    }

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before syncing to Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user Firestore operation." }
        return uid
    }

    suspend fun fetchPeopleOnce(userId: String): Result<List<PersonItem>> {
        val path = "users/$userId/people"
        return try {
            val uid = requireUserId(userId)
            val snap = db.collection("users").document(uid).collection("people")
                .limit(100)
                .get()
                .await()
            Result.success(
                snap.toObjects(
                    CloudPerson::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).map { it.toDomain() }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchDebtsOnce(userId: String): Result<List<DebtItem>> {
        val path = "users/$userId/debts"
        return try {
            val uid = requireUserId(userId)
            val snap = db.collection("users").document(uid).collection("debts")
                .limit(100)
                .get()
                .await()
            Result.success(
                snap.toObjects(
                    CloudDebt::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).map { it.toDomain() }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchTransactionsOnce(userId: String): Result<List<TransactionItem>> {
        val path = "users/$userId/transactions"
        return try {
            val uid = requireUserId(userId)
            val snap = db.collection("users").document(uid).collection("transactions")
                .limit(150)
                .get()
                .await()
            Result.success(
                snap.toObjects(
                    CloudTransaction::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).map { it.toDomain() }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun upsertUserProfile(
        userId: String,
        displayName: String,
        email: String?,
        languageTag: String,
        usageMode: String,
        currencyCode: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updateMap = buildMap<String, Any> {
                    put("displayName", displayName.ifBlank { "JEEBAK User" }.take(80))
                    if (!email.isNullOrBlank()) put("email", email.take(120))
                    put("currencyCode", currencyCode.take(6))
                    put("usageMode", usageMode)
                    put("languageTag", languageTag)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updateMap).await()
            } else {
                val createMap = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", displayName.ifBlank { "JEEBAK User" }.take(80))
                    if (!email.isNullOrBlank()) put("email", email.take(120))
                    put("currencyCode", currencyCode.take(6))
                    put("usageMode", usageMode)
                    put("languageTag", languageTag)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushPerson(person: PersonItem): Result<Unit> {
        val path = "users/${person.userId}/people/${person.id}"
        return try {
            val uid = requireUserId(person.userId)
            db.collection("users").document(uid)
                .collection("people").document(person.id)
                .set(person.toFirestoreCreateMap())
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun pushDebtCreate(debt: DebtItem): Result<Unit> {
        val path = "users/${debt.userId}/debts/${debt.id}"
        return try {
            val uid = requireUserId(debt.userId)
            db.collection("users").document(uid)
                .collection("debts").document(debt.id)
                .set(debt.toFirestoreCreateMap())
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun pushDebtProgressUpdate(debt: DebtItem): Result<Unit> {
        val path = "users/${debt.userId}/debts/${debt.id}"
        return try {
            val uid = requireUserId(debt.userId)
            val docRef = db.collection("users").document(uid)
                .collection("debts").document(debt.id)
            val updateMap = mapOf(
                "remainingMinor" to debt.remainingMinor,
                "status" to debt.status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun pushTransactionCreate(tx: TransactionItem): Result<Unit> {
        val path = "users/${tx.userId}/transactions/${tx.id}"
        return try {
            val uid = requireUserId(tx.userId)
            db.collection("users").document(uid)
                .collection("transactions").document(tx.id)
                .set(tx.toFirestoreCreateMap())
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun pushTransactionReverse(tx: TransactionItem): Result<Unit> {
        val path = "users/${tx.userId}/transactions/${tx.id}"
        return try {
            val uid = requireUserId(tx.userId)
            val updateMap = buildMap<String, Any> {
                put("reversed", true)
                if (!tx.notes.isNullOrBlank()) put("notes", tx.notes.take(500))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(uid)
                .collection("transactions").document(tx.id)
                .update(updateMap)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeCloudPeople(userId: String): Flow<List<PersonItem>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/people"
        emitAll(
            db.collection("users").document(uid).collection("people")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudPerson::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudDebts(userId: String): Flow<List<DebtItem>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/debts"
        emitAll(
            db.collection("users").document(uid).collection("debts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudDebt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudTransactions(userId: String): Flow<List<TransactionItem>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/transactions"
        emitAll(
            db.collection("users").document(uid).collection("transactions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }
}
