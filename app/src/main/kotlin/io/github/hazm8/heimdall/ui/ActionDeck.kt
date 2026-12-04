package io.github.hazm8.heimdall.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hazm8.heimdall.core.Screen
import io.github.hazm8.heimdall.core.Session

/**
 * The Action Deck for the current context (the Selection or Focus Mode): two fixed
 * rows of three action cards — the slots never move, only their label and enabled
 * state change — a footer control-hint bar, and the parked carousel of placeholder
 * items at the bottom, disabled and non-interactive.
 */
@Composable
fun ActionDeck(
    state: HeimdallAppState,
    modifier: Modifier = Modifier,
    onComposingChange: (Boolean) -> Unit = {},
) {
    val session = state.selection()
    // Composing must give the Deck window focus or the IME never attaches to its field;
    // every other state must not, or touch on the Deck steals the D-pad.
    LaunchedEffect(state.composing) { onComposingChange(state.composing) }
    Column(modifier = modifier.fillMaxSize().background(HeimdallTokens.Ground).padding(HeimdallSpacing.Lg)) {
        ContextLine(state, session)
        session ?: return
        if (state.composing) {
            ComposeStrip(state)
        } else {
            val slots = deckSlots(state, session)
            DeckRow(slots.drop(0).take(3))
            DeckRow(slots.drop(3).take(3))
        }
        Spacer(Modifier.weight(1f))
        if (!state.composing) {
            ControlHints()
            ParkedCarousel()
        }
    }
}

/**
 * Composing: the six slots give way to one strip. The field takes focus here, but the
 * Thor's IME opens only on a tap (same as [SetupDeck]); nothing is sent until Send.
 */
@Composable
private fun ComposeStrip(state: HeimdallAppState) {
    Text(
        "Tap the field to type · Send from the keyboard or the card · Cancel discards",
        style = HeimdallTokens.Label,
        color = HeimdallTokens.Dim,
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = HeimdallSpacing.Sm),
        horizontalArrangement = Arrangement.spacedBy(HeimdallSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PromptField(state, Modifier.weight(1f))
        ActionCard(
            DeckAction("Send", "Prompt", state.draft.isNotBlank(), DeckAction.Role.Neutral) { state.sendPrompt() },
            Modifier.width(140.dp),
        )
        ActionCard(
            DeckAction("Cancel", "discard", true, DeckAction.Role.Neutral) { state.compose(false) },
            Modifier.width(140.dp),
        )
    }
}

/** The one field. It asks for focus, but the Thor's IME only opens on a tap. */
@Composable
private fun PromptField(
    state: HeimdallAppState,
    modifier: Modifier = Modifier,
) {
    val fieldFocus = remember { FocusRequester() }
    OutlinedTextField(
        value = state.draft,
        onValueChange = { state.draft = it },
        singleLine = true,
        textStyle = HeimdallTokens.Body.copy(color = HeimdallTokens.Pearl),
        placeholder = { Text("Type a Prompt", style = HeimdallTokens.Body, color = HeimdallTokens.Dim) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { state.sendPrompt() }),
        modifier = modifier.focusRequester(fieldFocus),
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedBorderColor = HeimdallTokens.Gold,
                unfocusedBorderColor = HeimdallTokens.Card,
                cursorColor = HeimdallTokens.Gold,
                focusedContainerColor = HeimdallTokens.Card,
                unfocusedContainerColor = HeimdallTokens.Card,
            ),
    )
    LaunchedEffect(Unit) { fieldFocus.requestFocus() }
}

@Composable
private fun ContextLine(
    state: HeimdallAppState,
    session: Session?,
) {
    if (session == null) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(HeimdallSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (state.screen == Screen.Focus) "Focus Mode:" else "Selection:",
            style = HeimdallTokens.Label,
            color = HeimdallTokens.Mist,
        )
        Text(
            text = session.title,
            style = HeimdallTokens.Label,
            color = HeimdallTokens.Pearl,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "· ${session.status.name}",
            style = HeimdallTokens.Label,
            color = HeimdallTokens.statusColor(session.status),
        )
        if (!state.connected) {
            Text(
                text = state.linkProblem ?: "Not connected",
                style = HeimdallTokens.Label,
                color = HeimdallTokens.Gold,
            )
        }
    }
}

/**
 * The six fixed slots, in mockup order. First two follow the task rule: Allow/Deny
 * while the Selection is Waiting on an Approval, Prompt/Interrupt otherwise.
 */
private fun deckSlots(
    state: HeimdallAppState,
    session: Session,
): List<DeckAction> {
    // The cards that need the PC grey out while the link is down; the local ones
    // (Focus, Back, Next Attention) keep working. Nothing is queued (issue #37).
    val linkUp = state.connected
    return listOf(
        answerSlot(state, session, linkUp),
        secondSlot(state, session, linkUp),
        viewSlot(state),
        DeckAction("Subagents", "nested view", enabled = false, role = DeckAction.Role.Placeholder) {},
        DeckAction("New Session", session.project.orEmpty(), enabled = false, role = DeckAction.Role.Placeholder) {},
        DeckAction("Next Attention", "jump", enabled = state.attentionCount > 0, role = DeckAction.Role.Neutral) {
            state.nextAttention()
        },
    )
}

