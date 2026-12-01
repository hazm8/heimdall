package io.github.hazm8.heimdall

import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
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
import io.github.hazm8.heimdall.link.FakeGateway
import io.github.hazm8.heimdall.ui.ActionDeck
import io.github.hazm8.heimdall.ui.HeimdallAppState
import io.github.hazm8.heimdall.ui.TopScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Entry point. Hosts the top screen (Dashboard / Focus Mode) and shows the Action
 * Deck as a non-focusable Presentation on the Thor's second display, so touch on
 * the deck never steals the D-pad from the top screen.
 */
class MainActivity : ComponentActivity() {
    private lateinit var state: HeimdallAppState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = HeimdallAppState(FakeGateway(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
        showActionDeck(state)
        setContent {
            BackHandler(enabled = state.screen == Screen.Focus) { state.back() }
            TopScreen(state, Modifier.fillMaxSize())
        }
    }

    /**
     * Keys are handled by the Activity, not by Compose: after a cold start no Compose
     * node holds focus on the Thor, so `Modifier.onPreviewKeyEvent` never fires there.
     * The D-pad must work without a prior touch.
     */
    override fun onKeyUp(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean = (this::state.isInitialized && onNavKey(keyCode, state)) || super.onKeyUp(keyCode, event)

    /** The Thor's bottom screen: display id 4 on current hardware, else any second one. */
    private fun showActionDeck(state: HeimdallAppState) {
        val manager = getSystemService(DISPLAY_SERVICE) as DisplayManager
        val presentationDisplays = manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
        val display =
            presentationDisplays.firstOrNull { it.displayId == DECK_DISPLAY_ID }
                ?: presentationDisplays.firstOrNull()
                ?: manager.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
        display?.let { DeckPresentation(this, it, state).show() }
    }

    private companion object {
        /** The AYN Thor's bottom screen presents as display 4. */
        const val DECK_DISPLAY_ID = 4
    }
}

/** D-pad moves the Selection; A opens Focus Mode; B returns to the Dashboard. */
private fun onNavKey(
    keyCode: Int,
    state: HeimdallAppState,
): Boolean =
    when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP -> moveSelection(state, -1)
        KeyEvent.KEYCODE_DPAD_DOWN -> moveSelection(state, 1)
        else -> onActionKey(keyCode, state)
    }

/**
 * The D-pad moves the Selection on the Dashboard only. In Focus Mode it is consumed
 * without effect, so the Selection cannot silently change under the Transcript.
 */
private fun moveSelection(
    state: HeimdallAppState,
    offset: Int,
): Boolean {
    if (state.screen == Screen.Dashboard) state.moveSelection(offset)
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
        keyCode in BACK_KEYS && state.screen == Screen.Focus -> {
            state.back()
            true
        }
        else -> false
    }

/** ButtonA/B are the gamepad's; the letter keys cover a keyboard or an emulator. */
private val CONFIRM_KEYS = setOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_CENTER)
private val BACK_KEYS = setOf(KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_B)

/**
 * The Action Deck on the bottom screen. Non-focusable: the deck never takes key
 * focus, so the D-pad keeps driving the Selection on the top screen. It owns its
 * own Lifecycle/SavedStateRegistry because a Presentation is not a ComponentActivity.
 */
private class DeckPresentation(
    outerContext: Context,
    display: Display,
    private val state: HeimdallAppState,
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

    override fun onCreate(savedInstanceState: Bundle?) {
        savedStateRegistryController.performRestore(savedInstanceState)
        val view =
            ComposeView(context).apply {
                setViewTreeLifecycleOwner(this@DeckPresentation)
                setViewTreeViewModelStoreOwner(this@DeckPresentation)
                setViewTreeSavedStateRegistryOwner(this@DeckPresentation)
                setContent { ActionDeck(state) }
            }
        setContentView(view)
        // The deck is never focusable: touch on it must not steal the D-pad, and
        // touches outside it must still reach the window behind (the Azahar pattern).
        window?.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        )
        super.onCreate(savedInstanceState)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun dismiss() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.dismiss()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    }
}
