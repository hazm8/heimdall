package io.github.hazm8.heimdall.core

/**
 * What a Session is doing right now. See GLOSSARY.md for the meaning of each status.
 */
enum class SessionStatus {
    Idle,
    Working,
    Waiting,
    Done,
    Error,
    ;

    /** True when the status alone asks for the user's eyes, whatever else is going on. */
    val demandsAttention: Boolean
        get() = this == Waiting || this == Error

    /**
     * True while the Session is attached and can still take work: Idle, Working or Waiting.
     *
     * Done and Error are historical. They stay in the stored list but leave the Dashboard,
     * so `HermesGateway.listLiveSessions` is exactly the tab's contents.
     */
    val isLive: Boolean
        get() =
            when (this) {
                Idle, Working, Waiting -> true
                Done, Error -> false
            }
}
