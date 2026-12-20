package com.example.domain.finance

import com.example.domain.model.CreditLimitStatus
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialCalculatorTest {

    @Test
    fun `parseDecimalToMinorUnits handles Latin, Arabic-Indic digits, commas, and invalid inputs`() {
        assertEquals(125_050L, FinancialCalculator.parseDecimalToMinorUnits("1250.50"))
        assertEquals(250_000L, FinancialCalculator.parseDecimalToMinorUnits("٢٥٠٠"))
        assertEquals(12_345L, FinancialCalculator.parseDecimalToMinorUnits("١٢٣٫٤٥"))
        assertEquals(500L, FinancialCalculator.parseDecimalToMinorUnits("5"))
        assertNull(FinancialCalculator.parseDecimalToMinorUnits("-100"))
        assertNull(FinancialCalculator.parseDecimalToMinorUnits(""))
        assertNull(FinancialCalculator.parseDecimalToMinorUnits("abc"))
    }

    @Test
    fun `formatMinorUnits formats whole numbers, decimals, and explicit signs accurately`() {
        assertEquals("1,500 ر.س", FinancialCalculator.formatMinorUnits(150_000L, "ر.س"))
        assertEquals("+ 18,450 ر.س", FinancialCalculator.formatMinorUnits(1_845_000L, "ر.س", showExplicitPositiveSign = true))
        assertEquals("- 5,250.75 SAR", FinancialCalculator.formatMinorUnits(-525_075L, "SAR"))
        assertEquals("0 ر.س", FinancialCalculator.formatMinorUnits(0L, "ر.س"))
    }

    @Test
    fun `computePersonBalance accurately computes dual-direction net balance and credit limit thresholds`() {
        val now = 1_700_000_000_000L
        val person = PersonItem(
            id = "p1",
            userId = "u1",
            ledgerType = LedgerType.BUSINESS,
            name = "شركة النور",
            phone = "0550000000",
            relationshipType = RelationshipType.CLIENT,
            creditLimitMinor = 1_500_000L, // 15,000.00 SAR
            notes = null,
            archived = false,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.SYNCED
        )
        val debts = listOf(
            DebtItem(
                id = "d1",
                userId = "u1",
                ledgerType = LedgerType.BUSINESS,
                personId = "p1",
                direction = DebtDirection.RECEIVABLE,
                title = "Invoice 1",
                principalMinor = 1_500_000L,
                remainingMinor = 1_240_000L, // 12,400.00 SAR -> 83% of 15,000
                status = DebtStatus.PARTIAL,
                dueDateMillis = now + 86_400_000L,
                notes = null,
                hasInstallments = false,
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = SyncStatus.SYNCED
            ),
            DebtItem(
                id = "d2",
                userId = "u1",
                ledgerType = LedgerType.BUSINESS,
                personId = "p1",
                direction = DebtDirection.PAYABLE,
                title = "Return Credit",
                principalMinor = 110_000L,
                remainingMinor = 110_000L, // 1,100.00 SAR
                status = DebtStatus.ACTIVE,
                dueDateMillis = null,
                notes = null,
                hasInstallments = false,
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = SyncStatus.SYNCED
            )
        )

        val summary = FinancialCalculator.computePersonBalance(person, debts, now)
        assertEquals(1_240_000L, summary.receivableMinor)
        assertEquals(110_000L, summary.payableMinor)
        assertEquals(1_130_000L, summary.netBalanceMinor)
        assertEquals(83, summary.creditUtilizationPercent)
        assertEquals(CreditLimitStatus.WARNING, summary.creditLimitStatus)
        assertEquals(260_000L, summary.remainingCreditMinor)
        assertEquals(2, summary.activeDebtCount)
    }

    @Test
    fun `credit limit thresholds classify SAFE, WARNING, CRITICAL, and REACHED`() {
        assertEquals(CreditLimitStatus.NONE, FinancialCalculator.classifyCreditLimitStatus(500L, null))
        assertEquals(CreditLimitStatus.SAFE, FinancialCalculator.classifyCreditLimitStatus(74_000L, 100_000L))
        assertEquals(CreditLimitStatus.WARNING, FinancialCalculator.classifyCreditLimitStatus(75_000L, 100_000L))
        assertEquals(CreditLimitStatus.CRITICAL, FinancialCalculator.classifyCreditLimitStatus(90_000L, 100_000L))
        assertEquals(CreditLimitStatus.REACHED, FinancialCalculator.classifyCreditLimitStatus(100_000L, 100_000L))
        assertEquals(CreditLimitStatus.REACHED, FinancialCalculator.classifyCreditLimitStatus(120_000L, 100_000L))
    }

    @Test
    fun `splitInstallments distributes remainder halalas deterministically without losing a halala`() {
        val parts = FinancialCalculator.splitInstallments(100_000L, 3) // 1,000.00 / 3
        assertEquals(3, parts.size)
        assertEquals(33_334L, parts[0])
        assertEquals(33_333L, parts[1])
        assertEquals(33_333L, parts[2])
        assertEquals(100_000L, parts.sum())
    }

    @Test
    fun `previewPayment validates bounds and full settlement`() {
        val invalidZero = FinancialCalculator.previewPayment(100_000L, 0L)
        assertFalse(invalidZero.isValid)

        val invalidOver = FinancialCalculator.previewPayment(100_000L, 100_001L)
        assertFalse(invalidOver.isValid)

        val partial = FinancialCalculator.previewPayment(100_000L, 40_000L)
        assertTrue(partial.isValid)
        assertEquals(60_000L, partial.remainingAfterMinor)
        assertFalse(partial.isFullSettlement)

        val full = FinancialCalculator.previewPayment(100_000L, 100_000L)
        assertTrue(full.isValid)
        assertEquals(0L, full.remainingAfterMinor)
        assertTrue(full.isFullSettlement)
    }

    @Test
    fun `computeReversalOutcome restores debt remaining balance and status accurately`() {
        val now = 1_700_000_000_000L
        val debt = DebtItem(
            id = "d1",
            userId = "u1",
            ledgerType = LedgerType.PERSONAL,
            personId = "p1",
            direction = DebtDirection.RECEIVABLE,
            title = "Loan",
            principalMinor = 100_000L,
            remainingMinor = 0L,
            status = DebtStatus.SETTLED,
            dueDateMillis = now + 100_000L,
            notes = null,
            hasInstallments = false,
            createdAtMillis = now - 50_000L,
            updatedAtMillis = now - 10_000L,
            syncStatus = SyncStatus.SYNCED
        )
        val paymentTx = TransactionItem(
            id = "t1",
            userId = "u1",
            ledgerType = LedgerType.PERSONAL,
            personId = "p1",
            debtId = "d1",
            type = TransactionType.SETTLEMENT,
            amountMinor = 60_000L,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            balanceAfterMinor = 0L,
            referenceCode = "TX-1001",
            notes = null,
            occurredAtMillis = now - 10_000L,
            reversed = false,
            createdAtMillis = now - 10_000L,
            updatedAtMillis = now - 10_000L,
            syncStatus = SyncStatus.SYNCED
        )

        val outcome = FinancialCalculator.computeReversalOutcome(debt, paymentTx, now)
        assertEquals(60_000L, outcome.newRemainingMinor)
        assertEquals(DebtStatus.PARTIAL, outcome.newStatus)
    }
}
