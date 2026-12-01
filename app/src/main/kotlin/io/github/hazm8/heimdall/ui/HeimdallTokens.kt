package io.github.hazm8.heimdall.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hazm8.heimdall.core.SessionStatus

/**
 * The Heimdall (top-screen) palette on dark surfaces, per the v0.1 grilling round
 * (GitHub #12): the light design-system surfaces are not used; the design system's
 * `HEIMDALL_VOID` is undefined, so the two dark surfaces live here. One token
 * object, one line to change later.
 *
 * Fonts: IBM Plex is not bundled, so the system sans, serif and mono families stand
 * in (see the design-system pass depth note in the v0.1 map).
 */
object HeimdallTokens {
    // Surfaces: the only two dark tokens in the app.
    val Ground = Color(0xFF0E1013)
    val Card = Color(0xFF161A1F)

    /** Tint behind the inline pending Approval: Card warmed towards Waiting. */
    val ApprovalTint = Color(0xFF2A2110)

    // Accent, focus, secondary.
    val Gold = Color(0xFFF2D42E)
    val Glint = Color(0xFFE6C800)
    val IceDeep = Color(0xFF3D8BB8)

    // Text.
    val Pearl = Color(0xFFF5F0E8)
    val Mist = Color(0xFFC8D4E0)

    // Session Status colours. Working and Waiting deliberately do NOT share a colour
    // (the design doc's §2.3 mapping is knowingly departed from): Working is calm
    // progress, Waiting is attention — for Heimdall that distinction is the point.
    val Idle = Mist
    val Working = Color(0xFFA8CCE6)
    val Waiting = Color(0xFFD99900)
    val Done = Color(0xFF5FD8A8)
    val Error = Color(0xFFB33A00)

    /** Colour of a Session Status, for dots, borders and labels. */
    fun statusColor(status: SessionStatus): Color =
        when (status) {
            SessionStatus.Idle -> Idle
            SessionStatus.Working -> Working
            SessionStatus.Waiting -> Waiting
            SessionStatus.Done -> Done
            SessionStatus.Error -> Error
        }

    // Type scale (4dp baseline). Display serif names Projects and Sessions; mono
    // carries Session output and Transcript tool lines.
    val Display =
        TextStyle(fontFamily = FontFamily.Serif, fontSize = 20.sp, fontWeight = FontWeight.Medium, lineHeight = 28.sp)
    val Title =
        TextStyle(
            fontFamily = FontFamily.Default,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 22.sp,
        )
    val Body =
        TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp)
    val Label =
        TextStyle(fontFamily = FontFamily.Default, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp)
    val Mono =
        TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = 16.sp,
        )
    val MonoSmall =
        TextStyle(
            fontFamily = FontFamily.Monospace,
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
