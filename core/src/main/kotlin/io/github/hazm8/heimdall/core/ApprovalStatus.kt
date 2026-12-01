package io.github.hazm8.heimdall.core

/**
 * What an Approval request is doing. See GLOSSARY.md:Approval.
 */
enum class ApprovalStatus {
    Pending,
    Approved,
    Denied,
    ;

    /** True when the user must decide. */
    val demandsUserAction: Boolean
        get() = this == Pending
}
