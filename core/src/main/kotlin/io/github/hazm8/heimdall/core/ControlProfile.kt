package io.github.hazm8.heimdall.core

import kotlinx.serialization.Serializable

/**
 * A named collection of Bindings. See GLOSSARY.md:Binding.
 *
 * This is data plus a lookup rule. Loading a profile from storage happens in the
 * app, which owns the filesystem; `:core` stays free of I/O.
 */
@Serializable
data class ControlProfile(
    /** Profile name (e.g. "Default", "Competitive", "Navigation"). */
    val name: String,
    /** The set of bindings for this profile. */
    val bindings: List<Binding>,
) {
    /**
     * The Binding for a control in a context, or null when the profile has none.
     *
     * shortcut: one Binding per (control, context) pair; a later entry replaces an earlier one.
     */
    fun getBinding(
        controlId: String,
        context: Context,
    ): Binding? = bindings.find { it.control == controlId && it.context == context }

    companion object {
        /** The profile Heimdall ships with: enough to drive the Dashboard and Focus Mode. */
        fun defaultThor(): ControlProfile =
            ControlProfile(
                name = "Default",
                bindings =
                    listOf(
                        Binding(
                            control = "A_BUTTON",
                            context = Context.Dashboard,
                            action = "DASHBOARD_NAV_UP",
                        ),
                        Binding(
                            control = "B_BUTTON",
                            context = Context.Focus,
                            action = "FOCUS_SUBMIT_PROMPT",
                        ),
                    ),
            )
    }
}
