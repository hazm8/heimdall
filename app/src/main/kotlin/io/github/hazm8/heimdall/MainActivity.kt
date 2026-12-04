package io.github.hazm8.heimdall

import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.hazm8.heimdall.core.Screen
import io.github.hazm8.heimdall.link.BifrostConnection
import io.github.hazm8.heimdall.link.Pairing
import io.github.hazm8.heimdall.ui.ActionDeck
import io.github.hazm8.heimdall.ui.HeimdallAppState
import io.github.hazm8.heimdall.ui.REVOKED_NOTICE
import io.github.hazm8.heimdall.ui.SetupDeck
import io.github.hazm8.heimdall.ui.SetupScreen
import io.github.hazm8.heimdall.ui.SetupState
import io.github.hazm8.heimdall.ui.TopScreen
import io.github.hazm8.heimdall.ui.isWaitingOnApproval
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.math.abs

/**
 * Entry point. Hosts the top screen (Dashboard / Focus Mode) and shows the Action
 * Deck as a non-focusable Presentation on the Thor's second display, so touch on
 * the deck never steals the D-pad from the top screen.
 */
class MainActivity : ComponentActivity() {
    /** Null until a device token exists: the Setup screen stands in for both screens. */
    private var state by mutableStateOf<HeimdallAppState?>(null)

    private var setup by mutableStateOf<SetupState?>(null)

