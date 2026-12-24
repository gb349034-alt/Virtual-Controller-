package com.example.shizuku

import android.content.Context
import android.os.Binder
import android.os.Build
import android.os.Parcel
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import java.io.RandomAccessFile
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.system.exitProcess

/**
 * Privileged Shizuku UserService running inside the Shizuku daemon (shell uid 2000 or root uid 0).
 *
 * Registers REAL Linux kernel `/dev/uhid` HID devices so EVERY app and game sees real hardware:
 *  - Xbox / PlayStation / Switch modes -> `VirtController Xbox/DualSense/Switch Pro` (SOURCE_GAMEPAD | SOURCE_JOYSTICK)
 *  - PC / Keyboard & Mouse modes       -> `VirtController Keyboard` (SOURCE_KEYBOARD)
 *                                         + `VirtController Mouse` (SOURCE_MOUSE)
 *
 * Falls back cleanly to reflected `InputManager.injectInputEvent` if SELinux blocks `/dev/uhid`.
 */
class ControllerUserService() : Binder() {

    @Suppress("unused")
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : this()

    private companion object {
        const val TAG = "ControllerUserService"
        const val VENDOR_ID = VirtualGamepadProtocol.VENDOR_ID
        const val INJECT_INPUT_EVENT_MODE_ASYNC = 0
    }

    private val lock = Any()

    // Separate single RandomAccessFile fds for each real kernel HID device
    private var uhidGamepadRaf: RandomAccessFile? = null
    private val uhidGamepadRunning = AtomicBoolean(false)

    private var uhidKeyboardRaf: RandomAccessFile? = null
    private val uhidKeyboardRunning = AtomicBoolean(false)

    private var uhidMouseRaf: RandomAccessFile? = null
    private val uhidMouseRunning = AtomicBoolean(false)

    private var activeMode: Int = VirtualGamepadProtocol.MODE_DISCONNECTED
    private var activeTypeOrdinal: Int = 0
    private var activeIsKbm: Boolean = false

    // Live gamepad state
    private var buttonMask: Int = 0
    private var dpadUp: Boolean = false
    private var dpadDown: Boolean = false
    private var dpadLeft: Boolean = false
    private var dpadRight: Boolean = false
    private var leftX: Float = 0f
    private var leftY: Float = 0f
    private var rightX: Float = 0f
    private var rightY: Float = 0f
    private var triggerL: Float = 0f
    private var triggerR: Float = 0f

    // Live HID Keyboard state (6-key rollover + 8 modifier bits)
    private var kbModifiers: Int = 0
    private val kbPressedUsages = LinkedHashSet<Int>()

    // Live HID Mouse state + sub-pixel remainder accumulator
    private var hidMouseButtons: Int = 0
    private var mouseRemX: Float = 0f
    private var mouseRemY: Float = 0f
    private var touchScreenOffRequested: Boolean = false

    // InputManager fallback reflection
    private var inputManagerObj: Any? = null
    private var injectMethod: Method? = null
    private val keyDownTimes = mutableMapOf<Int, Long>()

