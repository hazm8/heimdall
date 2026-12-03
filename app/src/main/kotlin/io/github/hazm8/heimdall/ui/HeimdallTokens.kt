package io.github.hazm8.heimdall.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hazm8.heimdall.core.SessionStatus

/**
 * The Heimdall (top-screen) palette on dark surfaces, per the v0.1 grilling round
 * (GitHub #12): the light design-system surfaces are not used; the design system's
 * `HEIMDALL_VOID` is undefined, so the dark surfaces live here. One token object, one
 * line to change later.
 *
 * Fonts are the design system's IBM Plex, bundled via [HeimdallFonts].
 */
object HeimdallTokens {
    // Surfaces. Ground is the page; Card is the raised Session Panel and message row.
    val Ground = Color(0xFF0E1013)
    val Card = Color(0xFF161A1F)

    /** Tool activity: sunk *below* the Card, because it is the least important row. */
    val ToolTint = Color(0xFF111417)

    /** Reasoning: lifted above the Card, to read as thinking rather than speech. */
    val ReasoningTint = Color(0xFF1C222A)

    /** Tint behind the inline pending Approval: Card warmed towards Waiting. */
    val ApprovalTint = Color(0xFF2A2110)

    // Accent, focus, secondary.
    val Gold = Color(0xFFF2D42E)
    val Glint = Color(0xFFE6C800)
    val IceDeep = Color(0xFF3D8BB8)

    // Text.
    val Pearl = Color(0xFFF5F0E8)
    val Mist = Color(0xFFC8D4E0)

    /** Dimmed text: tool activity, which must not compete with the conversation. */
    val Dim = Color(0xFF7E8A96)

    // Session Status colours. Working and Waiting deliberately do NOT share a colour
    // (the design doc's §2.3 mapping is knowingly departed from): Working is calm
    // progress, Waiting is attention — for Heimdall that distinction is the point.
    val Idle = Mist
    val Working = Color(0xFFA8CCE6)
    val Waiting = Color(0xFFD99900)
    val Done = Color(0xFF5FD8A8)

    /** Red enough to read as failure on the dark Ground; the old #B33A00 disappeared. */
    val Error = Color(0xFFE8543A)

    /** Colour of a Session Status, for dots, borders and labels. */
    fun statusColor(status: SessionStatus): Color =
        when (status) {
            SessionStatus.Idle -> Idle
            SessionStatus.Working -> Working
            SessionStatus.Waiting -> Waiting
            SessionStatus.Done -> Done
            SessionStatus.Error -> Error
        }

    // Type scale (4dp baseline). Plex Sans carries the interface; Plex Mono carries
    // Session output, tool lines and the role stub above each Transcript row.
    val Title =
        TextStyle(
            fontFamily = HeimdallFonts.Sans,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 22.sp,
        )
    val Body =
        TextStyle(
            fontFamily = HeimdallFonts.Sans,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = 20.sp,
        )
    val Label =
        TextStyle(
            fontFamily = HeimdallFonts.Sans,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp,
        )

    /** The same label, for the one thing on screen that must catch the eye. */
    val LabelStrong = Label.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

    /** The role stub above a Transcript row: a byline, not speech. */
    val Stub =
        TextStyle(
            fontFamily = HeimdallFonts.Mono,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 14.sp,
        )
    val Mono =
        TextStyle(
            fontFamily = HeimdallFonts.Mono,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = 16.sp,
        )
    val MonoSmall =
        TextStyle(
            fontFamily = HeimdallFonts.Mono,
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = 14.sp,
        )
}

/** The 4dp spacing grid, named for the steps used in this app and no others. */
object HeimdallSpacing {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 24.dp
}

/** The one corner radius in the app: Cards, Deck cards and the Pair button. */
object HeimdallRadius {
    val Card = 10.dp
}