    private var deck: DeckPresentation? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The DecorView does not exist yet in onCreate; insetsController would NPE.
        window.decorView.post { goFullScreen() }
        val credentials = DeviceCredentials(this)
        credentials.load()?.let { connect(it, credentials) } ?: startSetup(credentials, credentials.loadError)
        setContent {
            // Always enabled: the system back gesture never leaves the app, it only steps
            // back from Focus Mode. Exiting is the user's business, not a stray press.
            BackHandler { state?.takeIf { it.screen == Screen.Focus }?.back() }
            val pairing = setup
            val live = state
            when {
                pairing != null -> SetupScreen(pairing, Modifier.fillMaxSize())
                live != null ->
                    TopScreen(
                        live,
                        onRepair = { startSetup(credentials) },
                        modifier = Modifier.fillMaxSize(),
                    )
            }
        }
    }

    /**
     * No token (first run, or revoked): ask for the address and the Pairing Code.
     *
     * The stored token is left alone: only a successful pairing replaces it, so tapping
     * "Pair again" after a transient failure cannot destroy a token that still works.
     */
    private fun startSetup(
        credentials: DeviceCredentials,
        notice: String? = null,
    ) {
        state = null
        val pairing = SetupState(notice)
        setup = pairing
        showDeck(focusable = true) {
            SetupDeck(pairing, onPair = { pairing.pair(scope) { paired -> onPaired(paired, credentials) } })
        }
    }

    private fun onPaired(
        paired: Pairing.Paired,
        credentials: DeviceCredentials,
    ) {
        val stored = DeviceCredentials.Stored(paired.endpoint, paired.token, paired.name, paired.role)
        credentials.save(stored)
        connect(stored, credentials)
    }

    /**
     * Bifrost refuses this Device for good. A revoked token is useless, so it goes:
     * pairing again is the only way back, and the Setup screen says why.
     */
    private fun onRevoked(credentials: DeviceCredentials) {
        credentials.clear()
        startSetup(credentials, REVOKED_NOTICE)
    }

    /** The real gateway: one WebSocket to Bifrost, this device's token in the header. */
    private fun connect(
        stored: DeviceCredentials.Stored,
        credentials: DeviceCredentials,
    ) {
        setup = null
        val live =
            HeimdallAppState(
                gateway = BifrostConnection(stored.endpoint, stored.token),
                scope = scope,
                deviceName = stored.name,
                role = stored.role,
                onRevoked = { onRevoked(credentials) },
            )
        state = live
        // The app re-lists on a clock: Hermes announces a raised Approval to an attached
        // Device only, and its change signal carries no status.
        live.followChanges()
        showDeck(focusable = false) {
            ActionDeck(live, onComposingChange = { composing ->
                deck?.setComposing(composing)
            })
        }
    }

    /**
     * Keys are handled by the Activity, not by Compose: after a cold start no Compose
     * node holds focus on the Thor, so `Modifier.onPreviewKeyEvent` never fires there.
     * The D-pad must work without a prior touch.
     */
    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        val live = state
        // While pairing, the Setup fields and the system keyboard own every key; while
        // Composing, the Prompt field does, so the top screen's D-pad is inert.
        val ours = live != null && (live.composing || onNavKey(keyCode, event, live))
        return ours || super.onKeyDown(keyCode, event)
    }

    /**
     * The sticks are axes, never keys. The left stick steps the Selection, the right stick
     * scrolls the Dashboard background; both are inert in Focus Mode, like the D-pad.
     * Evdev ABS_Z/ABS_RZ, i.e. the right stick's X/Y, arrive as AXIS_Z/AXIS_RZ.
     */
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val live = state
        // SOURCE_GAMEPAD (0x401) carries no SOURCE_CLASS_JOYSTICK bit, so a guard on
        // SOURCE_JOYSTICK alone dropped every stick event a gamepad sent.
        val fromPad =
            event.isFromSource(InputDevice.SOURCE_JOYSTICK) ||
                event.isFromSource(InputDevice.SOURCE_GAMEPAD)
        return (live != null && fromPad && onStick(event, live)) || super.onGenericMotionEvent(event)
    }

    /** Sticks are inert in Focus Mode, like the D-pad. */
    private fun onStick(
        event: MotionEvent,
        state: HeimdallAppState,
    ): Boolean {
        if (state.composing) return true
        if (state.screen == Screen.Dashboard) {
            // Some pads report the D-pad as a hat axis instead of KEYCODE_DPAD_* keys;
            // whichever of stick and hat is pushed further drives the Selection.
            val stick = event.getAxisValue(MotionEvent.AXIS_Y)
            val hat = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            stepSelection(if (abs(stick) >= abs(hat)) stick else hat, state)
            scrollBackground(event.getAxisValue(MotionEvent.AXIS_RZ), state)
        }
        return true
    }

    /** One step per push: the latch re-arms when the stick returns near centre. */
    private fun stepSelection(
        vertical: Float,
        state: HeimdallAppState,
    ) {
        val direction = axisDirection(vertical)
        if (direction != 0 && direction != stickDirection) state.moveSelection(direction)
        stickDirection = direction
    }

    private fun scrollBackground(
        axis: Float,
        state: HeimdallAppState,
    ) {
        state.scrollVelocity = if (abs(axis) > STICK_SCROLL_THRESHOLD) axis * STICK_SCROLL_STEP else 0f
    }

    /** Latched so a held stick steps once, not on every axis report. */
    private var stickDirection = 0

    /** The Thor is a console: status and navigation bars are hidden on both screens. */
    private fun goFullScreen() {
        window.insetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    /** Bars can come back after a focus change; take the screen again when we have focus. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) goFullScreen()
    }

    /**
     * The Thor's bottom screen: display id 4 on current hardware, else any second one.
     *
     * [focusable] is false for the Action Deck, so touch there never steals the D-pad;
     * the Setup deck must be focusable, or its text fields can never take the keyboard.
     */
    private fun showDeck(
        focusable: Boolean,
        content: @Composable () -> Unit,
    ) {
        val manager = getSystemService(DISPLAY_SERVICE) as DisplayManager
        val presentationDisplays = manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
        val display =
            presentationDisplays.firstOrNull { it.displayId == DECK_DISPLAY_ID }
                ?: presentationDisplays.firstOrNull()
                ?: manager.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
        display?.let { second ->
            deck?.dismiss()
            deck = DeckPresentation(this, second, focusable, content).also { it.show() }
        }
    }

    private companion object {
        /** The AYN Thor's bottom screen presents as display 4. */
        const val DECK_DISPLAY_ID = 4
    }
}

/** D-pad, bumpers and the left stick move the Selection; the triggers jump by Project. */
private fun onNavKey(
    keyCode: Int,
    event: KeyEvent,
    state: HeimdallAppState,
): Boolean =
    when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_L1 -> moveSelection(state, -1)
        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BUTTON_R1 -> moveSelection(state, 1)
        KeyEvent.KEYCODE_BUTTON_L2 -> moveProject(state, -1)
        KeyEvent.KEYCODE_BUTTON_R2 -> moveProject(state, 1)
        // The other two face buttons answer an Approval. Nintendo layout again: the left
        // button is labelled Y (Android calls it BUTTON_X) and accepts; the top one is
        // labelled X (BUTTON_Y) and cancels.
        KeyEvent.KEYCODE_BUTTON_X -> answerApproval(state, approve = true)
        KeyEvent.KEYCODE_BUTTON_Y -> answerApproval(state, approve = false)
        // A/B are one-shot: a held button must not repeat.
        else -> event.repeatCount == 0 && onActionKey(keyCode, state)
    }

