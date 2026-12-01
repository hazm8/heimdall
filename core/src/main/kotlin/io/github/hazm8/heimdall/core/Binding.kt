package io.github.hazm8.heimdall.core

import kotlinx.serialization.Serializable

/**
 * A link between a physical control and an action in a given context.
 *
 * shortcut: action is a string identifier resolved by the app.
 * shortcut: for v0.1, actions are hard-coded; plugins register via a stub hook.
 */
@Serializable
data class Binding(
    /** The control this binding uses. */
    val control: String,
    /** The UI context where this binding applies. */
    val context: Context,
    /** The action to invoke (e.g. "DASHBOARD_NAV_UP", "FOCUS_SUBMIT_PROMPT"). */
    val action: String,
)
