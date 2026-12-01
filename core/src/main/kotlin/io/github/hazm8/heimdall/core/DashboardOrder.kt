package io.github.hazm8.heimdall.core

/**
 * Dashboard order for a list of Sessions: grouped by Project (Projects keep their
 * first-appearance order), each parent immediately followed by its Subagents.
 *
 * The Dashboard draws one header per run of equal Project values, so every Session
 * of a Project must be contiguous in the result or a Project renders as two
 * headers. A Subagent whose parent is not on the list still gets a row, appended
 * after all grouped Sessions.
 */
fun List<Session>.dashboardOrder(): List<Session> {
    val byParent = groupBy { it.parentId }
    val ordered = mutableListOf<Session>()
    map { it.project }.distinct().forEach { project ->
        filter { it.project == project && it.parentId == null }.forEach { parent ->
            ordered += parent
            ordered += byParent[parent.id].orEmpty()
        }
    }
    val shown = ordered.map { it.id }.toSet()
    ordered += filter { it.parentId != null && it.id !in shown }
    return ordered
}
