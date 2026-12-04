package io.github.hazm8.heimdall.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hazm8.heimdall.core.Screen
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import kotlinx.coroutines.delay
import kotlin.math.abs

/** One 60 Hz frame, in milliseconds: how often the right stick's scroll is drained. */
private const val FRAME_MS = 16f

/** Fraction of the gap to the stick's target speed closed each frame. */
private const val SCROLL_EASE = 0.15f

/** Below this speed, in pixels per frame, the eased scroll is treated as stopped. */
private const val SCROLL_STOP = 0.2f

/** How far the stale Dashboard or Focus Mode dims while the link is rebuilt. */
private const val RECONNECTING_DIMMED = 0.45f

/**
 * The top screen: Dashboard or Focus Mode, a full replacement for the Selection.
 * See GLOSSARY.md:Dashboard, GLOSSARY.md:Focus Mode.
 */
@Composable
fun TopScreen(
    state: HeimdallAppState,
    onRepair: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().background(HeimdallTokens.Ground)) {
        TopBar(state)
        when (state.topScreenMode) {
            TopScreenMode.Connecting -> Connecting(Modifier.fillMaxHeight())
            TopScreenMode.NotConnected -> NotConnected(state, onRepair, Modifier.fillMaxHeight())
            TopScreenMode.Reconnecting -> {
                ReconnectBanner(state.linkProblem.orEmpty())
                // The user can still read what they were reading; it is stale, so it dims.
                LiveScreen(state, Modifier.fillMaxHeight().alpha(RECONNECTING_DIMMED))
            }
            TopScreenMode.Live -> LiveScreen(state, Modifier.fillMaxHeight())
        }
    }
}

/** The Dashboard or Focus Mode, whichever the user was reading. */
@Composable
private fun LiveScreen(
    state: HeimdallAppState,
    modifier: Modifier = Modifier,
) {
    when (state.screen) {
        Screen.Dashboard -> Dashboard(state, modifier)
        Screen.Focus -> FocusMode(state, modifier)
    }
}

/** "Reconnecting… try N": gold, over the dimmed screen, never taking it. */
@Composable
private fun ReconnectBanner(text: String) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(HeimdallTokens.Card)
                .padding(horizontal = HeimdallSpacing.Lg, vertical = HeimdallSpacing.Sm),
    ) {
        Text(text = text, style = HeimdallTokens.LabelStrong, color = HeimdallTokens.Gold)
    }
}

/** First listing in flight: the Thor's own first connect costs one upstream dial. */
@Composable
private fun Connecting(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(HeimdallSpacing.Xl),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Sm),
    ) {
        Text("Connecting to Bifrost…", style = HeimdallTokens.Title, color = HeimdallTokens.Gold)
        Text("The PC is minting this device a ticket.", style = HeimdallTokens.Body, color = HeimdallTokens.Mist)
    }
}

/**
 * The PC is off, Bifrost is down, or the token was revoked. No mock Sessions stand in
 * for the real ones: the user is told what happened and can try again or re-pair.
 */
@Composable
private fun NotConnected(
    state: HeimdallAppState,
    onRepair: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(HeimdallSpacing.Xl),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Md),
    ) {
        Text("Not connected", style = HeimdallTokens.Title, color = HeimdallTokens.Error)
        Text(state.linkProblem.orEmpty(), style = HeimdallTokens.Body, color = HeimdallTokens.Mist)
        Text(
            "Check Bifrost on the PC, then try again. If this device was revoked, pair again.",
            style = HeimdallTokens.Label,
            color = HeimdallTokens.Dim,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(HeimdallSpacing.Md)) {
            PanelAction("Try now") { state.tryNow() }
            PanelAction("Pair again") { onRepair() }
        }
    }
}

/** A tappable card in the same shape as a Session Panel, for the two recovery actions. */
@Composable
private fun PanelAction(
    label: String,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = HeimdallTokens.LabelStrong,
        color = HeimdallTokens.Gold,
        modifier =
            Modifier
                .border(1.dp, HeimdallTokens.Gold, RoundedCornerShape(8.dp))
                .clickable { onClick() }
                .padding(horizontal = HeimdallSpacing.Lg, vertical = HeimdallSpacing.Sm),
    )
}

@Composable
private fun TopBar(state: HeimdallAppState) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(
                    HeimdallTokens.Card,
                ).padding(horizontal = HeimdallSpacing.Lg, vertical = HeimdallSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HeimdallSpacing.Sm),
    ) {
        BarLabel("HEIMDALL", HeimdallTokens.Gold)
        if (state.deviceName.isNotEmpty()) BarLabel("Bifrost · ${state.deviceName}", HeimdallTokens.Mist)
        if (state.role.isNotEmpty()) BarLabel(state.role.replaceFirstChar { it.uppercase() }, HeimdallTokens.Mist)
        Spacer(Modifier.weight(1f))
        if (state.composing) BarLabel("Composing", HeimdallTokens.Gold, strong = true)
        if (state.errorCount > 0) BarLabel("${state.errorCount} Error", HeimdallTokens.Error, strong = true)
        BarLabel("${state.attentionCount} need Attention", HeimdallTokens.Waiting)
    }
}

