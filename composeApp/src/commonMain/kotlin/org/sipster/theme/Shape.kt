package org.sipster.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive shape & spacing scale.
 *
 * `SipShapes` maps to standard M3 corner roles (`4 / 8 / 12 / 16 / 28 dp`), while grouped list
 * tokens (`GroupTop`, `GroupBottom`, `GroupMiddle`) give segmented cards crisp M3 Expressive
 * `24.dp` outer corners and `4.dp` inner seams.
 */
object SipShapeTokens {
    val ExtraSmall = RoundedCornerShape(4.dp)
    val Small = RoundedCornerShape(8.dp)
    val Medium = RoundedCornerShape(12.dp)
    val Large = RoundedCornerShape(16.dp)
    val LargeIncreased = RoundedCornerShape(20.dp)
    val Card = RoundedCornerShape(24.dp)
    val ExtraLarge = RoundedCornerShape(28.dp)
    val ExtraLargeIncreased = RoundedCornerShape(32.dp)
    val Full = RoundedCornerShape(9999.dp)

    /** Top-grouped list/settings item shape (24dp top, 4dp bottom). */
    val GroupTop = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 4.dp, bottomEnd = 4.dp)

    /** Middle-grouped list/settings item shape (4dp corners). */
    val GroupMiddle = RoundedCornerShape(4.dp)

    /** Bottom-grouped list/settings item shape (4dp top, 24dp bottom). */
    val GroupBottom = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 24.dp, bottomEnd = 24.dp)

    /** Returns the canonical M3 Expressive segmented card shape for [index] within [totalCount] items. */
    fun groupedListShape(index: Int, totalCount: Int): Shape = when {
        totalCount <= 1 -> Card
        index == 0 -> GroupTop
        index == totalCount - 1 -> GroupBottom
        else -> GroupMiddle
    }
}

object SipSpacing {
    // M3 8dp-based spacing tokens
    val Space50 = 4.dp
    val Space100 = 8.dp
    val Space150 = 12.dp
    val Space200 = 16.dp
    val Space300 = 24.dp
    val Space400 = 32.dp
    val Space600 = 48.dp

    // Legacy semantic aliases
    val GutterXs = Space50
    val GutterSm = Space100
    val GutterMd = Space150
    val GutterLg = Space200
    val GutterXl = Space300
    val Section = 28.dp
    val PageMargin = Space200
}

val SipShapes = Shapes(
    extraSmall = SipShapeTokens.ExtraSmall,
    small = SipShapeTokens.Small,
    medium = SipShapeTokens.Medium,
    large = SipShapeTokens.Large,
    extraLarge = SipShapeTokens.ExtraLarge,
)
