package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.LedgerRepository
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtStatus
import com.example.domain.model.LedgerType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.RelationshipType
import com.example.domain.model.TransactionType
import com.example.ui.i18n.ArabicJeebakStrings
import com.example.ui.i18n.EnglishJeebakStrings
import com.example.ui.screens.WelcomeAuthScreen
import com.example.ui.theme.JeebakTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var repository: LedgerRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addCallback(AppDatabase.integrityCallback)
            .allowMainThreadQueries()
            .build()
        repository = LedgerRepository(db.ledgerDao(), syncService = null, coreDao = db.coreReferenceDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches JEEBAK brand`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue(appName.contains("JEEBAK"))
    }

    @Test
    fun `repository creates person, debt, applies payment atomically, and reverses accurately`() = runBlocking {
        val userId = "user_alpha"
        val personResult = repository.addOrUpdatePerson(
            userId = userId,
            name = "مؤسسة الأفق",
            phone = "0551234567",
            relationshipType = RelationshipType.SUPPLIER,
            ledgerType = LedgerType.BUSINESS,
            creditLimitMinor = 1_000_000L,
            notes = null
        )
        assertTrue(personResult.isSuccess)
        val person = personResult.getOrThrow()

        val debtResult = repository.createDebt(
            userId = userId,
            personId = person.id,
            ledgerType = LedgerType.BUSINESS,
            direction = DebtDirection.RECEIVABLE,
            title = "توريد شهر ديسمبر",
            principalMinor = 500_000L,
            dueDateMillis = null,
            notes = null,
            hasInstallments = false
        )
        assertTrue(debtResult.isSuccess)
        val debt = debtResult.getOrThrow()
        assertEquals(500_000L, debt.remainingMinor)

        val paymentResult = repository.recordPayment(
            userId = userId,
            debtId = debt.id,
            paymentMinor = 200_000L,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            occurredAtMillis = System.currentTimeMillis(),
            notes = "دفعة أولى"
        )
        assertTrue(paymentResult.isSuccess)
        val paymentTx = paymentResult.getOrThrow()
        assertEquals(300_000L, paymentTx.balanceAfterMinor)

        val afterPayDebt = repository.getDebt(userId, debt.id)!!
        assertEquals(300_000L, afterPayDebt.remainingMinor)
        assertEquals(DebtStatus.PARTIAL, afterPayDebt.status)

        // Ensure another user cannot see user_alpha records
        val otherUserPeople = repository.observePeople("other_user").first()
        assertTrue(otherUserPeople.isEmpty())

        // Reverse payment atomically
        val reverseRes = repository.reverseTransaction(userId, paymentTx.id)
        assertTrue(reverseRes.isSuccess)

        val afterReverseDebt = repository.getDebt(userId, debt.id)!!
        assertEquals(500_000L, afterReverseDebt.remainingMinor)
        assertEquals(DebtStatus.ACTIVE, afterReverseDebt.status)

        val allTxs = repository.observeTransactions(userId).first()
        assertEquals(3, allTxs.size) // DEBT_CREATED + PAYMENT_RECEIVED(reversed=true) + REVERSAL
        assertTrue(allTxs.any { it.type == TransactionType.REVERSAL })
        assertTrue(allTxs.first { it.id == paymentTx.id }.reversed)
    }

    @Test
    fun `welcome screen renders Arabic and English copy cleanly`() {
        composeRule.setContent {
            JeebakTheme {
                WelcomeAuthScreen(
                    strings = ArabicJeebakStrings,
                    isBusy = false,
                    errorMessage = null,
                    onToggleLanguage = {},
                    onContinueWithGoogle = {},
                    onDismissError = {}
                )
            }
        }
        composeRule.onNodeWithTag("google_create_account_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(ArabicJeebakStrings.welcomeHeadline).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(ArabicJeebakStrings.switchLanguageLabel).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `welcome screen renders English LTR copy`() {
        composeRule.setContent {
            JeebakTheme {
                WelcomeAuthScreen(
                    strings = EnglishJeebakStrings,
                    isBusy = false,
                    errorMessage = null,
                    onToggleLanguage = {},
                    onContinueWithGoogle = {},
                    onDismissError = {}
                )
            }
        }
        composeRule.onNodeWithText(EnglishJeebakStrings.welcomeHeadline).assertIsDisplayed()
    }
}
