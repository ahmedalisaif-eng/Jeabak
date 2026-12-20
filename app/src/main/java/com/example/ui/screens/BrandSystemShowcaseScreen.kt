package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.DebtDirection
import com.example.domain.model.DebtStatus
import com.example.ui.components.DebtStatusBadge
import com.example.ui.components.DirectionBadge
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.ErrorLedgerState
import com.example.ui.components.JeebakAppIconBadge
import com.example.ui.components.JeebakArabicLogo
import com.example.ui.components.JeebakBilingualLogo
import com.example.ui.components.JeebakBrandEmblem
import com.example.ui.components.JeebakEnglishLogo
import com.example.ui.components.JeebakInfoBanner
import com.example.ui.components.JeebakLogoShowcaseTile
import com.example.ui.components.JeebakLogoVariant
import com.example.ui.components.JeebakPrimaryButton
import com.example.ui.components.JeebakProgressBar
import com.example.ui.components.JeebakSecondaryButton
import com.example.ui.components.JeebakSegmentedTabs
import com.example.ui.components.LoadingLedgerState
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.NoSearchResultsState
import com.example.ui.components.ScreenHeader
import com.example.ui.components.TonalCard
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.ext
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandSaffronGold
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.DarkOutlineVariant
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.JeebakTheme
import com.example.ui.theme.LightOnSurface
import com.example.ui.theme.LightOutlineVariant
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightSurfaceContainerLow
import com.example.ui.theme.MonoCodeStyle

/**
 * In-app living reference of Stitch `jeebak_brand_identity_logos_2b0c6b3d.html`
 * and `jeebak_design_system_4b40bd98.md` (all 8 logos, tokens, typography, and UI states).
 */
