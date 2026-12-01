package io.github.hazm8.heimdall.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.Session

/**
 * Focus Mode: the full top-screen view of the Selection's Transcript, replacing the
 * Dashboard. The pending Approval renders inline; the Action Deck resolves it.
 */
@Composable
fun FocusMode(
    state: HeimdallAppState,
    modifier: Modifier = Modifier,
) {
    val session = state.selection()
    Column(modifier = modifier.fillMaxSize()) {
        FocusBar(session)
        if (session == null) return
        Transcript(state, session)
    }
}

@Composable
private fun FocusBar(session: Session?) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(HeimdallTokens.Card)
                .padding(horizontal = HeimdallSpacing.Lg, vertical = HeimdallSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HeimdallSpacing.Sm),
    ) {
        if (session == null) return@Row
        Text(
            text = session.title,
            style = HeimdallTokens.Title,
            color = HeimdallTokens.Pearl,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(text = session.project.orEmpty(), style = HeimdallTokens.Label, color = HeimdallTokens.Mist)
        Spacer(Modifier.weight(1f))
        StatusLabel(session.status)
    }
}

/** The Transcript: a User row, agent rows, tool rows, and the pending Approval inline. */
@Composable
private fun Transcript(
    state: HeimdallAppState,
    session: Session,
) {
    val messages = state.transcripts[session.id].orEmpty()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = HeimdallSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Sm),
    ) {
        items(messages, key = { it.id }) { message ->
            MessageRow(message)
        }
        if (session.isWaitingOnApproval()) {
            item(key = "approval") { ApprovalCard(state, session) }
        }
    }
}

@Composable
private fun MessageRow(message: AgentMessage) {
    val accent =
        when (message.role) {
            AgentMessage.AgentRole.User -> HeimdallTokens.Gold
            AgentMessage.AgentRole.Tool -> HeimdallTokens.Mist
            AgentMessage.AgentRole.Agent -> Color.Transparent
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(HeimdallTokens.Card, RoundedCornerShape(6.dp))
                .border(width = 3.dp, color = accent, shape = RoundedCornerShape(6.dp)),
    ) {
        Text(
            text =
                when (message.role) {
                    AgentMessage.AgentRole.Tool -> "tool · ${message.content}"
                    AgentMessage.AgentRole.User -> "you · ${message.content}"
                    AgentMessage.AgentRole.Agent -> message.content
                },
            style = if (message.role == AgentMessage.AgentRole.Tool) HeimdallTokens.Mono else HeimdallTokens.Body,
            color = if (message.role == AgentMessage.AgentRole.Tool) HeimdallTokens.Mist else HeimdallTokens.Pearl,
            modifier = Modifier.padding(HeimdallSpacing.Md),
        )
    }
}

/** The pending Approval, rendered inline in the Transcript. */
@Composable
private fun ApprovalCard(
    state: HeimdallAppState,
    session: Session,
) {
    val request = state.transcripts[session.id].orEmpty().lastOrNull { it.content.startsWith("Approval requested") }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(HeimdallTokens.ApprovalTint, RoundedCornerShape(8.dp))
                .border(width = 1.dp, color = HeimdallTokens.Waiting, shape = RoundedCornerShape(8.dp))
                .padding(HeimdallSpacing.Md),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Xs),
    ) {
        Text(text = "Approval requested", style = HeimdallTokens.Title, color = HeimdallTokens.Waiting)
        Text(
            text = request?.content?.removePrefix("Approval requested: ").orEmpty(),
            style = HeimdallTokens.Mono,
            color = HeimdallTokens.Pearl,
        )
        Text(
            text = "Decide on the Action Deck below.",
            style = HeimdallTokens.Label,
            color = HeimdallTokens.Mist,
        )
    }
}
