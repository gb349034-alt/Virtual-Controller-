package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.hardware.input.InputManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import com.example.model.ControllerSettingsStore
import com.example.model.ControllerType
import com.example.model.MacroRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.util.concurrent.atomic.AtomicBoolean

enum class GamepadBackend(val label: String) {
    DISCONNECTED("Not Connected"),
    UHID_HARDWARE("Real Virtual Gamepad (UHID)"),
    INPUT_MANAGER("Direct InputManager (Gamepad)"),
    SHELL_FALLBACK("Shizuku Shell Fallback")
}

data class DetectedGamepad(
    val id: Int,
    val name: String,
    val vendorId: Int,
    val productId: Int,
    val isVirtual: Boolean,
    val kind: String = "Gamepad"
)

data class ShizukuUiState(
    val isInstalled: Boolean = false,
    val isBinderAlive: Boolean = false,
    val isAuthorized: Boolean = false,
    val isPreV11: Boolean = false,
    val version: Int = -1,
    val uid: Int = -1,
    val backend: GamepadBackend = GamepadBackend.DISCONNECTED,
    val isServiceBound: Boolean = false,
    val connectedDeviceName: String = "",
    val detectedGamepads: List<DetectedGamepad> = emptyList(),
    val statusMessage: String = "Checking Shizuku status...",
    val lastActionLog: String = ""
)

object ShizukuHelper {
    private const val TAG = "ShizukuHelper"
    const val SHIZUKU_PACKAGE = "moe.shizuku.manager"
    const val REQUEST_CODE_PERMISSION = 1001

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val mainHandler = Handler(Looper.getMainLooper())
    private val initialized = AtomicBoolean(false)
    private val bindingInProgress = AtomicBoolean(false)

    private val _state = MutableStateFlow(ShizukuUiState())
    val state: StateFlow<ShizukuUiState> = _state.asStateFlow()

    private var appContext: Context? = null
    private var inputManager: InputManager? = null
    private var remoteBinder: IBinder? = null
    private var userServiceArgs: Shizuku.UserServiceArgs? = null

    // Persistent shell fallback
    private var shellProcess: Process? = null
    private var shellWriter: BufferedWriter? = null
    private val shellLock = Any()

    // Full simultaneous axis state
    private val axisLock = Any()
    private var leftX: Float = 0f
    private var leftY: Float = 0f
    private var rightX: Float = 0f
    private var rightY: Float = 0f
    private var triggerL: Float = 0f
    private var triggerR: Float = 0f

    // Shell fallback stick state
    private val activeLeftStickKeys = mutableSetOf<Int>()
    private val activeRightStickKeys = mutableSetOf<Int>()