/** Allow while an Approval waits, otherwise Prompt. Both need the link. */
private fun answerSlot(
    state: HeimdallAppState,
    session: Session,
    linkUp: Boolean,
): DeckAction =
    if (session.isWaitingOnApproval()) {
        DeckAction(
            "Allow",
            "Approval",
            enabled = linkUp,
            role = DeckAction.Role.Approve,
        ) { state.answerApproval(approve = true) }
    } else {
        DeckAction(
            "Prompt",
            "type a Prompt",
            enabled = linkUp,
            role = DeckAction.Role.Neutral,
        ) { state.compose(true) }
    }

/** Deny while an Approval waits, otherwise Interrupt. Both need the link. */
private fun secondSlot(
    state: HeimdallAppState,
    session: Session,
    linkUp: Boolean,
): DeckAction =
    if (session.isWaitingOnApproval()) {
        DeckAction(
            "Deny",
            "Approval",
            enabled = linkUp,
            role = DeckAction.Role.Deny,
        ) { state.answerApproval(approve = false) }
    } else {
        DeckAction(
            "Interrupt",
            "stop work",
            enabled = linkUp && session.canInterrupt(),
            role = DeckAction.Role.Neutral,
        ) {
            state.interrupt()
        }
    }

/** Focus Mode opens the Selection; Back returns to the Dashboard. Local, always live. */
private fun viewSlot(state: HeimdallAppState): DeckAction =
    if (state.screen == Screen.Focus) {
        DeckAction("Back", "to Dashboard", enabled = true, role = DeckAction.Role.Neutral) { state.back() }
    } else {
        DeckAction("Focus", "open Transcript", enabled = true, role = DeckAction.Role.Neutral) { state.openFocus() }
    }

/** One deck row: exactly three cards, positions fixed. */
@Composable
private fun DeckRow(actions: List<DeckAction>) {
    Row(horizontalArrangement = Arrangement.spacedBy(HeimdallSpacing.Md), modifier = Modifier.fillMaxWidth()) {
        actions.forEach { action ->
            ActionCard(action, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ActionCard(
    action: DeckAction,
    modifier: Modifier = Modifier,
) {
    val enabledColor = action.role.color
    Column(
        modifier =
            modifier
                .height(96.dp)
                .alpha(if (action.enabled) 1f else 0.35f)
                .background(HeimdallTokens.Card, RoundedCornerShape(HeimdallRadius.Card))
                .border(
                    width = 1.dp,
                    color = if (action.enabled) enabledColor else HeimdallTokens.Card,
                    shape = RoundedCornerShape(HeimdallRadius.Card),
                ).clickable(enabled = action.enabled) { action.onClick() }
                .padding(HeimdallSpacing.Md),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = action.label,
            style = HeimdallTokens.Title,
            color = if (action.enabled) enabledColor else HeimdallTokens.Mist,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = action.subtitle,
            style = HeimdallTokens.Label,
            color = HeimdallTokens.Mist,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ControlHints() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = HeimdallSpacing.Sm),
        horizontalArrangement = Arrangement.spacedBy(HeimdallSpacing.Lg),
    ) {
        Text(text = "D-pad / left stick: move", style = HeimdallTokens.Label, color = HeimdallTokens.Mist)
        Text(text = "Right stick: scroll", style = HeimdallTokens.Label, color = HeimdallTokens.Mist)
        Text(text = "A: open", style = HeimdallTokens.Label, color = HeimdallTokens.Mist)
        Text(text = "B: back", style = HeimdallTokens.Label, color = HeimdallTokens.Mist)
        Text(text = "L/R: step · triggers: Project", style = HeimdallTokens.Label, color = HeimdallTokens.Mist)
    }
}

/** Placeholder "coming later" items: disabled, non-interactive, clearly parked. */
@Composable
private fun ParkedCarousel() {
    val parked = listOf("Replay", "Switch Project", "Session Templates", "Filters")
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(HeimdallSpacing.Md),
    ) {
        items(parked, key = { it }) { name ->
            Column(
                modifier =
                    Modifier
                        .alpha(0.35f)
                        .height(64.dp)
                        .background(HeimdallTokens.Card, RoundedCornerShape(HeimdallRadius.Card))
                        .padding(horizontal = HeimdallSpacing.Lg, vertical = HeimdallSpacing.Md),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(text = name, style = HeimdallTokens.Label, color = HeimdallTokens.Pearl, maxLines = 1)
                Text(text = "coming later", style = HeimdallTokens.MonoSmall, color = HeimdallTokens.Mist)
            }
        }
    }
}

/** One of the six fixed deck slots. The position is the list index; only this changes. */
private class DeckAction(
    val label: String,
    val subtitle: String,
    val enabled: Boolean,
    val role: Role,
    val onClick: () -> Unit,
) {
    enum class Role(
        val color: Color,
    ) {
        Approve(HeimdallTokens.Done),
        Deny(HeimdallTokens.Error),
        Neutral(HeimdallTokens.Gold),
        Placeholder(HeimdallTokens.Card),
    }
}
