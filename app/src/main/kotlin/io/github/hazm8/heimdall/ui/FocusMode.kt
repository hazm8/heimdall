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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
        state.refusals[session.id]?.let { refusal ->
            RefusalNote(refusal, Modifier.padding(HeimdallSpacing.Lg))
        }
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
    val listState = rememberLazyListState()
    // Catch up, don't scroll: the view opens on the newest row. The index is driven by the
    // data itself — messages.size plus the Approval row — because layoutInfo's item count
    // is still 0 on first arrival and relying on it landed the view at the top. Only the
    // first arrival jumps, so reading back through a live Session is not yanked to the
    // bottom.
    var landed by remember(session.id) { mutableStateOf(false) }
    val lastIndex = transcriptLastIndex(messages.size, session.isWaitingOnApproval())
    LaunchedEffect(lastIndex) {
        if (landed || lastIndex == 0) return@LaunchedEffect
        listState.scrollToItem(lastIndex - 1)
        landed = true
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = HeimdallSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Sm),
    ) {
        items(messages, key = { it.id }) { message ->
            MessageRow(message, session.profile)
        }
        if (session.isWaitingOnApproval()) {
            item(key = "approval") { ApprovalCard(state, session) }
        }
    }
}

/**
 * The index of the Transcript's newest row in the list: one per message, plus the pending
 * Approval row when it renders. Focus Mode jumps to this on first arrival, so it is pure
 * and unit-tested — the landing must never depend on what the list has laid out so far.
 */
internal fun transcriptLastIndex(
    messageCount: Int,
    waitingOnApproval: Boolean,
): Int = messageCount + if (waitingOnApproval) 1 else 0

/**
 * One Transcript row. Speech reads as speech: a role stub above the text, the agent named
 * by its Profile. Tool activity sinks into the background, and reasoning sits on its own
 * tint so thinking is never mistaken for an answer.
 */
@Composable
private fun MessageRow(
    message: AgentMessage,
    profile: String,
) {
    val isTool = message.role == AgentMessage.AgentRole.Tool
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tintFor(message.role), RoundedCornerShape(6.dp))
                .border(width = 3.dp, color = accentFor(message.role), shape = RoundedCornerShape(6.dp))
                .padding(HeimdallSpacing.Md),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Xs),
    ) {
        if (!isTool) {
            val isUser = message.role == AgentMessage.AgentRole.User
            Text(
                text = if (isUser) "you" else profile,
                style = HeimdallTokens.Stub,
                color = if (isUser) HeimdallTokens.Gold else HeimdallTokens.Mist,
            )
        }
        Text(
            text = message.content,
            style = if (isTool) HeimdallTokens.Mono else HeimdallTokens.Body,
            color = textColorFor(message.role),
        )
    }
}

/** Tool rows sink below the Card; reasoning lifts above it; speech sits on it. */
private fun tintFor(role: AgentMessage.AgentRole): Color =
    when (role) {
        AgentMessage.AgentRole.Tool -> HeimdallTokens.ToolTint
        AgentMessage.AgentRole.Reasoning -> HeimdallTokens.ReasoningTint
        else -> HeimdallTokens.Card
    }

/** Only the user's own words carry the accent rule. */
private fun accentFor(role: AgentMessage.AgentRole): Color =
    if (role == AgentMessage.AgentRole.User) HeimdallTokens.Gold else Color.Transparent

/** Tool activity is dimmed; reasoning is muted; answers are full strength. */
private fun textColorFor(role: AgentMessage.AgentRole): Color =
    when (role) {
        AgentMessage.AgentRole.Tool -> HeimdallTokens.Dim
        AgentMessage.AgentRole.Reasoning -> HeimdallTokens.Mist
        else -> HeimdallTokens.Pearl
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