    // Fallback virtual mouse cursor state
    private var cursorX: Float = 640f
    private var cursorY: Float = 360f
    private var hoverActive: Boolean = false
    private var mouseButtonState: Int = 0
    private var mouseDownTime: Long = 0L

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code == VirtualGamepadProtocol.TRANSACTION_DESTROY) {
            destroyInternal()
            exitProcess(0)
        }
        return when (code) {
            VirtualGamepadProtocol.TRANSACTION_CONNECT -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                val typeOrdinal = data.readInt()
                val result = connect(typeOrdinal)
                reply?.writeNoException()
                reply?.writeInt(result)
                true
            }
            VirtualGamepadProtocol.TRANSACTION_DISCONNECT -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                disconnect()
                reply?.writeNoException()
                true
            }
            VirtualGamepadProtocol.TRANSACTION_SET_BUTTON -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                val keyCode = data.readInt()
                val pressed = data.readInt() != 0
                setButton(keyCode, pressed)
                reply?.writeNoException()
                true
            }
            VirtualGamepadProtocol.TRANSACTION_SET_AXIS -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                val lx = data.readFloat()
                val ly = data.readFloat()
                val rx = data.readFloat()
                val ry = data.readFloat()
                val lt = data.readFloat()
                val rt = data.readFloat()
                setAxes(lx, ly, rx, ry, lt, rt)
                reply?.writeNoException()
                true
            }
            VirtualGamepadProtocol.TRANSACTION_GET_MODE -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                reply?.writeNoException()
                reply?.writeInt(activeMode)
                true
            }
            VirtualGamepadProtocol.TRANSACTION_RESET_STATE -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                resetState()
                reply?.writeNoException()
                true
            }
            VirtualGamepadProtocol.TRANSACTION_SEND_KEY -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                val keyCode = data.readInt()
                val pressed = data.readInt() != 0
                sendKeyboardKey(keyCode, pressed)
                reply?.writeNoException()
                true
            }
            VirtualGamepadProtocol.TRANSACTION_MOUSE_MOVE -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                val dx = data.readFloat()
                val dy = data.readFloat()
                val maxW = data.readFloat()
                val maxH = data.readFloat()
                sendMouseMove(dx, dy, maxW, maxH)
                reply?.writeNoException()
                true
            }
            VirtualGamepadProtocol.TRANSACTION_MOUSE_BUTTON -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                val button = data.readInt()
                val pressed = data.readInt() != 0
                sendMouseButton(button, pressed)
                reply?.writeNoException()
                true
            }
            VirtualGamepadProtocol.TRANSACTION_MOUSE_SCROLL -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                val vScroll = data.readFloat()
                sendMouseScroll(vScroll)
                reply?.writeNoException()
                true
            }
            VirtualGamepadProtocol.TRANSACTION_SET_TOUCH_MODE -> {
                data.enforceInterface(VirtualGamepadProtocol.DESCRIPTOR)
                val inTouchMode = data.readInt() != 0
                touchScreenOffRequested = !inTouchMode
                setSystemTouchMode(inTouchMode)
                reply?.writeNoException()
                true
            }
            else -> super.onTransact(code, data, reply, flags)
        }
    }

    private fun connect(typeOrdinal: Int): Int {
        return synchronized(lock) {
            val wantKbm = VirtualGamepadProtocol.isKeyboardMouseType(typeOrdinal)
            if (activeMode == VirtualGamepadProtocol.MODE_UHID_HARDWARE &&
                activeTypeOrdinal == typeOrdinal &&
                ((wantKbm && uhidKeyboardRaf != null && uhidMouseRaf != null) ||
                    (!wantKbm && uhidGamepadRaf != null))
            ) {
                return@synchronized activeMode
            }

            disconnectLocked()
            activeTypeOrdinal = typeOrdinal
            activeIsKbm = wantKbm

            if (wantKbm) {
                val kbOk = tryCreateKeyboardUhid()
                val mouseOk = tryCreateMouseUhid()
                if (kbOk || mouseOk) {
                    activeMode = VirtualGamepadProtocol.MODE_UHID_HARDWARE
                    Log.i(TAG, "Connected REAL /dev/uhid KB=$kbOk Mouse=$mouseOk")
                    // Prime neutral reports so InputReader immediately exposes both devices
                    if (kbOk) sendUhidKeyboardReportLocked()
                    if (mouseOk) sendUhidMouseReportLocked(0, 0, 0)
                    return@synchronized activeMode
                }
            } else {
                if (tryCreateGamepadUhid(typeOrdinal)) {
                    activeMode = VirtualGamepadProtocol.MODE_UHID_HARDWARE
                    Log.i(TAG, "Connected REAL /dev/uhid gamepad: ${VirtualGamepadProtocol.deviceNameForType(typeOrdinal)}")
                    sendUhidGamepadReportLocked()
                    return@synchronized activeMode
                }
            }

            // Fallback: reflected InputManager.injectInputEvent
            if (ensureInputManagerInjector()) {
                activeMode = VirtualGamepadProtocol.MODE_INPUT_MANAGER
                Log.i(TAG, "Connected via InputManager.injectInputEvent fallback (kbm=$wantKbm)")
                return@synchronized activeMode
            }

            activeMode = VirtualGamepadProtocol.MODE_UNAVAILABLE
            activeMode
        }
    }

    private fun openUhidDevice(
        deviceName: String,
        productId: Int,
        descriptor: ByteArray,
        phys: String,
        uniq: String,
        runningFlag: AtomicBoolean,
        threadName: String,
        bus: Int = VirtualGamepadProtocol.BUS_BLUETOOTH
    ): RandomAccessFile? {
        return try {
            val raf = RandomAccessFile("/dev/uhid", "rw")
            val createEvent = VirtualGamepadProtocol.buildCreate2Event(
                name = deviceName,
                vendorId = VENDOR_ID,
                productId = productId,
                descriptor = descriptor,
                phys = phys,
                uniq = uniq,
                bus = bus
            )
            raf.write(createEvent)
            runningFlag.set(true)

            // Drain kernel events on the SAME fd so /dev/uhid never blocks
            Thread {
                val scratch = ByteArray(VirtualGamepadProtocol.UHID_EVENT_SIZE)
                while (runningFlag.get()) {
                    try {
                        val read = raf.read(scratch)
                        if (read < 0) break
                    } catch (_: Throwable) {
                        break
                    }
                }
            }.apply {
                this.name = threadName
                isDaemon = true
                start()
            }
            raf
        } catch (t: Throwable) {
            runningFlag.set(false)
            Log.w(TAG, "Could not open/create /dev/uhid for $deviceName: ${t.message}")
            null
        }
    }

    private fun tryCreateGamepadUhid(typeOrdinal: Int): Boolean {
        val raf = openUhidDevice(
            deviceName = VirtualGamepadProtocol.deviceNameForType(typeOrdinal),
            productId = VirtualGamepadProtocol.productIdForType(typeOrdinal),
            descriptor = VirtualGamepadProtocol.HID_REPORT_DESCRIPTOR,
            phys = "virtcontroller/gamepad0",
            uniq = "vc:00:00:00:56:01",
            runningFlag = uhidGamepadRunning,
            threadName = "VirtController-UHID-Gamepad"
        ) ?: return false
        uhidGamepadRaf = raf
        return true
    }

    private fun tryCreateKeyboardUhid(): Boolean {
        val raf = openUhidDevice(
            deviceName = VirtualGamepadProtocol.DEVICE_NAME_KEYBOARD,
            productId = VirtualGamepadProtocol.PRODUCT_ID_KEYBOARD,
            descriptor = VirtualGamepadProtocol.HID_KEYBOARD_DESCRIPTOR,
            phys = "virtcontroller/keyboard0",
            uniq = "vc:00:00:00:56:10",
            runningFlag = uhidKeyboardRunning,
            threadName = "VirtController-UHID-Keyboard",
            bus = VirtualGamepadProtocol.BUS_USB
        ) ?: return false
        uhidKeyboardRaf = raf
        return true
    }

    private fun tryCreateMouseUhid(): Boolean {
        val raf = openUhidDevice(
            deviceName = VirtualGamepadProtocol.DEVICE_NAME_MOUSE,
            productId = VirtualGamepadProtocol.PRODUCT_ID_MOUSE,
            descriptor = VirtualGamepadProtocol.HID_MOUSE_DESCRIPTOR,
            phys = "virtcontroller/mouse0",
            uniq = "vc:00:00:00:56:11",
            runningFlag = uhidMouseRunning,
            threadName = "VirtController-UHID-Mouse",
            bus = VirtualGamepadProtocol.BUS_USB
        ) ?: return false
        uhidMouseRaf = raf
        return true
    }

    private fun ensureInputManagerInjector(): Boolean {
        if (inputManagerObj != null && injectMethod != null) return true
        return try {
            val imClass = Class.forName("android.hardware.input.InputManager")
            val getInstance = imClass.getMethod("getInstance")
            val instance = getInstance.invoke(null)
                ?: Class.forName("android.hardware.input.InputManagerGlobal")
                    .getMethod("getInstance")
                    .invoke(null)
            val method = instance.javaClass.getMethod(
                "injectInputEvent",
                InputEvent::class.java,
                Int::class.javaPrimitiveType
            )
            inputManagerObj = instance
            injectMethod = method
            true
        } catch (t: Throwable) {
            try {
                val imgClass = Class.forName("android.hardware.input.InputManagerGlobal")
                val instance = imgClass.getMethod("getInstance").invoke(null)
                val method = imgClass.getMethod(
                    "injectInputEvent",
                    InputEvent::class.java,
                    Int::class.javaPrimitiveType
                )
                inputManagerObj = instance
                injectMethod = method
                true
            } catch (t2: Throwable) {
                Log.w(TAG, "InputManager reflection failed: ${t2.message}")
                false
            }
        }
    }

    // === GAMEPAD ===

    private fun setButton(keyCode: Int, pressed: Boolean) {
        synchronized(lock) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> dpadUp = pressed
                KeyEvent.KEYCODE_DPAD_DOWN -> dpadDown = pressed
                KeyEvent.KEYCODE_DPAD_LEFT -> dpadLeft = pressed
                KeyEvent.KEYCODE_DPAD_RIGHT -> dpadRight = pressed
                else -> {
                    val bit = VirtualGamepadProtocol.keyCodeToButtonBit(keyCode)
                    if (bit >= 0) {
                        buttonMask = if (pressed) {
                            buttonMask or (1 shl bit)
                        } else {
                            buttonMask and (1 shl bit).inv()
                        }
                    }
                    if (keyCode == KeyEvent.KEYCODE_BUTTON_L2) triggerL = if (pressed) 1f else 0f
                    if (keyCode == KeyEvent.KEYCODE_BUTTON_R2) triggerR = if (pressed) 1f else 0f
                }
            }

            if (uhidGamepadRaf != null) {
                sendUhidGamepadReportLocked()
            } else if (ensureInputManagerInjector()) {
                injectGamepadKeyLocked(keyCode, pressed)
                if (keyCode == KeyEvent.KEYCODE_BUTTON_L2 ||
                    keyCode == KeyEvent.KEYCODE_BUTTON_R2 ||
                    keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT
                ) {
                    injectJoystickMotionLocked()
                }
            }
        }
    }

    private fun setAxes(lx: Float, ly: Float, rx: Float, ry: Float, lt: Float, rt: Float) {
        synchronized(lock) {
            leftX = lx.coerceIn(-1f, 1f)
            leftY = ly.coerceIn(-1f, 1f)
            rightX = rx.coerceIn(-1f, 1f)
            rightY = ry.coerceIn(-1f, 1f)
            triggerL = lt.coerceIn(0f, 1f)
            triggerR = rt.coerceIn(0f, 1f)

            if (uhidGamepadRaf != null) {
                sendUhidGamepadReportLocked()
            } else if (ensureInputManagerInjector()) {
                injectJoystickMotionLocked()
            }
        }
    }

    private fun sendUhidGamepadReportLocked() {
        val raf = uhidGamepadRaf ?: return
        val report = ByteArray(VirtualGamepadProtocol.REPORT_SIZE)
        report[0] = (buttonMask and 0xFF).toByte()
        report[1] = ((buttonMask shr 8) and 0x7F).toByte()
        report[2] = (VirtualGamepadProtocol.encodeHatSwitch(dpadUp, dpadDown, dpadLeft, dpadRight) and 0x0F).toByte()
        report[3] = VirtualGamepadProtocol.axisToByte(leftX)
        report[4] = VirtualGamepadProtocol.axisToByte(leftY)
        report[5] = VirtualGamepadProtocol.axisToByte(rightX)
        report[6] = VirtualGamepadProtocol.axisToByte(rightY)
        report[7] = VirtualGamepadProtocol.triggerToByte(triggerL)
        report[8] = VirtualGamepadProtocol.triggerToByte(triggerR)

        try {
            raf.write(VirtualGamepadProtocol.buildInput2Event(report))
        } catch (t: Throwable) {
            Log.e(TAG, "Failed writing UHID gamepad report", t)
            closeUhidHandle(uhidGamepadRaf, uhidGamepadRunning)
            uhidGamepadRaf = null
            if (uhidKeyboardRaf == null && uhidMouseRaf == null) {
                activeMode = if (ensureInputManagerInjector()) {
                    VirtualGamepadProtocol.MODE_INPUT_MANAGER
                } else {
                    VirtualGamepadProtocol.MODE_UNAVAILABLE
                }
            }
        }
    }

    private fun injectGamepadKeyLocked(keyCode: Int, pressed: Boolean) {
        val im = inputManagerObj ?: return
        val method = injectMethod ?: return
        val now = SystemClock.uptimeMillis()
        val downTime = if (pressed) {
            keyDownTimes[keyCode] = now
            now
        } else {
            keyDownTimes.remove(keyCode) ?: now
        }
        val action = if (pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        val source = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_DPAD or InputDevice.SOURCE_JOYSTICK
        val event = KeyEvent(downTime, now, action, keyCode, 0, 0, -1, 0, 0, source)
        try {
            method.invoke(im, event, INJECT_INPUT_EVENT_MODE_ASYNC)
        } catch (t: Throwable) {
            Log.w(TAG, "injectGamepadKey failed for $keyCode: ${t.message}")
        }
    }

    private fun injectJoystickMotionLocked() {
        val im = inputManagerObj ?: return
        val method = injectMethod ?: return
        val now = SystemClock.uptimeMillis()
        val props = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_UNKNOWN
            }
        )
        val hatX = (if (dpadRight) 1f else 0f) - (if (dpadLeft) 1f else 0f)
        val hatY = (if (dpadDown) 1f else 0f) - (if (dpadUp) 1f else 0f)
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply {
                setAxisValue(MotionEvent.AXIS_X, leftX)
                setAxisValue(MotionEvent.AXIS_Y, leftY)
                setAxisValue(MotionEvent.AXIS_Z, rightX)
                setAxisValue(MotionEvent.AXIS_RZ, rightY)
                setAxisValue(MotionEvent.AXIS_LTRIGGER, triggerL)
                setAxisValue(MotionEvent.AXIS_RTRIGGER, triggerR)
                setAxisValue(MotionEvent.AXIS_BRAKE, triggerL)
                setAxisValue(MotionEvent.AXIS_GAS, triggerR)
                setAxisValue(MotionEvent.AXIS_HAT_X, hatX)
                setAxisValue(MotionEvent.AXIS_HAT_Y, hatY)
            }
        )
        val event = MotionEvent.obtain(
            now, now, MotionEvent.ACTION_MOVE, 1, props, coords, 0, 0, 1f, 1f, 0, 0,
            InputDevice.SOURCE_JOYSTICK or InputDevice.SOURCE_GAMEPAD, 0
        )
        try {
            method.invoke(im, event, INJECT_INPUT_EVENT_MODE_ASYNC)
        } catch (t: Throwable) {
            Log.w(TAG, "injectJoystickMotion failed: ${t.message}")
        } finally {
            event.recycle()
        }
    }

    // === REAL HID KEYBOARD ===

    private fun sendUhidKeyboardReportLocked() {
        val raf = uhidKeyboardRaf ?: return
        val report = ByteArray(VirtualGamepadProtocol.KEYBOARD_REPORT_SIZE)
        report[0] = (kbModifiers and 0xFF).toByte()
        report[1] = 0
        var slot = 2
        for (usage in kbPressedUsages) {
            if (slot >= report.size) break
            report[slot++] = usage.toByte()
        }
        try {
            raf.write(VirtualGamepadProtocol.buildInput2Event(report))
        } catch (t: Throwable) {
            Log.e(TAG, "Failed writing UHID keyboard report", t)
            closeUhidHandle(uhidKeyboardRaf, uhidKeyboardRunning)
            uhidKeyboardRaf = null
        }
    }

    private fun sendKeyboardKey(keyCode: Int, pressed: Boolean) {
        synchronized(lock) {
            // 1. Prefer REAL kernel /dev/uhid Keyboard device!
            if (uhidKeyboardRaf != null) {
                val modBit = VirtualGamepadProtocol.keyCodeToModifierBit(keyCode)
                if (modBit != 0) {
                    kbModifiers = if (pressed) kbModifiers or modBit else kbModifiers and modBit.inv()
                    sendUhidKeyboardReportLocked()
                    return@synchronized
                }
                val usage = VirtualGamepadProtocol.keyCodeToHidUsage(keyCode)
                if (usage != 0) {
                    if (pressed) kbPressedUsages.add(usage) else kbPressedUsages.remove(usage)
                    sendUhidKeyboardReportLocked()
                    return@synchronized
                }
            }

            // 2. Fallback: InputManager injection
            if (!ensureInputManagerInjector()) return@synchronized
            val im = inputManagerObj ?: return@synchronized
            val method = injectMethod ?: return@synchronized
            val now = SystemClock.uptimeMillis()
            val downTime = if (pressed) {
                keyDownTimes[keyCode] = now
                now
            } else {
                keyDownTimes.remove(keyCode) ?: now
            }
            val action = if (pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
            val event = KeyEvent(downTime, now, action, keyCode, 0, 0, -1, 0, 0, InputDevice.SOURCE_KEYBOARD)
            try {
                method.invoke(im, event, INJECT_INPUT_EVENT_MODE_ASYNC)
            } catch (t: Throwable) {
                Log.w(TAG, "sendKeyboardKey fallback failed for $keyCode: ${t.message}")
            }
        }
    }

    // === REAL HID MOUSE ===

    private fun sendUhidMouseReportLocked(dx: Int, dy: Int, wheel: Int) {
        val raf = uhidMouseRaf ?: return
        val report = ByteArray(VirtualGamepadProtocol.MOUSE_REPORT_SIZE)
        report[0] = (hidMouseButtons and 0x07).toByte()
        report[1] = dx.coerceIn(-127, 127).toByte()
        report[2] = dy.coerceIn(-127, 127).toByte()
        report[3] = wheel.coerceIn(-127, 127).toByte()
        try {
            raf.write(VirtualGamepadProtocol.buildInput2Event(report))
        } catch (t: Throwable) {
            Log.e(TAG, "Failed writing UHID mouse report", t)
            closeUhidHandle(uhidMouseRaf, uhidMouseRunning)
            uhidMouseRaf = null
        }
    }

    private var fallbackCursorInitialized = false

    private fun sendMouseMove(dx: Float, dy: Float, maxW: Float, maxH: Float) {
        synchronized(lock) {
            val safeDx = dx.coerceIn(-250f, 250f)
            val safeDy = dy.coerceIn(-250f, 250f)

            // 1. Prefer REAL kernel /dev/uhid Mouse device -> draws REAL Android system cursor!
            if (uhidMouseRaf != null) {
                mouseRemX += safeDx
                mouseRemY += safeDy
                var sendX = mouseRemX.toInt()
                var sendY = mouseRemY.toInt()
                mouseRemX -= sendX
                mouseRemY -= sendY
                // Split large swipes cleanly into [-127, 127] relative HID packets
                while (sendX != 0 || sendY != 0) {
                    val stepX = sendX.coerceIn(-127, 127)
                    val stepY = sendY.coerceIn(-127, 127)
                    sendUhidMouseReportLocked(stepX, stepY, 0)
                    sendX -= stepX
                    sendY -= stepY
                }
                return@synchronized
            }

            // 2. Fallback: InputManager injection
            if (!ensureInputManagerInjector()) return@synchronized
            val im = inputManagerObj ?: return@synchronized
            val method = injectMethod ?: return@synchronized
            val safeW = maxW.coerceAtLeast(100f)
            val safeH = maxH.coerceAtLeast(100f)
            if (!fallbackCursorInitialized) {
                cursorX = safeW / 2f
                cursorY = safeH / 2f
                fallbackCursorInitialized = true
            }
            cursorX = (cursorX + safeDx).coerceIn(0f, safeW)
            cursorY = (cursorY + safeDy).coerceIn(0f, safeH)
            val now = SystemClock.uptimeMillis()
            val props = arrayOf(
                MotionEvent.PointerProperties().apply {
                    id = 0
                    toolType = MotionEvent.TOOL_TYPE_MOUSE
                }
            )
            val coords = arrayOf(
                MotionEvent.PointerCoords().apply {
                    x = cursorX
                    y = cursorY
                    setAxisValue(MotionEvent.AXIS_RELATIVE_X, dx)
                    setAxisValue(MotionEvent.AXIS_RELATIVE_Y, dy)
                }
            )

            // Emit HOVER_ENTER once before HOVER_MOVE so apps accept mouse hover events
            if (mouseButtonState == 0 && !hoverActive) {
                hoverActive = true
                val enter = MotionEvent.obtain(
                    now, now, MotionEvent.ACTION_HOVER_ENTER, 1, props, coords, 0, 0, 1f, 1f, 0, 0,
                    InputDevice.SOURCE_MOUSE, 0
                )
                try {
                    method.invoke(im, enter, INJECT_INPUT_EVENT_MODE_ASYNC)
                } catch (_: Throwable) {
                } finally {
                    enter.recycle()
                }
            }

            val action = if (mouseButtonState != 0) MotionEvent.ACTION_MOVE else MotionEvent.ACTION_HOVER_MOVE
            val downTime = if (mouseButtonState != 0) mouseDownTime else now
            val event = MotionEvent.obtain(
                downTime, now, action, 1, props, coords, 0, mouseButtonState, 1f, 1f, 0, 0,
                InputDevice.SOURCE_MOUSE, 0
            )
            try {
                method.invoke(im, event, INJECT_INPUT_EVENT_MODE_ASYNC)
            } catch (t: Throwable) {
                Log.w(TAG, "sendMouseMove fallback failed: ${t.message}")
            } finally {
                event.recycle()
            }
        }
    }

    private fun sendMouseButton(button: Int, pressed: Boolean) {
        synchronized(lock) {
            val hidBit = when (button) {
                1 -> 0x01 // Left
                2 -> 0x02 // Right
                3 -> 0x04 // Middle
                else -> return@synchronized
            }

            // 1. Prefer REAL kernel /dev/uhid Mouse device!
            if (uhidMouseRaf != null) {
                hidMouseButtons = if (pressed) hidMouseButtons or hidBit else hidMouseButtons and hidBit.inv()
                sendUhidMouseReportLocked(0, 0, 0)
                return@synchronized
            }

            // 2. Fallback: InputManager injection
            if (!ensureInputManagerInjector()) return@synchronized
            val im = inputManagerObj ?: return@synchronized
            val method = injectMethod ?: return@synchronized
            val flag = when (button) {
                1 -> MotionEvent.BUTTON_PRIMARY
                2 -> MotionEvent.BUTTON_SECONDARY
                else -> MotionEvent.BUTTON_TERTIARY
            }
            val now = SystemClock.uptimeMillis()
            if (pressed) {
                if (mouseButtonState == 0) mouseDownTime = now
                mouseButtonState = mouseButtonState or flag
            } else {
                mouseButtonState = mouseButtonState and flag.inv()
            }
            val props = arrayOf(
                MotionEvent.PointerProperties().apply {
                    id = 0
                    toolType = MotionEvent.TOOL_TYPE_MOUSE
                }
            )
            val coords = arrayOf(
                MotionEvent.PointerCoords().apply {
                    x = cursorX
                    y = cursorY
                }
            )
            val action = if (pressed) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_UP
            val event = MotionEvent.obtain(
                mouseDownTime, now, action, 1, props, coords, 0, mouseButtonState, 1f, 1f, 0, 0,
                InputDevice.SOURCE_MOUSE, 0
            )
            try {
                method.invoke(im, event, INJECT_INPUT_EVENT_MODE_ASYNC)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && abs(flag) > 0) {
                    val btnAction = if (pressed) MotionEvent.ACTION_BUTTON_PRESS else MotionEvent.ACTION_BUTTON_RELEASE
                    val btnEvent = MotionEvent.obtain(
                        mouseDownTime, now, btnAction, 1, props, coords, 0, mouseButtonState, 1f, 1f, 0, 0,
                        InputDevice.SOURCE_MOUSE, 0
                    )
                    try {
                        method.invoke(im, btnEvent, INJECT_INPUT_EVENT_MODE_ASYNC)
                    } finally {
                        btnEvent.recycle()
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "sendMouseButton fallback failed: ${t.message}")
            } finally {
                event.recycle()
            }
        }
    }

    private fun sendMouseScroll(vScroll: Float) {
        synchronized(lock) {
            if (uhidMouseRaf != null) {
                val ticks = if (vScroll >= 0f) 1 else -1
                sendUhidMouseReportLocked(0, 0, ticks)
                return@synchronized
            }

            if (!ensureInputManagerInjector()) return@synchronized
            val im = inputManagerObj ?: return@synchronized
            val method = injectMethod ?: return@synchronized
            val now = SystemClock.uptimeMillis()
            val props = arrayOf(
                MotionEvent.PointerProperties().apply {
                    id = 0
                    toolType = MotionEvent.TOOL_TYPE_MOUSE
                }
            )
            val coords = arrayOf(
                MotionEvent.PointerCoords().apply {
                    x = cursorX
                    y = cursorY
                    setAxisValue(MotionEvent.AXIS_VSCROLL, vScroll)
                }
            )
            val event = MotionEvent.obtain(
                now, now, MotionEvent.ACTION_SCROLL, 1, props, coords, 0, mouseButtonState, 1f, 1f, 0, 0,
                InputDevice.SOURCE_MOUSE, 0
            )
            try {
                method.invoke(im, event, INJECT_INPUT_EVENT_MODE_ASYNC)
            } catch (t: Throwable) {
                Log.w(TAG, "sendMouseScroll fallback failed: ${t.message}")
            } finally {
                event.recycle()
            }
        }
    }

    // === RESET & LIFECYCLE ===

    private fun resetState() {
        synchronized(lock) {
            buttonMask = 0
            dpadUp = false
            dpadDown = false
            dpadLeft = false
            dpadRight = false
            leftX = 0f
            leftY = 0f
            rightX = 0f
            rightY = 0f
            triggerL = 0f
            triggerR = 0f
            kbModifiers = 0
            kbPressedUsages.clear()
            hidMouseButtons = 0
            mouseRemX = 0f
            mouseRemY = 0f
            mouseButtonState = 0
            hoverActive = false

            if (uhidGamepadRaf != null) sendUhidGamepadReportLocked()
            if (uhidKeyboardRaf != null) sendUhidKeyboardReportLocked()
            if (uhidMouseRaf != null) sendUhidMouseReportLocked(0, 0, 0)

            if (activeMode == VirtualGamepadProtocol.MODE_INPUT_MANAGER) {
                keyDownTimes.keys.toList().forEach { key -> injectGamepadKeyLocked(key, false) }
                injectJoystickMotionLocked()
            }
        }
    }

    private fun disconnect() {
        synchronized(lock) {
            touchScreenOffRequested = false
            setSystemTouchMode(true)
            disconnectLocked()
        }
    }

    private fun disconnectLocked() {
        closeUhidHandle(uhidGamepadRaf, uhidGamepadRunning)
        uhidGamepadRaf = null
        closeUhidHandle(uhidKeyboardRaf, uhidKeyboardRunning)
        uhidKeyboardRaf = null
        closeUhidHandle(uhidMouseRaf, uhidMouseRunning)
        uhidMouseRaf = null

        kbModifiers = 0
        kbPressedUsages.clear()
        hidMouseButtons = 0
        mouseRemX = 0f
        mouseRemY = 0f
        keyDownTimes.clear()
        activeMode = VirtualGamepadProtocol.MODE_DISCONNECTED
    }

    private fun setSystemTouchMode(inTouchMode: Boolean) {
        // 1. Try IWindowManager.setInTouchMode(boolean, int) on Android 13+/14+/15+
        // 2. Fallback to IWindowManager.setInTouchMode(boolean) on older Android versions
        try {
            val wmgClass = Class.forName("android.view.WindowManagerGlobal")
            val wmService = wmgClass.getMethod("getWindowManagerService").invoke(null) ?: return
            val wmClass = wmService.javaClass
            val invoked = try {
                val m = wmClass.getMethod(
                    "setInTouchMode",
                    Boolean::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType
                )
                m.invoke(wmService, inTouchMode, 0) // Display.DEFAULT_DISPLAY = 0
                true
            } catch (_: NoSuchMethodException) {
                false
            }
            if (!invoked) {
                val m1 = wmClass.getMethod("setInTouchMode", Boolean::class.javaPrimitiveType)
                m1.invoke(wmService, inTouchMode)
            }
            Log.i(TAG, "setInTouchMode($inTouchMode) applied via IWindowManager")
        } catch (t: Throwable) {
            Log.w(TAG, "setInTouchMode($inTouchMode) failed: ${t.message}")
        }
        // Also nudge Android's input manager / settings focus state safely if disabling touch mode
        if (!inTouchMode) {
            try {
                // Keep touch mode false so apps immediately drop touch-mode focus chrome
                val imClass = Class.forName("android.hardware.input.InputManagerGlobal")
                val im = imClass.getMethod("getInstance").invoke(null)
                if (im != null) {
                    val m = im.javaClass.getMethod(
                        "setInTouchMode",
                        Boolean::class.javaPrimitiveType,
                        Int::class.javaPrimitiveType
                    )
                    m.invoke(im, false, 0)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun closeUhidHandle(raf: RandomAccessFile?, runningFlag: AtomicBoolean) {
        runningFlag.set(false)
        if (raf == null) return
        try {
            raf.write(VirtualGamepadProtocol.buildDestroyEvent())
        } catch (_: Throwable) {
        }
        try {
            raf.close()
        } catch (_: Throwable) {
        }
    }

    private fun destroyInternal() {
        synchronized(lock) {
            if (touchScreenOffRequested) {
                touchScreenOffRequested = false
                setSystemTouchMode(true)
            }
            disconnectLocked()
        }
    }
}
