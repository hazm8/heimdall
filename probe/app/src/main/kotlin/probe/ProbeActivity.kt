package probe

import android.app.Presentation
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.util.Log
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

private const val TAG = "THORPROBE"

/** Shared between both screens. */
object Probe {
    val events = mutableStateListOf<String>()
    var bottomTouches by mutableIntStateOf(0)
    var focused by mutableStateOf("none")
    var bottomFocusable by mutableStateOf(false)

    fun log(line: String) {
        Log.i(TAG, line)
        events.add(0, line)
        if (events.size > 14) events.removeAt(events.lastIndex)
    }
}

private val AXES = listOf(
    MotionEvent.AXIS_X to "X", MotionEvent.AXIS_Y to "Y", MotionEvent.AXIS_Z to "Z",
    MotionEvent.AXIS_RZ to "RZ", MotionEvent.AXIS_RX to "RX", MotionEvent.AXIS_RY to "RY",
    MotionEvent.AXIS_LTRIGGER to "LTRIG", MotionEvent.AXIS_RTRIGGER to "RTRIG",
    MotionEvent.AXIS_BRAKE to "BRAKE", MotionEvent.AXIS_GAS to "GAS",
    MotionEvent.AXIS_HAT_X to "HATX", MotionEvent.AXIS_HAT_Y to "HATY",
)

class ProbeActivity : ComponentActivity() {
    private var presentation: Presentation? = null
    private val displayManager by lazy { getSystemService(DisplayManager::class.java) }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) { Probe.log("display added $id"); attachBottom() }
        override fun onDisplayRemoved(id: Int) { Probe.log("display removed $id"); attachBottom() }
        override fun onDisplayChanged(id: Int) = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dumpDisplays()
        dumpInputDevices()
        setContent { TopScreen(onToggle = { Probe.bottomFocusable = !Probe.bottomFocusable; attachBottom() }) }
        displayManager.registerDisplayListener(displayListener, null)
    }

    override fun onResume() { super.onResume(); attachBottom() }

    override fun onDestroy() {
        displayManager.unregisterDisplayListener(displayListener)
        presentation?.dismiss()
        super.onDestroy()
    }

    private fun dumpDisplays() {
        displayManager.displays.forEach { d ->
            val m = d.mode
            Log.i(TAG, "DISPLAY id=${d.displayId} name='${d.name}' ${m.physicalWidth}x${m.physicalHeight} " +
                "refresh=${d.refreshRate} modes=${d.supportedModes.joinToString { "${it.physicalWidth}x${it.physicalHeight}@${it.refreshRate}" }} " +
                "flags=${d.flags} presentationCategory=${d.displayId in displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).map { it.displayId }}")
        }
    }

    private fun dumpInputDevices() {
        InputDevice.getDeviceIds().map { InputDevice.getDevice(it) }.filterNotNull().forEach { dev ->
            val axes = dev.motionRanges.joinToString { "${MotionEvent.axisToString(it.axis)}[${it.min}..${it.max}]" }
            Log.i(TAG, "INPUT id=${dev.id} name='${dev.name}' vendor=0x${dev.vendorId.toString(16)} " +
                "product=0x${dev.productId.toString(16)} sources=0x${dev.sources.toString(16)} external=${dev.isExternal} axes=$axes")
        }
    }

    /** Bottom screen = first non-default display. Re-created when the focus mode toggles. */
    private fun attachBottom() {
        presentation?.dismiss()
        presentation = null
        val bottom: Display = displayManager.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY } ?: run {
            Probe.log("no secondary display")
            return
        }
        val p = Presentation(this, bottom)
        if (!Probe.bottomFocusable) {
            p.window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        }
        val view = ComposeView(p.context).apply { setContent { BottomScreen(bottom) } }
        p.setContentView(view)
        p.window?.decorView?.let {
            it.setViewTreeLifecycleOwner(this)
            it.setViewTreeViewModelStoreOwner(this)
            it.setViewTreeSavedStateRegistryOwner(this)
        }
        p.show()
        presentation = p
        Probe.log("bottom attached on display ${bottom.displayId} focusable=${Probe.bottomFocusable}")
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action = if (event.action == KeyEvent.ACTION_DOWN) "DOWN" else "UP"
        Probe.log("KEY ${KeyEvent.keyCodeToString(event.keyCode)} $action scan=${event.scanCode} dev='${event.device?.name}'")
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val nonZero = AXES.mapNotNull { (axis, name) ->
            val v = event.getAxisValue(axis)
            if (kotlin.math.abs(v) > 0.05f) "$name=%.2f".format(v) else null
        }
        if (nonZero.isNotEmpty()) Probe.log("MOTION ${nonZero.joinToString(" ")} dev='${event.device?.name}'")
        return super.dispatchGenericMotionEvent(event)
    }
}

@Composable
private fun TopScreen(onToggle: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color(0xFF101426)).padding(16.dp)) {
        Text("THOR PROBE — top screen", color = Color(0xFFF2C14E), fontSize = 22.sp)
        Text(
            "Focused: ${Probe.focused}   ·   bottom touches: ${Probe.bottomTouches}   ·   bottom focusable: ${Probe.bottomFocusable}",
            color = Color.White,
        )
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("Alpha", "Bravo", "Charlie").forEach { FocusBox(it) }
            Button(onClick = onToggle) { Text("Toggle bottom focusable") }
        }
        Probe.events.forEach { Text(it, color = Color(0xFF9FB3C8), fontSize = 13.sp) }
    }
}

@Composable
private fun FocusBox(name: String) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .size(110.dp, 56.dp)
            .border(3.dp, if (focused) Color(0xFF7FD1FF) else Color.DarkGray)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) { Probe.focused = name; Probe.log("FOCUS -> $name") }
            }
            .focusable(),
    ) { Text(name, color = Color.White, modifier = Modifier.padding(12.dp)) }
}

@Composable
private fun BottomScreen(display: Display) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF1B1F3B))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.first()
                        if (c.pressed && !c.previousPressed) {
                            Probe.bottomTouches++
                            Probe.log("BOTTOM TOUCH x=${c.position.x.toInt()} y=${c.position.y.toInt()}")
                        }
                    }
                }
            }
            .padding(16.dp),
    ) {
        val m = display.mode
        Text("BOTTOM SCREEN — display ${display.displayId}", color = Color(0xFFF2C14E), fontSize = 20.sp)
        Text("${m.physicalWidth}x${m.physicalHeight} @ ${display.refreshRate}Hz", color = Color.White)
        Text("Touches: ${Probe.bottomTouches}", color = Color.White, fontSize = 36.sp)
        Text("Top focus: ${Probe.focused}", color = Color(0xFF7FD1FF), fontSize = 18.sp)
    }
}

