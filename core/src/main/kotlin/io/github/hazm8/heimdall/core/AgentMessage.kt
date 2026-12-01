package io.github.hazm8.heimdall.core

/**
 * One entry in a Session's Transcript: a Prompt, an agent message or tool activity.
 *
 * See GLOSSARY.md:Transcript. The Transcript stream is separate from the Session
 * overview the Dashboard reads, so this type never appears on a Session.
 */
data class AgentMessage(
    /** Unique message ID from Hermes. */
    val id: String,
    /** Who produced this entry. */
    val role: AgentRole,
    /** The text the user sees. Tool activity may be summarised by Hermes. */
    val content: String,
    /** When Hermes produced this entry, in epoch milliseconds. */
    val timestamp: Long,
) {
    /** Who produced a Transcript entry. */
    enum class AgentRole {
        User,
        Agent,

        /** The agent's own thinking before it answers; quieter than speech on screen. */
        Reasoning,
        Tool,
    }
}