/** Answers the Selection's pending Approval, if it has one. Y accepts, X cancels. */
private fun answerApproval(
    state: HeimdallAppState,
    approve: Boolean,
): Boolean {
    if (state.selection()?.isWaitingOnApproval() != true) return false
    state.answerApproval(approve)
    return true
}

/**
 * The D-pad and bumpers move the Selection on the Dashboard only. In Focus Mode they are
 * consumed without effect, so the Selection cannot silently change under the Transcript.
 */
private fun moveSelection(
    state: HeimdallAppState,
    offset: Int,
): Boolean {
    if (state.screen == Screen.Dashboard) state.moveSelection(offset)
    return true
}

/** The triggers do the same, but a whole Project at a time. Gated like [moveSelection]. */
private fun moveProject(
    state: HeimdallAppState,
    offset: Int,
): Boolean {
    if (state.screen == Screen.Dashboard) state.moveProject(offset)
    return true
}

private fun onActionKey(
    keyCode: Int,
    state: HeimdallAppState,
): Boolean =
    when {
        keyCode in CONFIRM_KEYS && state.screen == Screen.Dashboard -> {
            state.openFocus()
            true
        }
        // Back on the Dashboard goes nowhere: it is consumed so it never exits the app.
        keyCode in BACK_KEYS -> {
            if (state.screen == Screen.Focus) state.back()
            true
        }
        else -> false
    }

/**
 * Nintendo layout, as the Thor is labelled: the right-hand face button confirms and the
 * bottom one goes back. Android calls them BUTTON_B and BUTTON_A respectively. The letter
 * keys cover a keyboard or an emulator, where A/B mean what they say.
 */
private val CONFIRM_KEYS = setOf(KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_CENTER)
private val BACK_KEYS = setOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_B)

/** Left-stick deflection that counts as a push, in the -1..1 axis range. */
private const val STICK_THRESHOLD = 0.6f

/** -1 or 1 past the deadzone, else 0: the stick and the D-pad hat latch alike. */
internal fun axisDirection(vertical: Float): Int =
    when {
        vertical > STICK_THRESHOLD -> 1
        vertical < -STICK_THRESHOLD -> -1
        else -> 0
    }

/** Right-stick deflection that starts scrolling, so a resting thumb does not creep. */
private const val STICK_SCROLL_THRESHOLD = 0.15f

/** Pixels per frame at full right-stick deflection; the Dashboard eases towards it. */
private const val STICK_SCROLL_STEP = 16f

/**
 * The Action Deck on the bottom screen. Non-focusable: the deck never takes key
 * focus, so the D-pad keeps driving the Selection on the top screen. It owns its
 * own Lifecycle/SavedStateRegistry because a Presentation is not a ComponentActivity.
 */
private class DeckPresentation(
    outerContext: Context,
    display: Display,
    private val focusable: Boolean,
    private val content: @Composable () -> Unit,
) : Presentation(outerContext, display),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore = ViewModelStore()

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    // ADJUST_RESIZE is deprecated with no constant replacement; it is still what makes
    // the Setup deck's fields stay visible above the IME.
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        savedStateRegistryController.performRestore(savedInstanceState)
        // The deck is a control surface, not an app window: no status or navigation bar.
        window?.decorView?.post { window?.insetsController?.hide(WindowInsets.Type.systemBars()) }
        val view =
            ComposeView(context).apply {
                setViewTreeLifecycleOwner(this@DeckPresentation)
                setViewTreeViewModelStoreOwner(this@DeckPresentation)
                setViewTreeSavedStateRegistryOwner(this@DeckPresentation)
                setContent { content() }
            }
        setContentView(view)
        // Touches outside the deck must still reach the window behind (the Azahar
        // pattern). The Action Deck is also never focusable, so it cannot steal the
        // D-pad; the Setup deck is, because its fields need the keyboard.
        window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        if (focusable) {
            // Keeps the fields above the keyboard once it opens (on tap: the Thor's IME
            // does not attach to this display from a programmatic request).
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        } else {
            window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        }
        super.onCreate(savedInstanceState)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    /**
     * Composing needs this window to take focus, or the IME never attaches to the
     * Prompt field; every other Deck state must not take it, or touch steals the D-pad.
     */
    fun setComposing(composing: Boolean) {
        val deckWindow = window ?: return
        if (composing) {
            deckWindow.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
            deckWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        } else {
            deckWindow.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        }
    }

    override fun dismiss() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.dismiss()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    }
}
