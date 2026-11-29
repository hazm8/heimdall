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
}
