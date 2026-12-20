package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandSaffronGold
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.DarkOnSurface
import com.example.ui.theme.DarkPrimary
import com.example.ui.theme.DarkSecondary
import com.example.ui.theme.DarkTertiary
import com.example.ui.theme.JeebakTheme
import com.example.ui.theme.LightOnSurface
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightSecondary
import com.example.ui.theme.LightSecondaryContainer
import com.example.ui.theme.MonoCodeStyle

/**
 * Approved Brand Identity v1.0 emblem variants matching Stitch `jeebak_brand_identity_logos_2b0c6b3d.html`.
 */
enum class JeebakLogoVariant {
    PRIMARY,
    MONOCHROME,
    LIGHT_SURFACE,
    DARK_SURFACE,
    ADAPTIVE_ICON_FOREGROUND
}

@Composable
fun JeebakBrandEmblem(
    variant: JeebakLogoVariant = JeebakLogoVariant.PRIMARY,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val (leftBar, rightBar, pivotBar) = when (variant) {
        JeebakLogoVariant.PRIMARY -> Triple(BrandIndigo, BrandTeal, BrandSaffronGold)
        JeebakLogoVariant.MONOCHROME -> Triple(
            MaterialTheme.colorScheme.onSurface,
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            MaterialTheme.colorScheme.onSurface
        )
        JeebakLogoVariant.LIGHT_SURFACE -> Triple(LightPrimary, LightSecondary, BrandSaffronGold)
        JeebakLogoVariant.DARK_SURFACE -> Triple(DarkPrimary, DarkSecondary, DarkTertiary)
        JeebakLogoVariant.ADAPTIVE_ICON_FOREGROUND -> Triple(
            Color.White,
            LightSecondaryContainer,
            BrandSaffronGold
        )
    }

    Canvas(modifier = modifier.size(size)) {
        val scale = this.size.width / 64f
        drawRoundRect(
            color = leftBar,
            topLeft = Offset(8f * scale, 10f * scale),
            size = Size(22f * scale, 36f * scale),
            cornerRadius = CornerRadius(6f * scale, 6f * scale)
        )
        drawRoundRect(
            color = rightBar,
            topLeft = Offset(34f * scale, 18f * scale),
            size = Size(22f * scale, 36f * scale),
            cornerRadius = CornerRadius(6f * scale, 6f * scale)
        )
        drawRoundRect(
            color = pivotBar,
            topLeft = Offset(18f * scale, 29f * scale),
            size = Size(28f * scale, 6f * scale),
            cornerRadius = CornerRadius(3f * scale, 3f * scale)
        )
    }
}

@Composable
fun JeebakArabicLogo(
    modifier: Modifier = Modifier,
    symbolSize: Dp = 36.dp,
    variant: JeebakLogoVariant = JeebakLogoVariant.PRIMARY,
    wordmarkColor: Color = MaterialTheme.colorScheme.primary
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            JeebakBrandEmblem(variant = variant, size = symbolSize)
            Text(
                text = "جيبك",
                style = MaterialTheme.typography.headlineMedium,
                color = wordmarkColor
            )
        }
    }
}

@Composable
fun JeebakEnglishLogo(
    modifier: Modifier = Modifier,
    symbolSize: Dp = 34.dp,
    variant: JeebakLogoVariant = JeebakLogoVariant.PRIMARY,
    wordmarkColor: Color = MaterialTheme.colorScheme.primary
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            JeebakBrandEmblem(variant = variant, size = symbolSize)
            Text(
                text = "JEEBAK",
                style = MaterialTheme.typography.headlineMedium,
                color = wordmarkColor
            )
        }
    }
}

@Composable
fun JeebakBilingualLogo(
    modifier: Modifier = Modifier,
    symbolSize: Dp = 38.dp,
    variant: JeebakLogoVariant = JeebakLogoVariant.PRIMARY,
    primaryTextColor: Color = MaterialTheme.colorScheme.primary,
    secondaryTextColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        JeebakBrandEmblem(variant = variant, size = symbolSize)
        Column {
            Text(
                text = "جيبك",
                style = MaterialTheme.typography.headlineSmall,
                color = primaryTextColor
            )
            Text(
                text = "JEEBAK",
                style = MonoCodeStyle,
                color = secondaryTextColor
            )
        }
    }
}

@Composable
fun JeebakAppIconBadge(
    modifier: Modifier = Modifier,
    containerSize: Dp = 72.dp
) {
    Box(
        modifier = modifier
            .size(containerSize)
            .clip(RoundedCornerShape(containerSize * 0.24f))
            .background(BrandIndigo),
        contentAlignment = Alignment.Center
    ) {
        JeebakBrandEmblem(
            variant = JeebakLogoVariant.ADAPTIVE_ICON_FOREGROUND,
            size = containerSize * 0.64f
        )
    }
}

@Composable
fun JeebakLogoShowcaseTile(
    label: String,
    caption: String,
    containerColor: Color = JeebakTheme.colors.surfaceContainerLowest,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    captionColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
    logoContent: @Composable () -> Unit
) {
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                modifier = Modifier.fillMaxWidth()
            )
            Box(
                modifier = Modifier.padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                logoContent()
            }
            Text(
                text = caption,
                style = MaterialTheme.typography.labelMedium,
                color = captionColor
            )
        }
    }
}
