package io.github.nanunic9379.rideplan.widget

/** Sizes shared by the Glance widget and its preview, so what the rider sets up is what the home screen draws (#695). */
object WidgetStyle {
    const val CELL_GAP_DP = 6
    const val LOGO_DP = 16
    const val LABEL_ICON_DP = 12
    const val HEADER_ICON_DP = 11
    const val BUTTON_ICON_DP = 14
    const val TILE_DP = 30
    const val TILE_COMPACT_DP = 22
    const val HEADER_SP = 12
    const val TRAILING_SP = 11
    const val BUTTON_SP = 13
    const val BUTTON_VPAD_DP = 5
    const val LINE_SP = 15
    const val LINK_SP = 13

    /** The fill bar of "Fuel left" (#878). */
    const val BAR_DP = 5

    /** "Go to" tiles (#755): the two-line tile of 4x2 and taller, and the one-line chips of the small sizes. */
    const val PLACE_TILE_DP = 40
    const val PLACE_CHIP_2X1_DP = 40
    const val PLACE_CHIP_2X2_DP = 24
    const val PLACE_CHIP_4X1_DP = 30
    const val PLACE_ICON_DP = 16
    const val PLACE_SP = 13

    /** Text sizes in sp: labels 12 (was 10), values 17 (was 14), the hero value 26 (was 26). */
    fun size(role: WidgetRole, muted: Boolean): Int = when (role) {
        WidgetRole.HERO -> if (muted) 17 else 26
        WidgetRole.TITLE -> 22
        WidgetRole.COMPACT -> 20
        WidgetRole.VALUE -> if (muted) 13 else 17
        WidgetRole.SMALL -> if (muted) 12 else 15
        WidgetRole.LABEL -> 12
        WidgetRole.NOTE -> 16
    }
}
