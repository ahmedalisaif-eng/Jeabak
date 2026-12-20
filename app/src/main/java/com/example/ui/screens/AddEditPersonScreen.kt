package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.finance.CurrencyMath
import com.example.domain.finance.FinancialCalculator
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.LedgerType
import com.example.domain.model.PersonItem
import com.example.domain.model.RelationshipType
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.currencySymbolFor
import com.example.ui.i18n.p4
import com.example.ui.theme.JeebakTheme

@Composable
fun AddEditPersonScreen(
    existingPerson: PersonItem?,
    defaultLedgerType: LedgerType,
    strings: JeebakStrings,
    onClose: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        phone: String?,
        relationshipType: RelationshipType,
        ledgerType: LedgerType,
        creditLimitMinor: Long?,
        notes: String?
    ) -> Unit,
    currencies: List<CurrencyRecord> = CurrencyMath.defaultCurrencies().filter { it.enabled },
    currencyLocked: Boolean = false,
    externalError: String? = null,
    onCurrencyAwareSave: ((
        existingId: String?,
        name: String,
        phone: String?,
        relationshipType: RelationshipType,
        ledgerType: LedgerType,
        currencyCode: String,
        creditLimitMinor: Long?,
        notes: String?
    ) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var name by remember(existingPerson) { mutableStateOf(existingPerson?.name ?: "") }
    var phone by remember(existingPerson) { mutableStateOf(existingPerson?.phone ?: "") }
    var relationshipType by remember(existingPerson) {
        mutableStateOf(existingPerson?.relationshipType ?: RelationshipType.CLIENT)
    }
    var ledgerType by remember(existingPerson) {
        mutableStateOf(existingPerson?.ledgerType ?: defaultLedgerType)
    }
    var selectedCurrencyCode by remember(existingPerson) {
        mutableStateOf(existingPerson?.currencyCode ?: "SAR")
    }
    var currencyMenuExpanded by remember { mutableStateOf(false) }
    var creditLimitEnabled by remember(existingPerson) {
        mutableStateOf(existingPerson?.creditLimitMinor != null)
    }
    var creditLimitInput by remember(existingPerson) {
        mutableStateOf(
            existingPerson?.creditLimitMinor?.let { FinancialCalculator.formatEditableDecimal(it) } ?: ""
        )
    }
    var notes by remember(existingPerson) { mutableStateOf(existingPerson?.notes ?: "") }
    var errorText by remember(externalError) { mutableStateOf<String?>(externalError) }
    val selectedCurrencyObj = remember(selectedCurrencyCode, currencies) {
        currencies.firstOrNull { it.code.equals(selectedCurrencyCode, ignoreCase = true) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Task Flow Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(JeebakTheme.colors.surfaceContainerLowest)
                        .testTag("add_person_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.cancelAction,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (existingPerson == null) strings.addPersonHeader else strings.editPersonHeader,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = strings.ledgerTypeLabel(ledgerType),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!errorText.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Relationship Segmented Selector
            Surface(
                color = JeebakTheme.colors.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RelationshipType.entries.forEach { option ->
                        val selected = option == relationshipType
                        Surface(
                            color = if (selected) JeebakTheme.colors.surfaceContainerLowest else JeebakTheme.colors.surfaceContainerLow,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable {
                                    relationshipType = option
                                    ledgerType = if (option == RelationshipType.PERSONAL) {
                                        LedgerType.PERSONAL
                                    } else {
                                        LedgerType.BUSINESS
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.relationshipLabel(option),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Ledger Type Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.ledgerScopeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LedgerType.entries.forEach { typeOption ->
                        val selected = typeOption == ledgerType
                        Surface(
                            onClick = { ledgerType = typeOption },
                            color = if (selected) JeebakTheme.colors.infoContainer else JeebakTheme.colors.surfaceContainerLowest,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.ledgerTypeLabel(typeOption),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) JeebakTheme.colors.onInfoContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Default Currency Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.p4.currencyLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    onClick = { if (!currencyLocked) currencyMenuExpanded = true },
                    color = JeebakTheme.colors.surfaceContainerLowest,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("person_currency_picker")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val curLabel = selectedCurrencyObj?.let {
                            val localized = if (strings.isArabic) it.nameAr else it.nameEn
                            "${it.code} · $localized (${strings.currencySymbolFor(it.code)})"
                        } ?: selectedCurrencyCode
                        Text(
                            text = curLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (currencyLocked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.currencySymbolFor(selectedCurrencyCode),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = currencyMenuExpanded,
                        onDismissRequest = { currencyMenuExpanded = false }
                    ) {
                        currencies.forEach { cur ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = {
                                    Text(
                                        "${cur.code} · ${if (strings.isArabic) cur.nameAr else cur.nameEn} (${strings.currencySymbolFor(cur.code)})"
                                    )
                                },
                                onClick = {
                                    selectedCurrencyCode = cur.code
                                    currencyMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                if (currencyLocked) {
                    Text(
                        text = strings.p4.currencyLockedHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Name
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    errorText = null
                },
                label = { Text(strings.personNameLabel) },
                placeholder = { Text(strings.personNamePlaceholder) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = JeebakTheme.colors.surfaceContainerLowest,
                    unfocusedContainerColor = JeebakTheme.colors.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("person_name_input")
            )

            // Phone
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text(strings.personPhoneLabel) },
                supportingText = { Text(strings.personPhoneHelper) },
                leadingIcon = { Icon(imageVector = Icons.Rounded.Call, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = JeebakTheme.colors.surfaceContainerLowest,
                    unfocusedContainerColor = JeebakTheme.colors.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("person_phone_input")
            )

            // Credit Limit Card
            TonalCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = strings.enableCreditLimitTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.enableCreditLimitSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = creditLimitEnabled,
                            onCheckedChange = { creditLimitEnabled = it },
                            modifier = Modifier.testTag("credit_limit_toggle")
                        )
                    }

                    if (creditLimitEnabled) {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.maxCreditLimitLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = creditLimitInput,
                                    onValueChange = {
                                        creditLimitInput = it
                                        errorText = null
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        textAlign = TextAlign.End,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    modifier = Modifier
                                        .width(140.dp)
                                        .testTag("credit_limit_input")
                                )
                                Text(
                                    text = strings.currencySymbolFor(selectedCurrencyCode),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(strings.notesOptionalLabel) },
                placeholder = { Text(strings.notesPlaceholder) },
                minLines = 2,
                maxLines = 4,
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = JeebakTheme.colors.surfaceContainerLowest,
                    unfocusedContainerColor = JeebakTheme.colors.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("person_notes_input")
            )
        }

        // Bottom CTA
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorText = strings.errorInvalidName
                        return@Button
                    }
                    val parsedLimit = if (creditLimitEnabled) {
                        val precision = selectedCurrencyObj?.minorUnitDigits ?: 2
                        val valMinor = CurrencyMath.parseDecimalToMinorUnits(creditLimitInput, precision)
                        if (valMinor == null || valMinor <= 0L) {
                            errorText = strings.errorInvalidLimit
                            return@Button
                        }
                        valMinor
                    } else {
                        null
                    }
                    if (onCurrencyAwareSave != null) {
                        onCurrencyAwareSave(
                            existingPerson?.id,
                            trimmed,
                            phone.trim().ifEmpty { null },
                            relationshipType,
                            ledgerType,
                            selectedCurrencyCode,
                            parsedLimit,
                            notes.trim().ifEmpty { null }
                        )
                    } else {
                        onSave(
                            existingPerson?.id,
                            trimmed,
                            phone.trim().ifEmpty { null },
                            relationshipType,
                            ledgerType,
                            parsedLimit,
                            notes.trim().ifEmpty { null }
                        )
                    }
                },
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(52.dp)
                    .testTag("save_person_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (existingPerson == null) strings.savePersonCta else strings.updatePersonCta,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
