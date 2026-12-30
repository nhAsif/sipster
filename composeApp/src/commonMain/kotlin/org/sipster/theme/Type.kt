package org.sipster.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * M3E Typography scale for SIPster with tabular numerals (`tnum`) on numeric styles
 * and monospace variants for SIP metadata, codes, and transport tags.
 * Rationale (R-06, R-31): System SansSerif maximizes legibility across Android and Desktop
 * call lists, while `tnum` prevents timer/balance jitter and Monospace isolates SIP protocol tags.
 */
object SipTypeTokens {
    val DisplayFontFamily = FontFamily.SansSerif
    val BodyFontFamily = FontFamily.SansSerif
    val MonoFontFamily = FontFamily.Monospace

    val DisplayLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.75).sp,
        fontFeatureSettings = "tnum",
    )

    val DisplayLargeMobile = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    )

    val HeadlineLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum",
    )

    val HeadlineMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    )

    val TitleLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    )

    val TitleMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum",
    )

    val BodyLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp,
        fontFeatureSettings = "tnum",
    )

    val BodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp,
        fontFeatureSettings = "tnum",
    )

    val LabelLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.25.sp,
        fontFeatureSettings = "tnum",
    )

    val DisplaySmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum",
    )

    val BodySmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
        fontFeatureSettings = "tnum",
    )

    val LabelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
        fontFeatureSettings = "tnum",
    )

    val LabelSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
        fontFeatureSettings = "tnum",
    )

    val MonoSmall = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    )

    val MonoMedium = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    )

    // M3 Expressive emphasized variants for headers, balances, and high-priority controls
    val HeadlineMediumEmphasized = HeadlineMedium.copy(fontWeight = FontWeight.Bold)
    val TitleLargeEmphasized = TitleLarge.copy(fontWeight = FontWeight.Bold)
    val TitleMediumEmphasized = TitleMedium.copy(fontWeight = FontWeight.SemiBold)
    val LabelLargeEmphasized = LabelLarge.copy(fontWeight = FontWeight.SemiBold)
    val LabelSmallEmphasized = LabelSmall.copy(fontWeight = FontWeight.SemiBold)
}

val SipTypography = Typography(
    displayLarge = SipTypeTokens.DisplayLarge,
    displayMedium = SipTypeTokens.DisplayLargeMobile,
    displaySmall = SipTypeTokens.DisplaySmall,
    headlineLarge = SipTypeTokens.HeadlineLarge,
    headlineMedium = SipTypeTokens.HeadlineMedium,
    headlineSmall = SipTypeTokens.TitleLarge,
    titleLarge = SipTypeTokens.TitleLarge,
    titleMedium = SipTypeTokens.TitleMedium,
    titleSmall = SipTypeTokens.LabelLarge,
    bodyLarge = SipTypeTokens.BodyLarge,
    bodyMedium = SipTypeTokens.BodyMedium,
    bodySmall = SipTypeTokens.BodySmall,
    labelLarge = SipTypeTokens.LabelLarge,
    labelMedium = SipTypeTokens.LabelMedium,
    labelSmall = SipTypeTokens.LabelSmall,
)
