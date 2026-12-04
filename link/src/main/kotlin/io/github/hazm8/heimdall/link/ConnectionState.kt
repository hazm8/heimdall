package io.github.hazm8.heimdall.link

/**
 * What the link to Bifrost is doing, as the UI needs to know it.
 *
 * The connection owns the socket, so it owns this story: the first dial, a live
 * socket, a socket that died and is being replaced, and a link that never came up.
 * The UI reads this flow and nothing else — it never has to guess whether a dead
 * socket is being reused.
 *
 * A revoked Device is not retried, so it is a [NotConnected] reason rather than a
 * state of its own: [NotConnected.Reason.Revoked] sends the app back to Setup.
 */
sealed interface ConnectionState {
    /** The first dial is in flight: this Device has never been connected. */
    data object Connecting : ConnectionState

    /** The socket is up. */
    data object Connected : ConnectionState

    /**
     * The socket died and the link is being rebuilt.
     *
     * @property attempt which re-dial this is, counting from 1. The top screen
     *   shows it so the user can see the link is trying.
     */
    data class Reconnecting(
        val attempt: Int,
    ) : ConnectionState

    /**
     * The link is not up and is not being rebuilt.
     *
     * @property reason why, in terms the user can read.
     */
    data class NotConnected(
        val reason: Reason,
    ) : ConnectionState {
        /** Why the link is not up. */
        sealed interface Reason {
            /**
             * Bifrost could not be reached, or refused the upgrade.
             *
             * @property detail what happened, in a sentence the user can read.
             */
            data class Unreachable(
                val detail: String,
            ) : Reason

            /**
             * Bifrost refused this Device: its token was revoked, so the app pairs
             * again instead of reconnecting. Never retried.
             */
            data object Revoked : Reason
        }
    }
}
