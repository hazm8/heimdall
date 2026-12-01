package io.github.hazm8.heimdall.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.hazm8.heimdall.R

/**
 * IBM Plex, bundled from `third_party/ibm-plex` (SIL OFL 1.1): the design system's type,
 * so the UI looks the same on every device instead of following the system font.
 */
object HeimdallFonts {
    val Sans =
        FontFamily(
            Font(R.font.ibm_plex_sans_regular, FontWeight.Normal),
            Font(R.font.ibm_plex_sans_medium, FontWeight.Medium),
            Font(R.font.ibm_plex_sans_semibold, FontWeight.SemiBold),
        )

    val Mono =
        FontFamily(
            Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
            Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
        )
}
