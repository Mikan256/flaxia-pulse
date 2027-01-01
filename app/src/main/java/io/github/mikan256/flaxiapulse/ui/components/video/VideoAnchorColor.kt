package io.github.mikan256.flaxiapulse.ui.components.video

import androidx.compose.ui.graphics.Color
import io.github.mikan256.flaxiapulse.util.MediaAnchorFormat

/** Palette shared by timeline dots, overlay chips, and panel rows. */
internal fun videoAnchorColor(color: String?): Color? = when (color?.lowercase()) {
    MediaAnchorFormat.COLOR_WHITE -> Color(0xFFF8FAFC)
    MediaAnchorFormat.COLOR_RED -> Color(0xFFEF4444)
    MediaAnchorFormat.COLOR_ORANGE -> Color(0xFFF97316)
    MediaAnchorFormat.COLOR_YELLOW -> Color(0xFFEAB308)
    MediaAnchorFormat.COLOR_GREEN -> Color(0xFF22C55E)
    MediaAnchorFormat.COLOR_BLUE -> Color(0xFF3B82F6)
    MediaAnchorFormat.COLOR_PURPLE -> Color(0xFF8B5CF6)
    MediaAnchorFormat.COLOR_PINK -> Color(0xFFEC4899)
    MediaAnchorFormat.COLOR_GRAY -> Color(0xFF6B7280)
    else -> null
}
