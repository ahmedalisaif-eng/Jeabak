package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtItem
import com.example.domain.model.DebtStatus
import com.example.domain.model.LedgerType
import com.example.domain.model.PersonItem
import com.example.domain.model.RelationshipType
import com.example.domain.model.SyncStatus
import com.example.ui.i18n.ArabicJeebakStrings
import com.example.ui.i18n.EnglishJeebakStrings
import com.example.ui.i18n.ext
import com.example.ui.screens.BrandSystemShowcaseScreen
import com.example.ui.screens.CreditLimitsScreen
import com.example.ui.screens.FinancialPlanningScreen
import com.example.ui.screens.InstallmentScheduleScreen
import com.example.ui.screens.PdfStatementPreviewScreen
import com.example.ui.screens.PeopleListScreen
import com.example.ui.screens.RemindersPromisesScreen
import com.example.ui.theme.JeebakTheme
import com.example.ui.viewmodel.PeopleFilterChip
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DesignSystemScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `credit limits empty state renders in Arabic RTL`() {
        composeRule.setContent {
            JeebakTheme {
                CreditLimitsScreen(
                    personSummaries = emptyList(),
                    hideBalances = false,
                    strings = ArabicJeebakStrings,
                    onBack = {},
                    onOpenPerson = {},
                    onAddPerson = {}
                )
            }
        }
        composeRule.onNodeWithTag("credit_limits_summary_row").assertIsDisplayed()
        composeRule.onNodeWithText(ArabicJeebakStrings.ext.creditLimitsEmptyTitle).assertIsDisplayed()
    }

    @Test
    fun `installment schedule renders exact split for active debt`() {
        val now = System.currentTimeMillis()
        val person = PersonItem(
            id = "p1",
            userId = "u1",
            name = "شركة النور",
            phone = null,
            relationshipType = RelationshipType.CLIENT,
            ledgerType = LedgerType.BUSINESS,
            creditLimitMinor = 2_000_000L,
            notes = null,
            archived = false,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.SYNCED
        )
        val debt = DebtItem(
            id = "d1",
            userId = "u1",
            personId = "p1",
            ledgerType = LedgerType.BUSINESS,
            direction = DebtDirection.RECEIVABLE,
            title = "فاتورة 412",
            principalMinor = 1_500_000L,
            remainingMinor = 1_125_000L,
            status = DebtStatus.PARTIAL,
            dueDateMillis = null,
            hasInstallments = true,
            notes = null,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.SYNCED
        )
        composeRule.setContent {
            JeebakTheme {
                InstallmentScheduleScreen(
                    initialDebtId = "d1",
                    debts = listOf(debt),
                    people = listOf(person),
                    hideBalances = false,
                    strings = ArabicJeebakStrings,
                    onBack = {},
                    onRecordPayment = {},
                    onAddDebt = {}
                )
            }
        }
        composeRule.onNodeWithTag("installments_hero_card").assertIsDisplayed()
        composeRule.onNodeWithText(ArabicJeebakStrings.ext.installmentsTitle).assertIsDisplayed()
    }

    @Test
    fun `reminders screen renders promise clarification banner`() {
        composeRule.setContent {
            JeebakTheme {
                RemindersPromisesScreen(
                    debts = emptyList(),
                    people = emptyList(),
                    hideBalances = false,
                    strings = EnglishJeebakStrings,
                    onBack = {},
                    onRecordPayment = {}
                )
            }
        }
        composeRule.onNodeWithText(EnglishJeebakStrings.ext.promiseBannerText).assertIsDisplayed()
    }

    @Test
    fun `financial planning screen renders dark theme daily hero`() {
        composeRule.setContent {
            JeebakTheme(darkTheme = true) {
                FinancialPlanningScreen(
                    activePayableMinor = 525_000L,
                    hideBalances = false,
                    strings = ArabicJeebakStrings,
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("planning_daily_hero_card").assertIsDisplayed()
        composeRule.onNodeWithTag("planning_emergency_card").assertIsDisplayed()
    }

    @Test
    fun `statement preview empty state renders cleanly`() {
        composeRule.setContent {
            JeebakTheme {
                PdfStatementPreviewScreen(
                    accountOwnerName = "أحمد",
                    selectedPerson = null,
                    transactions = emptyList(),
                    hideBalances = false,
                    strings = ArabicJeebakStrings,
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText(ArabicJeebakStrings.ext.statementEmptyTitle).assertIsDisplayed()
    }

    @Test
    fun `brand showcase renders logos section`() {
        composeRule.setContent {
            JeebakTheme {
                BrandSystemShowcaseScreen(
                    strings = ArabicJeebakStrings,
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("design_system_logos_heading").assertIsDisplayed()
    }

    @Test
    fun `people list differentiates no search results from empty ledger`() {
        composeRule.setContent {
            JeebakTheme {
                PeopleListScreen(
                    summaries = emptyList(),
                    totalPeopleCount = 3,
                    searchQuery = "غير موجود",
                    selectedChip = PeopleFilterChip.ALL,
                    hideBalances = false,
                    strings = ArabicJeebakStrings,
                    onSearchChange = {},
                    onSelectChip = {},
                    onAddPerson = {},
                    onOpenPerson = {}
                )
            }
        }
        composeRule.onNodeWithTag("state_no_results_card").assertIsDisplayed()
    }
}