    private val inputDeviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) {
            scanConnectedGamepads()
        }

        override fun onInputDeviceRemoved(deviceId: Int) {
            scanConnectedGamepads()
        }

        override fun onInputDeviceChanged(deviceId: Int) {
            scanConnectedGamepads()
        }
    }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            Log.i(TAG, "ControllerUserService connected")
            bindingInProgress.set(false)
            remoteBinder = service
            _state.update { it.copy(isServiceBound = true) }
            connectVirtualController(ControllerSettingsStore.settings.value.type)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Log.i(TAG, "ControllerUserService disconnected")
            bindingInProgress.set(false)
            remoteBinder = null
            _state.update {
                it.copy(
                    isServiceBound = false,
                    backend = GamepadBackend.DISCONNECTED,
                    connectedDeviceName = ""
                )
            }
            scanConnectedGamepads()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        Log.d(TAG, "Shizuku binder received")
        refreshState("Shizuku binder connected.")
        if (hasPermission()) {
            bindGamepadService()
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.d(TAG, "Shizuku binder dead")
        remoteBinder = null
        bindingInProgress.set(false)
        closeShell()
        _state.update {
            it.copy(
                isBinderAlive = false,
                isAuthorized = false,
                isServiceBound = false,
                backend = GamepadBackend.DISCONNECTED,
                connectedDeviceName = "",
                version = -1,
                uid = -1,
                statusMessage = "Shizuku service stopped. Open Shizuku and start it again."
            )
        }
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_PERMISSION) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                Log.d(TAG, "Shizuku permission result: granted=$granted")
                refreshState(
                    if (granted) "Shizuku authorized! Connecting virtual controller..."
                    else "Shizuku permission denied. Tap 'Grant Shizuku' to try again."
                )
                if (granted) {
                    bindGamepadService()
                }
            }
        }

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        ControllerSettingsStore.init(ctx)
        MacroRecorder.init(ctx)
        com.example.ai.GeminiAgentController.initMemory(ctx)
        if (initialized.compareAndSet(false, true)) {
            try {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to register Shizuku listeners", t)
            }
            try {
                val im = ctx.getSystemService(Context.INPUT_SERVICE) as? InputManager
                inputManager = im
                im?.registerInputDeviceListener(inputDeviceListener, mainHandler)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to register InputDeviceListener", t)
            }
        }
        refreshState()
        scanConnectedGamepads()
        if (hasPermission()) {
            bindGamepadService()
        }
    }

    fun scanConnectedGamepads() {
        val devices = mutableListOf<DetectedGamepad>()
        try {
            val ids = InputDevice.getDeviceIds()
            for (id in ids) {
                val dev = InputDevice.getDevice(id) ?: continue
                val sources = dev.sources
                val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                val isJoystick = (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                val isMouse = (sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
                val isKeyboard = (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
                    dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
                val isVirtual = dev.name.contains("VirtController", ignoreCase = true) ||
                    dev.vendorId == VirtualGamepadProtocol.VENDOR_ID

                val kind = when {
                    isGamepad || isJoystick -> "Gamepad"
                    isMouse && isVirtual -> "Mouse"
                    isKeyboard && isVirtual -> "Keyboard"
                    isMouse && !dev.isVirtual -> "Mouse"
                    isKeyboard && !dev.isVirtual -> "Keyboard"
                    else -> null
                }
                if (kind != null) {
                    devices.add(
                        DetectedGamepad(
                            id = dev.id,
                            name = dev.name,
                            vendorId = dev.vendorId,
                            productId = dev.productId,
                            isVirtual = isVirtual,
                            kind = kind
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed scanning input devices: ${t.message}")
        }
        val virtualDevs = devices.filter { it.isVirtual }
        val connectedSummary = virtualDevs.joinToString(" + ") { it.name }
        _state.update {
            it.copy(
                detectedGamepads = devices,
                connectedDeviceName = connectedSummary.ifEmpty { it.connectedDeviceName }
            )
        }
    }

    fun bindGamepadService() {
        val ctx = appContext ?: return
        if (!hasPermission()) return
        if (remoteBinder != null) {
            connectVirtualController(ControllerSettingsStore.settings.value.type)
            return
        }
        if (!bindingInProgress.compareAndSet(false, true)) return

        try {
            val args = Shizuku.UserServiceArgs(
                ComponentName(ctx.packageName, ControllerUserService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix("gamepad")
                .debuggable(false)
                .version(6)
            userServiceArgs = args
            Shizuku.bindUserService(args, userServiceConnection)
            _state.update {
                it.copy(statusMessage = "Binding virtual controller service via Shizuku...")
            }
        } catch (t: Throwable) {
            bindingInProgress.set(false)
            Log.e(TAG, "Failed to bind ControllerUserService", t)
            _state.update {
                it.copy(
                    backend = GamepadBackend.SHELL_FALLBACK,
                    statusMessage = "Using Shizuku shell fallback: ${t.localizedMessage}"
                )
            }
        }
    }

    fun connectVirtualController(type: ControllerType) {
        val binder = remoteBinder
        if (binder == null) {
            if (hasPermission()) {
                bindGamepadService()
            }
            return
        }
        scope.launch {
            val mode = transactConnect(binder, type.ordinal)
            val backend = when (mode) {
                VirtualGamepadProtocol.MODE_UHID_HARDWARE -> GamepadBackend.UHID_HARDWARE
                VirtualGamepadProtocol.MODE_INPUT_MANAGER -> GamepadBackend.INPUT_MANAGER
                else -> GamepadBackend.SHELL_FALLBACK
            }
            val expectedName = VirtualGamepadProtocol.deviceNameForType(type.ordinal)
            val isKbm = VirtualGamepadProtocol.isKeyboardMouseType(type.ordinal)
            val statusMsg = when (backend) {
                GamepadBackend.UHID_HARDWARE -> if (isKbm) {
                    "Real Keyboard & Mouse connected: ${VirtualGamepadProtocol.DEVICE_NAME_KEYBOARD} + ${VirtualGamepadProtocol.DEVICE_NAME_MOUSE}"
                } else {
                    "Real controller connected: $expectedName (visible to all apps)"
                }
                GamepadBackend.INPUT_MANAGER -> if (isKbm) {
                    "Connected via direct Keyboard/Mouse InputManager injection (/dev/uhid restricted on this ROM)"
                } else {
                    "Connected via direct Gamepad InputManager injection (/dev/uhid restricted on this ROM)"
                }
                else ->
                    "Shizuku active in shell fallback mode"
            }
            _state.update {
                it.copy(
                    backend = backend,
                    connectedDeviceName = if (backend == GamepadBackend.UHID_HARDWARE) expectedName else "",
                    statusMessage = statusMsg
                )
            }
            mainHandler.postDelayed({ scanConnectedGamepads() }, 350L)
        }
    }

    fun disconnectVirtualController() {
        val binder = remoteBinder ?: return
        scope.launch {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(VirtualGamepadProtocol.DESCRIPTOR)
                binder.transact(VirtualGamepadProtocol.TRANSACTION_DISCONNECT, data, reply, 0)
                reply.readException()
            } catch (t: Throwable) {
                Log.w(TAG, "disconnect transact failed: ${t.message}")
            } finally {
                data.recycle()
                reply.recycle()
            }
            _state.update {
                it.copy(
                    backend = GamepadBackend.DISCONNECTED,
                    connectedDeviceName = "",
                    statusMessage = "Virtual controller disconnected."
                )
            }
            mainHandler.postDelayed({ scanConnectedGamepads() }, 250L)
        }
    }

    fun resetControllerState() {
        synchronized(axisLock) {
            leftX = 0f; leftY = 0f; rightX = 0f; rightY = 0f; triggerL = 0f; triggerR = 0f
        }
        val binder = remoteBinder ?: return
        scope.launch {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(VirtualGamepadProtocol.DESCRIPTOR)
                binder.transact(VirtualGamepadProtocol.TRANSACTION_RESET_STATE, data, reply, 0)
                reply.readException()
            } catch (_: Throwable) {
            } finally {
                data.recycle()
                reply.recycle()
            }
        }
    }

    private fun transactConnect(binder: IBinder, typeOrdinal: Int): Int {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(VirtualGamepadProtocol.DESCRIPTOR)
            data.writeInt(typeOrdinal)
            binder.transact(VirtualGamepadProtocol.TRANSACTION_CONNECT, data, reply, 0)
            reply.readException()
            reply.readInt()
        } catch (t: Throwable) {
            Log.e(TAG, "connect transact failed", t)
            VirtualGamepadProtocol.MODE_UNAVAILABLE
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    fun isShizukuInstalled(context: Context? = appContext): Boolean {
        if (context == null) return false
        return try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun openShizukuApp(context: Context): Boolean {
        return try {
            val intent: Intent? = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to open Shizuku app", t)
            false
        }
    }

    fun refreshState(overrideMessage: String? = null) {
        val installed = isShizukuInstalled()
        val binderAlive = try {
            Shizuku.pingBinder()
        } catch (t: Throwable) {
            Log.w(TAG, "pingBinder failed: ${t.message}")
            false
        }

        if (!binderAlive) {
            closeShell()
            val msg = overrideMessage ?: when {
                !installed -> "Shizuku app not installed. Install Shizuku to connect a real virtual controller."
                else -> "Shizuku is installed but not running. Open Shizuku and start Wireless/Root service."
            }
            _state.update {
                it.copy(
                    isInstalled = installed,
                    isBinderAlive = false,
                    isAuthorized = false,
                    isPreV11 = false,
                    version = -1,
                    uid = -1,
                    statusMessage = msg
                )
            }
            return
        }

        val preV11 = try { Shizuku.isPreV11() } catch (_: Throwable) { false }
        val version = try { Shizuku.getVersion() } catch (_: Throwable) { -1 }
        val uid = try { Shizuku.getUid() } catch (_: Throwable) { -1 }
        val authorized = if (preV11) false else try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }

        val currentBackend = _state.value.backend
        val msg = overrideMessage ?: when {
            preV11 -> "Shizuku version is too old (pre-v11). Please update Shizuku."
            authorized && currentBackend == GamepadBackend.UHID_HARDWARE ->
                "Real controller connected: ${_state.value.connectedDeviceName}"
            authorized && currentBackend == GamepadBackend.INPUT_MANAGER ->
                "Connected via direct Gamepad InputManager injection"
            authorized -> "Authorized via Shizuku (v$version, uid $uid). Ready to connect."
            else -> "Shizuku is running (v$version). Tap 'Grant Shizuku' to authorize controller access."
        }

        _state.update {
            it.copy(
                isInstalled = true,
                isBinderAlive = true,
                isAuthorized = authorized,
                isPreV11 = preV11,
                version = version,
                uid = uid,
                statusMessage = msg
            )
        }
        scanConnectedGamepads()
    }

    fun requestPermission(): Boolean {
        refreshState()
        val current = _state.value
        if (!current.isBinderAlive) {
            _state.update {
                it.copy(
                    statusMessage = if (current.isInstalled) {
                        "Shizuku isn't running yet. Tap 'Open Shizuku' and start the service first."
                    } else {
                        "Shizuku app isn't installed on this device."
                    }
                )
            }
            return false
        }
        if (current.isPreV11) {
            _state.update {
                it.copy(statusMessage = "Shizuku version is too old. Please update Shizuku to v11+.")
            }
            return false
        }
        if (current.isAuthorized) {
            bindGamepadService()
            return true
        }
        return try {
            if (try { Shizuku.shouldShowRequestPermissionRationale() } catch (_: Throwable) { false }) {
                _state.update {
                    it.copy(
                        statusMessage = "Enable VirtController inside Shizuku > Authorized apps."
                    )
                }
            }
            Shizuku.requestPermission(REQUEST_CODE_PERMISSION)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to request Shizuku permission", t)
            _state.update {
                it.copy(statusMessage = "Could not request Shizuku permission: ${t.localizedMessage ?: t.javaClass.simpleName}")
            }
            false
        }
    }

    fun hasPermission(): Boolean {
        return try {
            Shizuku.pingBinder() &&
                !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Sends a real press or release event (true hold support) via UHID / InputManager,
     * falling back to persistent Shizuku shell only if UserService is unavailable.
     */
    fun setButtonPressed(keyCode: Int, pressed: Boolean, label: String = "KEY_$keyCode") {
        // Mirror trigger digital press into full analog axis state for consistent state
        if (keyCode == KeyEvent.KEYCODE_BUTTON_L2) {
            synchronized(axisLock) { triggerL = if (pressed) 1f else 0f }
        } else if (keyCode == KeyEvent.KEYCODE_BUTTON_R2) {
            synchronized(axisLock) { triggerR = if (pressed) 1f else 0f }
        }

        val binder = remoteBinder
        val backend = _state.value.backend
        if (binder != null &&
            (backend == GamepadBackend.UHID_HARDWARE || backend == GamepadBackend.INPUT_MANAGER)
        ) {
            scope.launch {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(VirtualGamepadProtocol.DESCRIPTOR)
                    data.writeInt(keyCode)
                    data.writeInt(if (pressed) 1 else 0)
                    binder.transact(VirtualGamepadProtocol.TRANSACTION_SET_BUTTON, data, reply, 0)
                    reply.readException()
                    val action = if (pressed) "DOWN" else "UP"
                    _state.update {
                        it.copy(lastActionLog = "${backend.label}: $label $action")
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "setButton transact failed: ${t.message}")
                    if (pressed) sendShellCommandAsync("input keyevent $keyCode", "$label ($keyCode)")
                } finally {
                    data.recycle()
                    reply.recycle()
                }
            }
            return
        }

        // Shell fallback only fires on press
        if (pressed) {
            sendShellCommandAsync("input keyevent $keyCode", "$label ($keyCode)")
        }
    }

    /**
     * Backward-compatible one-shot tap helper.
     */
    fun injectKeyEvent(keyCode: Int, label: String = "KEY_$keyCode") {
        setButtonPressed(keyCode, true, label)
        mainHandler.postDelayed({ setButtonPressed(keyCode, false, label) }, 45L)
    }

    /**
     * Sends real-time analog stick vectors (-1f..1f) for simultaneous Left & Right sticks.
     */
    fun updateAnalogStick(
        isLeft: Boolean,
        x: Float,
        y: Float,
        deadzone: Float = 0.08f,
        record: Boolean = true
    ) {
        val cleanX = if (kotlin.math.abs(x) < deadzone) 0f else x.coerceIn(-1f, 1f)
        val cleanY = if (kotlin.math.abs(y) < deadzone) 0f else y.coerceIn(-1f, 1f)
        if (record) {
            MacroRecorder.recordStick(isLeft, cleanX, cleanY)
        }

        val snapshot = synchronized(axisLock) {
            if (isLeft) {
                leftX = cleanX
                leftY = cleanY
            } else {
                rightX = cleanX
                rightY = cleanY
            }
            floatArrayOf(leftX, leftY, rightX, rightY, triggerL, triggerR)
        }
        val lx = snapshot[0]
        val ly = snapshot[1]
        val rx = snapshot[2]
        val ry = snapshot[3]
        val lt = snapshot[4]
        val rt = snapshot[5]

        val binder = remoteBinder
        val backend = _state.value.backend
        if (binder != null &&
            (backend == GamepadBackend.UHID_HARDWARE || backend == GamepadBackend.INPUT_MANAGER)
        ) {
            scope.launch {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(VirtualGamepadProtocol.DESCRIPTOR)
                    data.writeFloat(lx)
                    data.writeFloat(ly)
                    data.writeFloat(rx)
                    data.writeFloat(ry)
                    data.writeFloat(lt)
                    data.writeFloat(rt)
                    binder.transact(VirtualGamepadProtocol.TRANSACTION_SET_AXIS, data, reply, 0)
                    reply.readException()
                } catch (t: Throwable) {
                    Log.w(TAG, "setAxis transact failed: ${t.message}")
                } finally {
                    data.recycle()
                    reply.recycle()
                }
            }
            return
        }

        // Shell fallback when UserService isn't bound
        val shellDeadzone = 0.35f
        val targetSet = if (isLeft) activeLeftStickKeys else activeRightStickKeys
        val desired = mutableSetOf<Int>()
        if (x < -shellDeadzone) desired.add(KeyEvent.KEYCODE_DPAD_LEFT)
        if (x > shellDeadzone) desired.add(KeyEvent.KEYCODE_DPAD_RIGHT)
        if (y < -shellDeadzone) desired.add(KeyEvent.KEYCODE_DPAD_UP)
        if (y > shellDeadzone) desired.add(KeyEvent.KEYCODE_DPAD_DOWN)

        val added = synchronized(targetSet) {
            val newKeys = desired - targetSet
            targetSet.clear()
            targetSet.addAll(desired)
            newKeys
        }
        if (added.isNotEmpty()) {
            val stickName = if (isLeft) "LS" else "RS"
            added.forEach { code ->
                sendShellCommandAsync("input keyevent $code", "$stickName dir ($code)")
            }
        }
    }

    fun releaseAnalogStick(isLeft: Boolean) {
        updateAnalogStick(isLeft, 0f, 0f, deadzone = 0f, record = true)
        val targetSet = if (isLeft) activeLeftStickKeys else activeRightStickKeys
        synchronized(targetSet) { targetSet.clear() }
    }

    private fun ensureShellWriter(): BufferedWriter? {
        synchronized(shellLock) {
            if (shellProcess != null && shellWriter != null) return shellWriter
            return try {
                val method = Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java
                )
                method.isAccessible = true
                val proc = method.invoke(null, arrayOf("sh"), null, null) as Process
                val writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
                shellProcess = proc
                shellWriter = writer
                writer
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to start persistent Shizuku shell", t)
                shellProcess = null
                shellWriter = null
                null
            }
        }
    }

    private fun closeShell() {
        synchronized(shellLock) {
            try { shellWriter?.close() } catch (_: Throwable) {}
            try { shellProcess?.destroy() } catch (_: Throwable) {}
            shellWriter = null
            shellProcess = null
        }
    }

    fun sendShellCommandAsync(command: String, label: String = command) {
        if (!hasPermission()) {
            _state.update {
                it.copy(lastActionLog = "Preview: $label (Grant Shizuku to connect controller)")
            }
            return
        }
        scope.launch {
            val success = runShellCommand(command)
            _state.update {
                it.copy(
                    lastActionLog = if (success) "Sent via Shizuku shell: $label"
                    else "Failed to send: $label"
                )
            }
        }
    }

    private fun runShellCommand(command: String): Boolean {
        return synchronized(shellLock) {
            try {
                val writer = ensureShellWriter() ?: return false
                writer.write(command)
                writer.newLine()
                writer.flush()
                true
            } catch (t: Throwable) {
                closeShell()
                try {
                    val retryWriter = ensureShellWriter() ?: return false
                    retryWriter.write(command)
                    retryWriter.newLine()
                    retryWriter.flush()
                    true
                } catch (_: Throwable) {
                    closeShell()
                    false
                }
            }
        }
    }

    // === KEYBOARD & MOUSE INJECTION ===

    fun sendKeyboardKey(keyCode: Int, pressed: Boolean, label: String = "KEY_$keyCode") {
        val binder = remoteBinder
        if (binder != null) {
            scope.launch {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(VirtualGamepadProtocol.DESCRIPTOR)
                    data.writeInt(keyCode)
                    data.writeInt(if (pressed) 1 else 0)
                    binder.transact(VirtualGamepadProtocol.TRANSACTION_SEND_KEY, data, reply, 0)
                    reply.readException()
                    val action = if (pressed) "DOWN" else "UP"
                    _state.update { it.copy(lastActionLog = "KB: $label $action") }
                } catch (t: Throwable) {
                    if (pressed) sendShellCommandAsync("input keyevent $keyCode", label)
                } finally {
                    data.recycle()
                    reply.recycle()
                }
            }
            return
        }
        if (pressed) {
            sendShellCommandAsync("input keyevent $keyCode", label)
        }
    }

    private val mouseLock = Any()
    private var pendingMouseDx = 0f
    private var pendingMouseDy = 0f
    private var pendingMouseW = 1280f
    private var pendingMouseH = 720f
    private var mouseFlushScheduled = false

    private fun flushPendingMouseLocked(binder: IBinder) {
        val dx: Float
        val dy: Float
        val maxW: Float
        val maxH: Float
        synchronized(mouseLock) {
            dx = pendingMouseDx
            dy = pendingMouseDy
            maxW = pendingMouseW
            maxH = pendingMouseH
            pendingMouseDx = 0f
            pendingMouseDy = 0f
            mouseFlushScheduled = false
        }
        if (dx == 0f && dy == 0f) return
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(VirtualGamepadProtocol.DESCRIPTOR)
            data.writeFloat(dx)
            data.writeFloat(dy)
            data.writeFloat(maxW)
            data.writeFloat(maxH)
            binder.transact(VirtualGamepadProtocol.TRANSACTION_MOUSE_MOVE, data, reply, 0)
            reply.readException()
        } catch (_: Throwable) {
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    fun sendMouseMove(dx: Float, dy: Float, maxW: Float, maxH: Float, record: Boolean = true) {
        if (record) {
            MacroRecorder.recordMouseMove(dx, dy, maxW, maxH)
        }
        val binder = remoteBinder
        if (binder == null) {
            if (hasPermission()) bindGamepadService()
            return
        }
        val shouldLaunch = synchronized(mouseLock) {
            pendingMouseDx += dx
            pendingMouseDy += dy
            pendingMouseW = maxW
            pendingMouseH = maxH
            if (!mouseFlushScheduled) {
                mouseFlushScheduled = true
                true
            } else {
                false
            }
        }
        if (!shouldLaunch) return
        scope.launch {
            flushPendingMouseLocked(binder)
        }
    }

    fun sendMouseButton(button: Int, pressed: Boolean, label: String, record: Boolean = true) {
        if (record) {
            MacroRecorder.recordMouseButton(button, pressed, label)
        }
        val binder = remoteBinder
        if (binder != null) {
            scope.launch {
                // Flush any queued trackpad movement before clicking so click lands at exact cursor spot!
                flushPendingMouseLocked(binder)
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(VirtualGamepadProtocol.DESCRIPTOR)
                    data.writeInt(button)
                    data.writeInt(if (pressed) 1 else 0)
                    binder.transact(VirtualGamepadProtocol.TRANSACTION_MOUSE_BUTTON, data, reply, 0)
                    reply.readException()
                    _state.update {
                        it.copy(lastActionLog = "Mouse: $label ${if (pressed) "DOWN" else "UP"}")
                    }
                } catch (_: Throwable) {
                } finally {
                    data.recycle()
                    reply.recycle()
                }
            }
            return
        }
        if (pressed) {
            _state.update { it.copy(lastActionLog = "Preview Mouse: $label (Grant Shizuku)") }
        }
    }

    fun sendMouseScroll(vScroll: Float, record: Boolean = true) {
        if (record) {
            MacroRecorder.recordMouseScroll(vScroll)
        }
        val binder = remoteBinder ?: return
        scope.launch {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(VirtualGamepadProtocol.DESCRIPTOR)
                data.writeFloat(vScroll)
                binder.transact(VirtualGamepadProtocol.TRANSACTION_MOUSE_SCROLL, data, reply, 0)
                reply.readException()
                _state.update { it.copy(lastActionLog = "Mouse Scroll: ${if (vScroll > 0) "UP" else "DOWN"}") }
            } catch (_: Throwable) {
            } finally {
                data.recycle()
                reply.recycle()
            }
        }
    }

    // === UNIFIED DISPATCHER + TURBO (T), HOLD, AND AFK AUTO-SPAM ===

    private val automationLock = Any()
    private val latchedKeys = mutableSetOf<String>()
    private val turboJobs = mutableMapOf<String, kotlinx.coroutines.Job>()
    private var afkJob: kotlinx.coroutines.Job? = null

    fun isKeyLatched(actionType: com.example.model.ControlActionType, keyCode: Int): Boolean =
        synchronized(automationLock) { latchedKeys.contains("${actionType.name}:$keyCode") }

    private fun dispatchActionRaw(
        actionType: com.example.model.ControlActionType,
        keyCode: Int,
        pressed: Boolean,
        label: String
    ) {
        when (actionType) {
            com.example.model.ControlActionType.GAMEPAD_BUTTON -> setButtonPressed(keyCode, pressed, label)
            com.example.model.ControlActionType.KEYBOARD_KEY -> sendKeyboardKey(keyCode, pressed, label)
            com.example.model.ControlActionType.MOUSE_LEFT -> sendMouseButton(1, pressed, "LMB")
            com.example.model.ControlActionType.MOUSE_RIGHT -> sendMouseButton(2, pressed, "RMB")
            com.example.model.ControlActionType.MOUSE_MIDDLE -> sendMouseButton(3, pressed, "MMB")
            com.example.model.ControlActionType.MOUSE_SCROLL_UP -> if (pressed) sendMouseScroll(1f)
            com.example.model.ControlActionType.MOUSE_SCROLL_DOWN -> if (pressed) sendMouseScroll(-1f)
            else -> Unit
        }
    }

    fun dispatchMacroAction(
        actionType: com.example.model.ControlActionType,
        keyCode: Int,
        pressed: Boolean,
        label: String
    ) {
        when (actionType) {
            com.example.model.ControlActionType.GAMEPAD_BUTTON -> setButtonPressed(keyCode, pressed, label)
            com.example.model.ControlActionType.KEYBOARD_KEY -> sendKeyboardKey(keyCode, pressed, label)
            com.example.model.ControlActionType.MOUSE_LEFT -> sendMouseButton(1, pressed, "LMB", record = false)
            com.example.model.ControlActionType.MOUSE_RIGHT -> sendMouseButton(2, pressed, "RMB", record = false)
            com.example.model.ControlActionType.MOUSE_MIDDLE -> sendMouseButton(3, pressed, "MMB", record = false)
            com.example.model.ControlActionType.MOUSE_SCROLL_UP -> if (pressed) sendMouseScroll(1f, record = false)
            com.example.model.ControlActionType.MOUSE_SCROLL_DOWN -> if (pressed) sendMouseScroll(-1f, record = false)
            else -> Unit
        }
    }

    fun handleActionPress(
        actionType: com.example.model.ControlActionType,
        keyCode: Int,
        label: String
    ) {
        if (actionType == com.example.model.ControlActionType.NONE) return
        MacroRecorder.recordAction(actionType, keyCode, true, label)
        val settings = ControllerSettingsStore.settings.value
        val id = "${actionType.name}:$keyCode"

        // HOLD mode latches button DOWN until tapped again
        if (settings.holdArmed) {
            val nowLatched = synchronized(automationLock) {
                if (latchedKeys.contains(id)) {
                    latchedKeys.remove(id)
                    false
                } else {
                    latchedKeys.add(id)
                    true
                }
            }
            dispatchActionRaw(actionType, keyCode, nowLatched, label)
            _state.update {
                it.copy(lastActionLog = if (nowLatched) "HOLD ON: $label" else "HOLD OFF: $label")
            }
            return
        }

        // TURBO mode rapid-fires while button is held
        if (settings.turboArmed) {
            val interval = settings.turboIntervalMs.toLong().coerceAtLeast(30L)
            synchronized(automationLock) {
                turboJobs.remove(id)?.cancel()
                turboJobs[id] = scope.launch {
                    try {
                        while (true) {
                            dispatchActionRaw(actionType, keyCode, true, label)
                            kotlinx.coroutines.delay(28L)
                            dispatchActionRaw(actionType, keyCode, false, label)
                            kotlinx.coroutines.delay(interval)
                        }
                    } finally {
                        dispatchActionRaw(actionType, keyCode, false, label)
                    }
                }
            }
            return
        }

        dispatchActionRaw(actionType, keyCode, true, label)
    }

    fun handleActionRelease(
        actionType: com.example.model.ControlActionType,
        keyCode: Int,
        label: String
    ) {
        if (actionType == com.example.model.ControlActionType.NONE) return
        MacroRecorder.recordAction(actionType, keyCode, false, label)
        val id = "${actionType.name}:$keyCode"

        // If latched in HOLD mode, stay held!
        if (synchronized(automationLock) { latchedKeys.contains(id) }) {
            return
        }

        val job = synchronized(automationLock) { turboJobs.remove(id) }
        if (job != null) {
            job.cancel()
            return
        }

        dispatchActionRaw(actionType, keyCode, false, label)
    }

    fun toggleAfkLoop() {
        val current = ControllerSettingsStore.settings.value
        if (current.afkActive) {
            stopAfkLoop()
        } else {
            startAfkLoop()
        }
    }

    fun startAfkLoop() {
        stopAfkLoop()
        ControllerSettingsStore.setAfkActive(true)
        synchronized(automationLock) {
            afkJob = scope.launch {
                while (ControllerSettingsStore.settings.value.afkActive) {
                    val s = ControllerSettingsStore.settings.value
                    dispatchActionRaw(s.afkTargetActionType, s.afkTargetKeyCode, true, s.afkTargetLabel)
                    kotlinx.coroutines.delay(35L)
                    dispatchActionRaw(s.afkTargetActionType, s.afkTargetKeyCode, false, s.afkTargetLabel)
                    _state.update {
                        it.copy(lastActionLog = "AFK spam: ${s.afkTargetLabel} (${s.afkCooldownMs}ms)")
                    }
                    kotlinx.coroutines.delay(s.afkCooldownMs.toLong().coerceAtLeast(50L))
                }
            }
        }
    }

    fun stopAfkLoop() {
        ControllerSettingsStore.setAfkActive(false)
        synchronized(automationLock) {
            afkJob?.cancel()
            afkJob = null
        }
    }

    fun setTouchScreenOff(active: Boolean) {
        val binder = remoteBinder ?: return
        scope.launch {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(VirtualGamepadProtocol.DESCRIPTOR)
                data.writeInt(if (active) 0 else 1) // inTouchMode = !active
                binder.transact(VirtualGamepadProtocol.TRANSACTION_SET_TOUCH_MODE, data, reply, 0)
                reply.readException()
            } catch (t: Throwable) {
                Log.w(TAG, "setTouchScreenOff($active) failed: ${t.message}")
            } finally {
                reply.recycle()
                data.recycle()
            }
        }
    }

    fun goToAndroidHome(context: Context) {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(homeIntent)
        } catch (t: Throwable) {
            Log.w(TAG, "Home intent failed, falling back to KEYCODE_HOME: ${t.message}")
            injectKeyEvent(KeyEvent.KEYCODE_HOME, "Android Home")
        }
        _state.update { it.copy(lastActionLog = "Triple-tap: Android Home") }
    }

    fun stopAllAutomation() {
        stopAfkLoop()
        synchronized(automationLock) {
            turboJobs.values.forEach { it.cancel() }
            turboJobs.clear()
            latchedKeys.clear()
        }
        resetControllerState()
    }
}
