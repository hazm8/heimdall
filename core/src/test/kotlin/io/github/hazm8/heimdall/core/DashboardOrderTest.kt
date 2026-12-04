package io.github.hazm8.heimdall.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * The Dashboard draws one header per run of equal Project values, so a Project
 * split into two runs would render as two headers. These tests are the guard for
 * the six-header Dashboard the mock-data seed once produced.
 */
class DashboardOrderTest {
    @Test
    fun `an empty list orders to an empty list`() {
        assertEquals(emptyList<Session>(), emptyList<Session>().dashboardOrder())
    }

    @Test
    fun `each Project appears as one contiguous run`() {
        val ordered =
            listOf(
                session("p-0", project = "Bambi"),
                session("p-3", project = "Daughters of Eden"),
                session("p-4", project = "Hades"),
                session("p-5", project = "Bambi"),
                session("p-8", project = "Daughters of Eden"),
                session("p-9", project = "Hades"),
            ).dashboardOrder()

        val projects = ordered.map { it.project }
        var runs = 0
        var previous: String? = null
        projects.forEach { project ->
            if (project != previous) runs++
            previous = project
        }
        assertEquals(3, runs, "three Projects, three header runs")
        assertEquals(listOf("Bambi", "Bambi", "Daughters of Eden", "Daughters of Eden", "Hades", "Hades"), projects)
    }

    @Test
    fun `a Subagent follows its parent inside its Project`() {
        val ordered =
            listOf(
                session("parent-a", project = "Bambi"),
                session("parent-b", project = "Bambi"),
                session("sub-b", parentId = "parent-b", project = "Bambi"),
            ).dashboardOrder()

        assertEquals(listOf("parent-a", "parent-b", "sub-b"), ordered.map { it.id })
    }

    @Test
    fun `a Subagent whose parent is missing still gets a row`() {
        val ordered =
            listOf(
                session("parent", project = "Bambi"),
                session("orphan", parentId = "gone", project = "Hades"),
            ).dashboardOrder()

        assertEquals(listOf("parent", "orphan"), ordered.map { it.id })
    }

    @Test
    fun `Sessions without a Project keep their own run`() {
        val ordered =
            listOf(
                session("named", project = "Bambi"),
                session("unnamed", project = null),
            ).dashboardOrder()

        assertEquals(listOf("named", "unnamed"), ordered.map { it.id })
    }

    @Test
    fun `Sessions without a Project come last, even when listed first`() {
        val ordered =
            listOf(
                session("unnamed", project = null),
                session("bambi", project = "Bambi"),
                session("hades", project = "Hades"),
            ).dashboardOrder()

        assertEquals(listOf("bambi", "hades", "unnamed"), ordered.map { it.id })
    }

    private fun session(
        id: String,
        parentId: String? = null,
        project: String? = null,
    ): Session =
        Session(
            id = id,
            title = id,
            status = SessionStatus.Idle,
            parentId = parentId,
            project = project,
            demandsAttention = false,
        )
}