@Composable
fun BrandSystemShowcaseScreen(
    strings: JeebakStrings,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = strings.ext
    var demoTab by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = ext.designSystemTitle,
            subtitle = ext.designSystemSubtitle,
            strings = strings,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. All 8 Approved Logo Variants
            item {
                Text(
                    text = ext.dsLogosSection,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("design_system_logos_heading")
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        JeebakLogoShowcaseTile(
                            label = ext.dsLogoPrimary,
                            caption = ext.dsLogoPrimaryCap,
                            modifier = Modifier.weight(1f)
                        ) {
                            JeebakBrandEmblem(variant = JeebakLogoVariant.PRIMARY, size = 56.dp)
                        }
                        JeebakLogoShowcaseTile(
                            label = ext.dsLogoArabic,
                            caption = ext.dsLogoArabicCap,
                            modifier = Modifier.weight(1f)
                        ) {
                            JeebakArabicLogo(symbolSize = 32.dp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        JeebakLogoShowcaseTile(
                            label = ext.dsLogoEnglish,
                            caption = ext.dsLogoEnglishCap,
                            modifier = Modifier.weight(1f)
                        ) {
                            JeebakEnglishLogo(symbolSize = 28.dp)
                        }
                        JeebakLogoShowcaseTile(
                            label = ext.dsLogoBilingual,
                            caption = ext.dsLogoBilingualCap,
                            modifier = Modifier.weight(1f)
                        ) {
                            JeebakBilingualLogo(symbolSize = 32.dp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        JeebakLogoShowcaseTile(
                            label = ext.dsLogoAppIcon,
                            caption = ext.dsLogoAppIconCap,
                            modifier = Modifier.weight(1f)
                        ) {
                            JeebakAppIconBadge(containerSize = 58.dp)
                        }
                        JeebakLogoShowcaseTile(
                            label = ext.dsLogoMono,
                            caption = ext.dsLogoMonoCap,
                            modifier = Modifier.weight(1f)
                        ) {
                            JeebakArabicLogo(
                                symbolSize = 32.dp,
                                variant = JeebakLogoVariant.MONOCHROME,
                                wordmarkColor = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        JeebakLogoShowcaseTile(
                            label = ext.dsLogoLight,
                            caption = ext.dsLogoLightCap,
                            containerColor = LightSurfaceContainerLow,
                            borderColor = LightOutlineVariant,
                            labelColor = LightOnSurface.copy(alpha = 0.7f),
                            captionColor = LightOnSurface,
                            modifier = Modifier.weight(1f)
                        ) {
                            JeebakArabicLogo(
                                symbolSize = 32.dp,
                                variant = JeebakLogoVariant.LIGHT_SURFACE,
                                wordmarkColor = LightPrimary
                            )
                        }
                        JeebakLogoShowcaseTile(
                            label = ext.dsLogoDark,
                            caption = ext.dsLogoDarkCap,
                            containerColor = DarkSurface,
                            borderColor = DarkOutlineVariant,
                            labelColor = Color(0xFFC5C5D3),
                            captionColor = Color(0xFFD3E4FE),
                            modifier = Modifier.weight(1f)
                        ) {
                            JeebakArabicLogo(
                                symbolSize = 32.dp,
                                variant = JeebakLogoVariant.DARK_SURFACE,
                                wordmarkColor = Color(0xFFD3E4FE)
                            )
                        }
                    }
                }
            }

            // 2. Semantic Palette Tokens
            item {
                Text(
                    text = ext.dsColorsSection,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            item {
                TonalCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ColorSwatch("Indigo", "#1E3A8A", BrandIndigo, Color.White, Modifier.weight(1f))
                            ColorSwatch("Teal", "#0F766E", BrandTeal, Color.White, Modifier.weight(1f))
                            ColorSwatch("Gold", "#D97706", BrandSaffronGold, Color.White, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ColorSwatch("Success", "لك", JeebakTheme.colors.success, JeebakTheme.colors.onSuccess, Modifier.weight(1f))
                            ColorSwatch("Error", "عليك", MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError, Modifier.weight(1f))
                            ColorSwatch("Warning", "75%+", JeebakTheme.colors.warning, JeebakTheme.colors.onWarning, Modifier.weight(1f))
                        }
                    }
                }
            }

            // 3. Typography Hierarchy
            item {
                Text(
                    text = ext.dsTypographySection,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            item {
                TonalCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Cairo · Display 32sp", style = MaterialTheme.typography.displayLarge)
                        Text("Cairo · Headline 22sp", style = MaterialTheme.typography.headlineMedium)
                        Text("Tajawal · Title 16sp", style = MaterialTheme.typography.titleMedium)
                        Text("Tajawal · Body 14sp — ${strings.welcomeSubtitle}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("JetBrains Mono · REF-2026-1208", style = MonoCodeStyle, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // 4. Buttons, Badges, Progress & Hidden Balance
            item {
                Text(
                    text = ext.dsComponentsSection,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            item {
                TonalCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DirectionBadge(DebtDirection.RECEIVABLE, strings)
                            DirectionBadge(DebtDirection.PAYABLE, strings)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DebtStatusBadge(DebtStatus.ACTIVE, strings)
                            DebtStatusBadge(DebtStatus.PARTIAL, strings)
                            DebtStatusBadge(DebtStatus.SETTLED, strings)
                            DebtStatusBadge(DebtStatus.OVERDUE, strings)
                        }
                        JeebakSegmentedTabs(
                            tabs = listOf(ext.dsTabOne, ext.dsTabTwo),
                            selectedIndex = demoTab,
                            onSelectTab = { demoTab = it }
                        )
                        JeebakProgressBar(progress = 0.72f, color = MaterialTheme.colorScheme.secondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            JeebakPrimaryButton(text = strings.confirmAction, onClick = {}, modifier = Modifier.weight(1f))
                            JeebakSecondaryButton(text = ext.dsDisabledButton, onClick = {}, enabled = false, modifier = Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(ext.dsHiddenValueLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyAmountText(
                                minorUnits = 0L,
                                currencySymbol = strings.currencySymbol,
                                hideBalance = true,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }

            // 5. Screen States Showcase
            item {
                Text(
                    text = ext.dsStatesSection,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            item {
                JeebakInfoBanner(text = ext.demoPreviewDisclaimer, icon = Icons.Rounded.VisibilityOff)
            }
            item {
                LoadingLedgerState(message = ext.loadingLabel)
            }
            item {
                EmptyLedgerState(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    title = strings.emptyDashboardTitle,
                    subtitle = strings.emptyDashboardSubtitle
                )
            }
            item {
                NoSearchResultsState(
                    title = ext.noSearchResultsTitle,
                    subtitle = ext.noSearchResultsSubtitle,
                    clearLabel = ext.clearFiltersAction,
                    onClear = {}
                )
            }
            item {
                ErrorLedgerState(
                    title = ext.errorStateTitle,
                    message = ext.errorStateSampleMessage,
                    retryLabel = ext.retryAction,
                    onRetry = {}
                )
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    name: String,
    code: String,
    color: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.height(64.dp)
    ) {
        Box(
            modifier = Modifier.padding(8.dp),
            contentAlignment = Alignment.BottomStart
        ) {
            Column {
                Text(name, style = MaterialTheme.typography.labelSmall, color = textColor)
                Text(code, style = MonoCodeStyle, color = textColor.copy(alpha = 0.85f))
            }
        }
    }
}
