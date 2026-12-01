package io.github.hazm8.heimdall.core

/**
 * The current screen shown on the top display. See ARCHITECTURE.md.
 *
 * Notes:
 * - This is a thin mapping layer over the UI state.
 * - The bottom screen (Action Deck) is not modeled here; it's always present.
 */
enum class Screen {
    Dashboard,
    Focus,
    ;

    /** True when the user's eyes are required for a decision. */
    val demandsAttention: Boolean
        get() = this == Focus
}
