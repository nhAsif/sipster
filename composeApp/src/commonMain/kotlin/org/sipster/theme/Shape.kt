package org.sipster.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * M3E squircle and pill shape scale (`8 / 12 / 16 / 24 / 28 / full dp`).
 * Rationale (R-11, R-31): Distinct radii separate grouped list rows (`8.dp` inner, `24.dp` outer),
 * cards (`24–28.dp`), and primary call pills (`full`) instead of making every surface pill-shaped.
 */
object SipShapeTokens {
    val ExtraSmall = RoundedCornerShape(8.dp)
    val Small = RoundedCornerShape(12.dp)
    val Medium = RoundedCornerShape(16.dp)
    val Large = RoundedCornerShape(24.dp)
    val ExtraLarge = RoundedCornerShape(28.dp)
    val Full = RoundedCornerShape(9999.dp)

    /** Top-grouped list/settings item shape (24dp top, 8dp bottom). */
    val GroupTop = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 8.dp, bottomEnd = 8.dp)

    /** Bottom-grouped list/settings item shape (8dp top, 24dp bottom). */
    val GroupBottom = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
}

object SipSpacing {
    val GutterXs = 4.dp
    val GutterSm = 8.dp
    val GutterMd = 12.dp
    val GutterLg = 16.dp
    val GutterXl = 24.dp
    val Section = 28.dp
    val PageMargin = 16.dp
}

val SipShapes = Shapes(
    extraSmall = SipShapeTokens.ExtraSmall,
    small = SipShapeTokens.Small,
    medium = SipShapeTokens.Medium,
    large = SipShapeTokens.Large,
    extraLarge = SipShapeTokens.ExtraLarge,
)
