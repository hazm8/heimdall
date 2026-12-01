package io.github.hazm8.heimdall.core

import kotlinx.serialization.Serializable

/**
 * A physical control on the Thor. See ARCHITECTURE.md.
 *
 * shortcut: vendorId and productId are hex strings from HID reports.
 * shortcut: threshold is 0.0–1.0 for analog triggers/sticks.
 */
@Serializable
data class Control(
    /** Unique control identifier. */
    val id: String,
    /** Human-readable name (e.g. "A Button"). */
    val name: String,
    /** Vendor ID as hex string (e.g. "046d"). */
    val vendorId: String,
    /** Product ID as hex string (e.g. "c21e"). */
    val productId: String,
    /** True for analog inputs (triggers, sticks). */
    val analog: Boolean = false,
    /** Threshold for analog controls (0.0–1.0). Default 0.5. */
    val threshold: Double = 0.5,
) {
    /** True when this control should be treated as digital. */
    fun isDigital(): Boolean = !analog
}
