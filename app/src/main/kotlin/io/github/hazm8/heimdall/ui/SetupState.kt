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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.hazm8.heimdall.link.BifrostPairing
import io.github.hazm8.heimdall.link.Pairing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What the Thor needs before it can show a Dashboard: Bifrost's address and the
 * Pairing Code printed at the PC.
 *
 * The fields live on the bottom screen, where the keyboard is; the top screen shows
 * the same two values so the user sees what they typed without the keyboard covering
 * it. See GLOSSARY.md:Pairing Code.
 *
 * What a Pairing Code is belongs to the pairing itself ([Pairing]): the field asks
 * that rule when a code is typed, this class asks it when the Pair button is judged,
 * and the request asks it before it sends anything. So the three cannot disagree.
 */
class SetupState(
    initialNotice: String? = null,
    private val pairWith: suspend (String, String) -> Pairing = BifrostPairing()::pair,
) {
    var address by mutableStateOf("")

    /** The Pairing Code as it reads: only ever what [typeCode] made of what was typed. */
    var code by mutableStateOf("")
        private set

    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf(initialNotice)
        private set

    /**
     * What the user typed in the Pairing Code field, made into a code by the one rule.
     *
     * The field calls this and nothing else, so the code it shows is the code that
     * will be sent.
     */
    fun typeCode(typed: String) {
        code = Pairing.normalise(typed)
    }

    /** The Pair button is live once there is an address and a whole Pairing Code. */
    val ready: Boolean
        get() = address.isNotBlank() && Pairing.isComplete(code) && !busy

    fun pair(
        scope: CoroutineScope,
        onPaired: (Pairing.Paired) -> Unit,
    ) {
        if (!ready) return
        busy = true
        error = null
        scope.launch {
            when (val result = pairWith(address, code)) {
                is Pairing.Paired -> onPaired(result)
                is Pairing.Refused -> error = result.message
            }
            busy = false
        }
    }
}

/** The top screen while pairing: what to type, and what was typed. */
@Composable
fun SetupScreen(
    setup: SetupState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().background(HeimdallTokens.Ground).padding(HeimdallSpacing.Xl),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Lg),
    ) {
        Text("PAIR WITH BIFROST", style = HeimdallTokens.LabelStrong, color = HeimdallTokens.Gold)
        Text(
            "On the PC run  bifrost pair --name thor  and type the address and the " +
                "${Pairing.CODE_LENGTH}-character code on the bottom screen.",
            style = HeimdallTokens.Body,
            color = HeimdallTokens.Mist,
        )
        Mirror("ADDRESS", setup.address.ifEmpty { "waiting for the address" })
        Mirror("PAIRING CODE", setup.code.ifEmpty { "waiting for the code" })
        setup.error?.let { Text(it, style = HeimdallTokens.Body, color = HeimdallTokens.Error) }
        if (setup.busy) Text("Pairing…", style = HeimdallTokens.LabelStrong, color = HeimdallTokens.Gold)
        Spacer(Modifier.weight(1f))
        Text(
            "The token this returns is kept in the Keystore; nothing else is stored.",
            style = HeimdallTokens.Label,
            color = HeimdallTokens.Dim,
        )
    }
}

@Composable
private fun Mirror(
    label: String,
    value: String,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(HeimdallTokens.Card, RoundedCornerShape(HeimdallRadius.Card))
                .padding(HeimdallSpacing.Md),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Xs),
    ) {
        Text(label, style = HeimdallTokens.Label, color = HeimdallTokens.Dim)
        Text(value, style = HeimdallTokens.Mono, color = HeimdallTokens.Pearl)
    }
}

/**
 * The bottom screen while pairing: the two fields and the one action. It asks for
 * focus on arrival so the system keyboard opens here, not over the top screen.
 */
@Composable
fun SetupDeck(
    setup: SetupState,
    onPair: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val addressFocus = remember { FocusRequester() }

    Column(
        modifier = modifier.fillMaxSize().background(HeimdallTokens.Ground).padding(HeimdallSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Md),
    ) {
        // The Thor's IME only attaches to this display when a field is tapped, so the
        // first field takes focus for hardware keys and the hint says how to type.
        Text("Tap a field, then type.", style = HeimdallTokens.Label, color = HeimdallTokens.Dim)
        SetupField(
            label = "Bifrost address",
            value = setup.address,
            onValueChange = { setup.address = it.trim() },
            placeholder = "100.122.88.89:8790",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().focusRequester(addressFocus),
        )
        SetupField(
            label = "Pairing Code",
            value = setup.code,
            onValueChange = { typed -> setup.typeCode(typed) },
            placeholder = "${Pairing.CODE_LENGTH} characters",
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
            keyboardActions = KeyboardActions(onDone = { onPair() }),
            modifier = Modifier.fillMaxWidth(),
        )
        PairAction(setup.ready, setup.busy, onPair)
        Spacer(Modifier.weight(1f))
        setup.error?.let { Text(it, style = HeimdallTokens.Label, color = HeimdallTokens.Error) }
    }
}

@Composable
private fun SetupField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    Column(verticalArrangement = Arrangement.spacedBy(HeimdallSpacing.Xs)) {
        Text(label, style = HeimdallTokens.Label, color = HeimdallTokens.Mist)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = HeimdallTokens.Mono.copy(color = HeimdallTokens.Pearl),
            placeholder = { Text(placeholder, style = HeimdallTokens.Mono, color = HeimdallTokens.Dim) },
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = modifier,
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeimdallTokens.Gold,
                    unfocusedBorderColor = HeimdallTokens.Card,
                    cursorColor = HeimdallTokens.Gold,
                    focusedContainerColor = HeimdallTokens.Card,
                    unfocusedContainerColor = HeimdallTokens.Card,
                ),
        )
    }
}

/** The one action, shaped like a Deck card so it reads as part of the same surface. */
@Composable
private fun PairAction(
    ready: Boolean,
    busy: Boolean,
    onPair: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .border(
                    1.dp,
                    if (ready) HeimdallTokens.Gold else HeimdallTokens.Card,
                    RoundedCornerShape(HeimdallRadius.Card),
                ).background(HeimdallTokens.Card, RoundedCornerShape(HeimdallRadius.Card))
                .clickable(enabled = ready) { onPair() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (busy) "Pairing…" else "Pair",
            style = HeimdallTokens.Title,
            color = if (ready) HeimdallTokens.Gold else HeimdallTokens.Mist,
        )
    }
}