/** The Dashboard: Session Panels grouped by Project, Subagents indented under parents. */
@Composable
private fun Dashboard(
    state: HeimdallAppState,
    modifier: Modifier = Modifier,
) {
    val rows = state.dashboardSessions()
    val listState = rememberLazyListState()
    // The Selection moves through a still list; the list only scrolls to bring it back
    // into view. The right stick scrolls the list on its own (see scrollVelocity).
    LaunchedEffect(state.selectionId) { revealSelection(state.selectionId, rows, listState) }
    LaunchedEffect(Unit) { drainStickScroll(state, listState) }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth().padding(horizontal = HeimdallSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Sm),
    ) {
        itemsIndexed(rows, key = { _, session -> session.id }) { index, session ->
            val previous = rows.getOrNull(index - 1)
            if (previous == null || previous.project != session.project) {
                ProjectHeader(session.project ?: "No Project")
            }
            SessionPanel(
                session = session,
                refusal = state.refusals[session.id],
                selected = session.id == state.selectionId,
                indented = session.parentId != null,
                onSelect = { state.select(session.id) },
                onOpen = {
                    state.select(session.id)
                    state.openFocus()
                },
            )
        }
    }
}

@Composable
private fun ProjectHeader(project: String) {
    Text(
        text = project.uppercase(),
        style = HeimdallTokens.Label,
        color = HeimdallTokens.Mist,
        modifier = Modifier.padding(top = HeimdallSpacing.Md),
    )
}

/** One Session Panel: name, Attention, status colour and label, latest output. */
@Composable
private fun SessionPanel(
    session: Session,
    refusal: Refusal?,
    selected: Boolean,
    indented: Boolean,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
) {
    val statusColor = HeimdallTokens.statusColor(session.status)
    Row(
        modifier =
            Modifier
                .padding(start = if (indented) HeimdallSpacing.Xl else 0.dp)
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .background(HeimdallTokens.Card, RoundedCornerShape(8.dp))
                .border(
                    width = 2.dp,
                    color = if (selected) HeimdallTokens.Glint else Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                ).pointerInput(session.id) {
                    detectTapGestures(
                        onTap = { onSelect() },
                        onDoubleTap = { onOpen() },
                    )
                },
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(statusColor))
        PanelBody(session, refusal)
    }
}

@Composable
private fun PanelBody(
    session: Session,
    refusal: Refusal?,
) {
    Column(Modifier.padding(HeimdallSpacing.Md).fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HeimdallSpacing.Sm),
        ) {
            Text(
                text = session.title,
                style = HeimdallTokens.Title,
                color = HeimdallTokens.Pearl,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (session.demandsAttention) AttentionTag()
            Spacer(Modifier.weight(1f))
            StatusLabel(session.status)
        }
        Text(
            text = session.preview.orEmpty(),
            style = HeimdallTokens.Mono,
            color = HeimdallTokens.Mist,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (refusal != null) RefusalNote(refusal, Modifier.padding(top = HeimdallSpacing.Sm))
    }
}

/**
 * The PC's refusal, in the same voice as the "Not connected" panel: what the user
 * asked for, then the PC's own reason, then what it means for this Session.
 */
@Composable
internal fun RefusalNote(
    refusal: Refusal,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Xs),
    ) {
        Text(text = refusal.call.title, style = HeimdallTokens.Title, color = HeimdallTokens.Error)
        Text(text = refusal.reason, style = HeimdallTokens.Body, color = HeimdallTokens.Mist)
        Text(
            text = "${refusal.call.method} was refused. This note clears when the Session's next call succeeds.",
            style = HeimdallTokens.Label,
            color = HeimdallTokens.Dim,
        )
    }
}

@Composable
private fun AttentionTag() {
    Text(
        text = "ATTENTION",
        style = HeimdallTokens.MonoSmall,
        color = Color.Black,
        modifier =
            Modifier
                .background(HeimdallTokens.Waiting, RoundedCornerShape(4.dp))
                .padding(horizontal = HeimdallSpacing.Xs, vertical = 2.dp),
    )
}

/** Status dot and label; the Working dot pulses, everything else is still. */
@Composable
fun StatusLabel(status: SessionStatus) {
    val color = HeimdallTokens.statusColor(status)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HeimdallSpacing.Xs),
    ) {
        StatusDot(color, pulsing = status == SessionStatus.Working)
        Text(text = status.name, style = HeimdallTokens.Label, color = color)
    }
}

@Composable
private fun StatusDot(
    color: Color,
    pulsing: Boolean,
) {
    val alpha = if (pulsing) pulseAlpha() else 1f
    Box(
        Modifier
            .width(8.dp)
            .height(8.dp)
            .alpha(alpha)
            .background(color, RoundedCornerShape(4.dp)),
    )
}

/** The Working dot's slow symmetric breathe (Gjallarhorn pulse, v0.1 simplest form). */
@Composable
fun pulseAlpha(): Float =
    rememberInfiniteTransition(label = "pulse")
        .animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
            label = "pulseAlpha",
        ).value

@Composable
private fun BarLabel(
    text: String,
    color: Color,
    strong: Boolean = false,
) {
    Text(
        text = text,
        style = if (strong) HeimdallTokens.LabelStrong else HeimdallTokens.Label,
        color = color,
        maxLines = 1,
    )
}

/** Scroll only if the Selection is off screen: the highlight travels through a still list. */
private suspend fun revealSelection(
    selectionId: String?,
    rows: List<Session>,
    listState: LazyListState,
) {
    val index = rows.indexOfFirst { it.id == selectionId }
    if (index >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
        listState.animateScrollToItem(index)
    }
}

/**
 * Drain the right stick each frame, easing towards its speed so the list never starts or
 * stops with a jolt, and keep running so a held stick scrolls evenly rather than in the
 * bursts the axis reports arrive in.
 */
private suspend fun drainStickScroll(
    state: HeimdallAppState,
    listState: LazyListState,
) {
    var speed = 0f
    while (true) {
        val target = state.scrollVelocity
        speed += (target - speed) * SCROLL_EASE
        if (target == 0f && abs(speed) < SCROLL_STOP) speed = 0f
        if (speed != 0f) listState.dispatchRawDelta(speed)
        delay(FRAME_MS.toLong())
    }
}
