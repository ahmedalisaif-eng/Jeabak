package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {

    // Production queries strictly exclude isolated demoData rows
    @Query("SELECT * FROM people WHERE userId = :userId AND archived = 0 AND demoData = 0 ORDER BY updatedAtMillis DESC")
    fun observePeople(userId: String): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people WHERE userId = :userId AND archived = 1 AND demoData = 0 ORDER BY updatedAtMillis DESC")
    fun observeArchivedPeople(userId: String): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people WHERE userId = :userId AND ledgerId = :ledgerId AND archived = 0 ORDER BY updatedAtMillis DESC")
    fun observePeopleInLedger(userId: String, ledgerId: String): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people WHERE userId = :userId AND demoData = 0")
    suspend fun getAllPeopleOnce(userId: String): List<PersonEntity>

    @Query("SELECT * FROM people WHERE id = :personId AND userId = :userId LIMIT 1")
    suspend fun getPersonById(userId: String, personId: String): PersonEntity?

    @Query("SELECT * FROM people WHERE ledgerId = :ledgerId AND normalizedIdentityKey = :identityKey LIMIT 1")
    suspend fun findPersonByIdentityKey(ledgerId: String, identityKey: String): PersonEntity?

    @Query("SELECT * FROM debts WHERE userId = :userId AND demoData = 0 ORDER BY updatedAtMillis DESC")
    fun observeDebts(userId: String): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY updatedAtMillis DESC")
    fun observeDebtsInLedger(userId: String, ledgerId: String): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE userId = :userId AND demoData = 0")
    suspend fun getAllDebtsOnce(userId: String): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :debtId AND userId = :userId LIMIT 1")
    suspend fun getDebtById(userId: String, debtId: String): DebtEntity?

    @Query("SELECT * FROM transactions WHERE userId = :userId AND demoData = 0 ORDER BY occurredAtMillis DESC, createdAtMillis DESC")
    fun observeTransactions(userId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY occurredAtMillis DESC, createdAtMillis DESC")
    fun observeTransactionsInLedger(userId: String, ledgerId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND demoData = 0")
    suspend fun getAllTransactionsOnce(userId: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :txId AND userId = :userId LIMIT 1")
    suspend fun getTransactionById(userId: String, txId: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getTransactionByIdempotencyKey(key: String): TransactionEntity?

    @Query("SELECT * FROM payments WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY paidAtMillis DESC")
    fun observePaymentsInLedger(userId: String, ledgerId: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE transactionId = :txId AND userId = :userId LIMIT 1")
    suspend fun getPaymentByTransactionId(userId: String, txId: String): PaymentEntity?

    @Query("SELECT * FROM settlements WHERE userId = :userId AND ledgerId = :ledgerId ORDER BY settledAtMillis DESC")
    fun observeSettlementsInLedger(userId: String, ledgerId: String): Flow<List<SettlementEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPersonStrict(person: PersonEntity)

    @Upsert
    suspend fun upsertPerson(person: PersonEntity)

    @Upsert
    suspend fun upsertPeople(people: List<PersonEntity>)

    @Upsert
    suspend fun upsertDebt(debt: DebtEntity)

    @Upsert
    suspend fun upsertDebts(debts: List<DebtEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransactionStrict(tx: TransactionEntity)

    @Upsert
    suspend fun upsertTransaction(tx: TransactionEntity)

    @Upsert
    suspend fun upsertTransactions(txs: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPaymentStrict(payment: PaymentEntity)

    @Upsert
    suspend fun upsertPayment(payment: PaymentEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSettlementStrict(settlement: SettlementEntity)

    @Update
    suspend fun updateDebt(debt: DebtEntity)

    @Update
    suspend fun updateTransaction(tx: TransactionEntity)

    @Update
    suspend fun updatePayment(payment: PaymentEntity)

    @Query("UPDATE payments SET reversed = 1, updatedAtMillis = :updatedAt WHERE transactionId = :txId AND userId = :userId")
    suspend fun markPaymentReversedByTransaction(userId: String, txId: String, updatedAt: Long)

    @Query("UPDATE people SET syncStatus = :status WHERE id = :personId")
    suspend fun updatePersonSyncStatus(personId: String, status: String)

    @Query("UPDATE debts SET syncStatus = :status WHERE id = :debtId")
    suspend fun updateDebtSyncStatus(debtId: String, status: String)

    @Query("UPDATE transactions SET syncStatus = :status WHERE id = :txId")
    suspend fun updateTransactionSyncStatus(txId: String, status: String)

    @Query("UPDATE people SET archived = :archived, updatedAtMillis = :updatedAt, syncStatus = 'PENDING' WHERE id = :personId AND userId = :userId")
    suspend fun setPersonArchived(userId: String, personId: String, archived: Boolean, updatedAt: Long): Int

    @Query("UPDATE debts SET title = :title, dueDateMillis = :dueDateMillis, status = :status, notes = :notes, updatedAtMillis = :updatedAt, syncStatus = 'PENDING' WHERE id = :debtId AND userId = :userId")
    suspend fun updateDebtAllowedFields(
        userId: String,
        debtId: String,
        title: String,
        dueDateMillis: Long?,
        status: String,
        notes: String?,
        updatedAt: Long
    ): Int

    @Query("SELECT COUNT(*) FROM debts WHERE userId = :userId AND personId = :personId AND demoData = 0")
    suspend fun countDebtsForPerson(userId: String, personId: String): Int

    @Transaction
    suspend fun createDebtWithTransaction(debt: DebtEntity, initialTx: TransactionEntity) {
        upsertDebt(debt)
        insertTransactionStrict(initialTx)
    }

    @Transaction
    suspend fun applyPaymentAtomically(
        updatedDebt: DebtEntity,
        paymentTx: TransactionEntity,
        paymentRecord: PaymentEntity? = null,
        settlementRecord: SettlementEntity? = null
    ) {
        updateDebt(updatedDebt)
        insertTransactionStrict(paymentTx)
        if (paymentRecord != null) {
            insertPaymentStrict(paymentRecord)
        }
        if (settlementRecord != null) {
            insertSettlementStrict(settlementRecord)
        }
    }

    @Transaction
    suspend fun applySettlementAtomically(
        updatedDebt: DebtEntity,
        settlementTx: TransactionEntity,
        paymentRecord: PaymentEntity?,
        settlementRecord: SettlementEntity
    ) {
        updateDebt(updatedDebt)
        insertTransactionStrict(settlementTx)
        if (paymentRecord != null) {
            insertPaymentStrict(paymentRecord)
        }
        insertSettlementStrict(settlementRecord)
    }

    @Transaction
    suspend fun reverseTransactionAtomically(
        updatedDebt: DebtEntity,
        reversedOriginalTx: TransactionEntity,
        reversalEntryTx: TransactionEntity
    ) {
        updateDebt(updatedDebt)
        updateTransaction(reversedOriginalTx)
        markPaymentReversedByTransaction(
            userId = reversedOriginalTx.userId,
            txId = reversedOriginalTx.id,
            updatedAt = reversedOriginalTx.updatedAtMillis
        )
        insertTransactionStrict(reversalEntryTx)
    }

    // Strict child-before-parent cleanup for isolated demo data ONLY
    @Query("DELETE FROM settlements WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoSettlements(userId: String): Int

    @Query("DELETE FROM payments WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoPayments(userId: String): Int

    @Query("DELETE FROM transactions WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoTransactions(userId: String): Int

    @Query("DELETE FROM debts WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoDebts(userId: String): Int

    @Query("DELETE FROM people WHERE userId = :userId AND demoData = 1")
    suspend fun deleteDemoPeople(userId: String): Int

    // Legacy user cleanup helpers (child-to-parent ordering satisfies ON DELETE RESTRICT)
    @Query("DELETE FROM settlements WHERE userId = :userId")
    suspend fun deleteUserSettlements(userId: String)

    @Query("DELETE FROM payments WHERE userId = :userId")
    suspend fun deleteUserPayments(userId: String)

    @Query("DELETE FROM transactions WHERE userId = :userId")
    suspend fun deleteUserTransactions(userId: String)

    @Query("DELETE FROM debts WHERE userId = :userId")
    suspend fun deleteUserDebts(userId: String)

    @Query("DELETE FROM people WHERE userId = :userId")
    suspend fun deleteUserPeople(userId: String)
}
