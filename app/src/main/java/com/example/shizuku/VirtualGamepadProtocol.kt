package com.example.shizuku

import android.view.KeyEvent
import com.example.model.ControllerType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Shared Binder protocol and Linux UHID packet builders for:
 *  - Virtual Hardware Gamepad (`/dev/uhid`, PID 0x5601..0x5603)
 *  - Virtual Hardware Keyboard (`/dev/uhid`, PID 0x5610, standard 8-byte boot keyboard report)
 *  - Virtual Hardware Mouse (`/dev/uhid`, PID 0x5611, standard 4-byte relative mouse + wheel report)
 */
object VirtualGamepadProtocol {
    const val DESCRIPTOR = "com.example.shizuku.IVirtualGamepadService"

    // Standard Shizuku UserService destroy transaction code
    const val TRANSACTION_DESTROY = 16777115

    const val TRANSACTION_CONNECT = 1
    const val TRANSACTION_DISCONNECT = 2
    const val TRANSACTION_SET_BUTTON = 3
    const val TRANSACTION_SET_AXIS = 4
    const val TRANSACTION_GET_MODE = 5
    const val TRANSACTION_RESET_STATE = 6
    const val TRANSACTION_SEND_KEY = 7
    const val TRANSACTION_MOUSE_MOVE = 8
    const val TRANSACTION_MOUSE_BUTTON = 9
    const val TRANSACTION_MOUSE_SCROLL = 10
    const val TRANSACTION_SET_TOUCH_MODE = 11

    // Backend modes returned by ControllerUserService
    const val MODE_DISCONNECTED = 0
    const val MODE_UHID_HARDWARE = 1
    const val MODE_INPUT_MANAGER = 2
    const val MODE_UNAVAILABLE = 3

    // Linux <linux/uhid.h> constants
    const val UHID_DESTROY = 1
    const val UHID_CREATE2 = 11
    const val UHID_INPUT2 = 12

    const val BUS_BLUETOOTH = 0x0005
    const val BUS_USB = 0x0003
    const val UHID_EVENT_SIZE = 4380 // 4 (type) + 4376 (largest union member: uhid_create2_req)
    const val REPORT_SIZE = 9
    const val KEYBOARD_REPORT_SIZE = 8
    const val MOUSE_REPORT_SIZE = 4

    const val VENDOR_ID = 0x1209
    const val PRODUCT_ID_KEYBOARD = 0x5610
    const val PRODUCT_ID_MOUSE = 0x5611
    const val DEVICE_NAME_KEYBOARD = "VirtController Keyboard"
    const val DEVICE_NAME_MOUSE = "VirtController Mouse"

    // Standard USB/Bluetooth HID Gamepad descriptor:
    //  Bytes 0..1: 15 buttons (BTN_SOUTH..BTN_THUMBR -> Android KEYCODE_BUTTON_A..THUMBR) + 1 pad bit
    //  Byte  2:    8-way Hat Switch (D-Pad, null state = 8) + 4 pad bits
    //  Bytes 3..6: X, Y (Left Stick), Z, Rz (Right Stick), unsigned 0..255 (center 128)
    //  Bytes 7..8: Brake (LT/L2), Accelerator (RT/R2), unsigned 0..255 (idle 0)
    val HID_REPORT_DESCRIPTOR: ByteArray = intArrayOf(
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x05,       // Usage (Game Pad)
        0xA1, 0x01,       // Collection (Application)

        // 15 Buttons
        0x05, 0x09,       //   Usage Page (Button)
        0x19, 0x01,       //   Usage Minimum (1)
        0x29, 0x0F,       //   Usage Maximum (15)
        0x15, 0x00,       //   Logical Minimum (0)
        0x25, 0x01,       //   Logical Maximum (1)
        0x75, 0x01,       //   Report Size (1)
        0x95, 0x0F,       //   Report Count (15)
        0x81, 0x02,       //   Input (Data,Var,Abs)
        // 1 bit padding
        0x75, 0x01,       //   Report Size (1)
        0x95, 0x01,       //   Report Count (1)
        0x81, 0x03,       //   Input (Const,Var,Abs)

        // Hat Switch (D-Pad)
        0x05, 0x01,       //   Usage Page (Generic Desktop)
        0x09, 0x39,       //   Usage (Hat switch)
        0x15, 0x00,       //   Logical Minimum (0)
        0x25, 0x07,       //   Logical Maximum (7)
        0x35, 0x00,       //   Physical Minimum (0)
        0x46, 0x3B, 0x01, //   Physical Maximum (315)
        0x65, 0x14,       //   Unit (Eng Rot: Angular Pos)
        0x75, 0x04,       //   Report Size (4)
        0x95, 0x01,       //   Report Count (1)
        0x81, 0x42,       //   Input (Data,Var,Abs,Null State)
        // 4 bits padding
        0x65, 0x00,       //   Unit (None)
        0x75, 0x04,       //   Report Size (4)
        0x95, 0x01,       //   Report Count (1)
        0x81, 0x03,       //   Input (Const,Var,Abs)

        // 4 Analog Axes: X, Y, Z, Rz
        0x05, 0x01,       //   Usage Page (Generic Desktop)
        0x09, 0x30,       //   Usage (X)
        0x09, 0x31,       //   Usage (Y)
        0x09, 0x32,       //   Usage (Z)
        0x09, 0x35,       //   Usage (Rz)
        0x15, 0x00,       //   Logical Minimum (0)
        0x26, 0xFF, 0x00, //   Logical Maximum (255)
        0x75, 0x08,       //   Report Size (8)
        0x95, 0x04,       //   Report Count (4)
        0x81, 0x02,       //   Input (Data,Var,Abs)

        // 2 Analog Triggers: Brake (L2/LT), Accelerator (R2/RT)
        0x05, 0x02,       //   Usage Page (Simulation Controls)
        0x09, 0xC5,       //   Usage (Brake)
        0x09, 0xC4,       //   Usage (Accelerator)
        0x15, 0x00,       //   Logical Minimum (0)
        0x26, 0xFF, 0x00, //   Logical Maximum (255)
        0x75, 0x08,       //   Report Size (8)
        0x95, 0x02,       //   Report Count (2)
        0x81, 0x02,       //   Input (Data,Var,Abs)

        0xC0              // End Collection
    ).map { it.toByte() }.toByteArray()

    // Standard USB/Bluetooth HID Boot Keyboard descriptor (8-byte report):
    //  Byte 0:   Modifier bitmap (LCtrl, LShift, LAlt, LMeta, RCtrl, RShift, RAlt, RMeta)
    //  Byte 1:   Reserved (0x00)
    //  Bytes 2..7: Up to 6 simultaneous pressed HID key usage IDs (6KRO for gaming!)
    val HID_KEYBOARD_DESCRIPTOR: ByteArray = intArrayOf(
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x06,       // Usage (Keyboard)
        0xA1, 0x01,       // Collection (Application)

        // 8 Modifier bits
        0x05, 0x07,       //   Usage Page (Key Codes)
        0x19, 0xE0,       //   Usage Minimum (224 = Left Control)
        0x29, 0xE7,       //   Usage Maximum (231 = Right GUI)
        0x15, 0x00,       //   Logical Minimum (0)
        0x25, 0x01,       //   Logical Maximum (1)
        0x75, 0x01,       //   Report Size (1)
        0x95, 0x08,       //   Report Count (8)
        0x81, 0x02,       //   Input (Data, Variable, Absolute)

        // 1 Reserved byte
        0x95, 0x01,       //   Report Count (1)
        0x75, 0x08,       //   Report Size (8)
        0x81, 0x01,       //   Input (Constant)

        // 6 Key rollover array
        0x95, 0x06,       //   Report Count (6)
        0x75, 0x08,       //   Report Size (8)
        0x15, 0x00,       //   Logical Minimum (0)
        0x26, 0xFF, 0x00, //   Logical Maximum (255)
        0x05, 0x07,       //   Usage Page (Key Codes)
        0x19, 0x00,       //   Usage Minimum (0)
        0x29, 0xE7,       //   Usage Maximum (231)
        0x81, 0x00,       //   Input (Data, Array)

        0xC0              // End Collection
    ).map { it.toByte() }.toByteArray()

    // Standard USB/Bluetooth HID Relative Mouse descriptor (4-byte report):
    //  Byte 0: 3 button bits (Left, Right, Middle) + 5 pad bits
    //  Byte 1: X relative (-127..127)
    //  Byte 2: Y relative (-127..127)
    //  Byte 3: Vertical Wheel relative (-127..127)
    val HID_MOUSE_DESCRIPTOR: ByteArray = intArrayOf(
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x02,       // Usage (Mouse)
        0xA1, 0x01,       // Collection (Application)
        0x09, 0x01,       //   Usage (Pointer)
        0xA1, 0x00,       //   Collection (Physical)

        // 3 Mouse Buttons
        0x05, 0x09,       //     Usage Page (Button)
        0x19, 0x01,       //     Usage Minimum (Button 1 = Left)
        0x29, 0x03,       //     Usage Maximum (Button 3 = Middle)
        0x15, 0x00,       //     Logical Minimum (0)
        0x25, 0x01,       //     Logical Maximum (1)
        0x95, 0x03,       //     Report Count (3)
        0x75, 0x01,       //     Report Size (1)
        0x81, 0x02,       //     Input (Data, Variable, Absolute)
        // 5 padding bits
        0x95, 0x01,       //     Report Count (1)
        0x75, 0x05,       //     Report Size (5)
        0x81, 0x01,       //     Input (Constant)

        // Relative X, Y, Wheel
        0x05, 0x01,       //     Usage Page (Generic Desktop)
        0x09, 0x30,       //     Usage (X)
        0x09, 0x31,       //     Usage (Y)
        0x09, 0x38,       //     Usage (Wheel)
        0x15, 0x81,       //     Logical Minimum (-127)
        0x25, 0x7F,       //     Logical Maximum (127)
        0x75, 0x08,       //     Report Size (8)
        0x95, 0x03,       //     Report Count (3)
        0x81, 0x06,       //     Input (Data, Variable, Relative)

        0xC0,             //   End Collection (Physical)
        0xC0              // End Collection (Application)
    ).map { it.toByte() }.toByteArray()

    /**
     * Maps Android KEYCODE_BUTTON_* to HID button bit index (0..14) matching Generic.kl.
     */
    fun keyCodeToButtonBit(keyCode: Int): Int = when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_A -> 0       // BTN_SOUTH (304)
        KeyEvent.KEYCODE_BUTTON_B -> 1       // BTN_EAST (305)
        KeyEvent.KEYCODE_BUTTON_C -> 2       // BTN_C (306)
        KeyEvent.KEYCODE_BUTTON_X -> 3       // BTN_NORTH (307)
        KeyEvent.KEYCODE_BUTTON_Y -> 4       // BTN_WEST (308)
        KeyEvent.KEYCODE_BUTTON_Z -> 5       // BTN_Z (309)
        KeyEvent.KEYCODE_BUTTON_L1 -> 6      // BTN_TL (310)
        KeyEvent.KEYCODE_BUTTON_R1 -> 7      // BTN_TR (311)
        KeyEvent.KEYCODE_BUTTON_L2 -> 8      // BTN_TL2 (312)
        KeyEvent.KEYCODE_BUTTON_R2 -> 9      // BTN_TR2 (313)
        KeyEvent.KEYCODE_BUTTON_SELECT -> 10 // BTN_SELECT (314)
        KeyEvent.KEYCODE_BUTTON_START -> 11  // BTN_START (315)
        KeyEvent.KEYCODE_BUTTON_MODE -> 12   // BTN_MODE (316)
        KeyEvent.KEYCODE_BUTTON_THUMBL -> 13 // BTN_THUMBL (317)
        KeyEvent.KEYCODE_BUTTON_THUMBR -> 14 // BTN_THUMBR (318)
        else -> -1
    }

    /**
     * Maps Android modifier KeyEvent codes to USB HID boot keyboard modifier bitmask (byte 0).
     */
    fun keyCodeToModifierBit(keyCode: Int): Int = when (keyCode) {
        KeyEvent.KEYCODE_CTRL_LEFT -> 0x01
        KeyEvent.KEYCODE_SHIFT_LEFT -> 0x02
        KeyEvent.KEYCODE_ALT_LEFT -> 0x04
        KeyEvent.KEYCODE_META_LEFT -> 0x08
        KeyEvent.KEYCODE_CTRL_RIGHT -> 0x10
        KeyEvent.KEYCODE_SHIFT_RIGHT -> 0x20
        KeyEvent.KEYCODE_ALT_RIGHT -> 0x40
        KeyEvent.KEYCODE_META_RIGHT -> 0x80
        else -> 0
    }

    /**
     * Maps Android KeyEvent codes to USB HID Usage IDs (Usage Page 0x07).
     */
    fun keyCodeToHidUsage(keyCode: Int): Int = when (keyCode) {
        in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> 0x04 + (keyCode - KeyEvent.KEYCODE_A)
        KeyEvent.KEYCODE_1 -> 0x1E
        KeyEvent.KEYCODE_2 -> 0x1F
        KeyEvent.KEYCODE_3 -> 0x20
        KeyEvent.KEYCODE_4 -> 0x21
        KeyEvent.KEYCODE_5 -> 0x22
        KeyEvent.KEYCODE_6 -> 0x23
        KeyEvent.KEYCODE_7 -> 0x24
        KeyEvent.KEYCODE_8 -> 0x25
        KeyEvent.KEYCODE_9 -> 0x26
        KeyEvent.KEYCODE_0 -> 0x27
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> 0x28
        KeyEvent.KEYCODE_ESCAPE -> 0x29
        KeyEvent.KEYCODE_DEL -> 0x2A
        KeyEvent.KEYCODE_TAB -> 0x2B
        KeyEvent.KEYCODE_SPACE -> 0x2C
        KeyEvent.KEYCODE_MINUS -> 0x2D
        KeyEvent.KEYCODE_EQUALS -> 0x2E
        KeyEvent.KEYCODE_LEFT_BRACKET -> 0x2F
        KeyEvent.KEYCODE_RIGHT_BRACKET -> 0x30
        KeyEvent.KEYCODE_BACKSLASH -> 0x31
        KeyEvent.KEYCODE_SEMICOLON -> 0x33
        KeyEvent.KEYCODE_APOSTROPHE -> 0x34
        KeyEvent.KEYCODE_GRAVE -> 0x35
        KeyEvent.KEYCODE_COMMA -> 0x36
        KeyEvent.KEYCODE_PERIOD -> 0x37
        KeyEvent.KEYCODE_SLASH -> 0x38
        KeyEvent.KEYCODE_CAPS_LOCK -> 0x39
        in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 -> 0x3A + (keyCode - KeyEvent.KEYCODE_F1)
        KeyEvent.KEYCODE_SYSRQ -> 0x46
        KeyEvent.KEYCODE_SCROLL_LOCK -> 0x47
        KeyEvent.KEYCODE_BREAK -> 0x48
        KeyEvent.KEYCODE_INSERT -> 0x49
        KeyEvent.KEYCODE_MOVE_HOME -> 0x4A
        KeyEvent.KEYCODE_PAGE_UP -> 0x4B
        KeyEvent.KEYCODE_FORWARD_DEL -> 0x4C
        KeyEvent.KEYCODE_MOVE_END -> 0x4D
        KeyEvent.KEYCODE_PAGE_DOWN -> 0x4E
        KeyEvent.KEYCODE_DPAD_RIGHT -> 0x4F
        KeyEvent.KEYCODE_DPAD_LEFT -> 0x50
        KeyEvent.KEYCODE_DPAD_DOWN -> 0x51
        KeyEvent.KEYCODE_DPAD_UP -> 0x52
        else -> 0
    }

    /**
     * Encodes D-Pad directional booleans into an 8-way HID Hat Switch value (0..7, 8 = neutral).
     */
    fun encodeHatSwitch(up: Boolean, down: Boolean, left: Boolean, right: Boolean): Int {
        val u = up && !down
        val d = down && !up
        val l = left && !right
        val r = right && !left
        return when {
            u && r -> 1
            d && r -> 3
            d && l -> 5
            u && l -> 7
            u -> 0
            r -> 2
            d -> 4
            l -> 6
            else -> 8
        }
    }

    /**
     * Converts normalized stick axis (-1f..1f) into unsigned 8-bit HID value (0..255, center 128).
     */
    fun axisToByte(value: Float): Byte {
        val v = (((value.coerceIn(-1f, 1f) + 1f) * 0.5f) * 255f).toInt().coerceIn(0, 255)
        return v.toByte()
    }

    /**
     * Converts normalized trigger (0f..1f) into unsigned 8-bit HID value (0..255).
     */
    fun triggerToByte(value: Float): Byte {
        return (value.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255).toByte()
    }

    fun deviceNameForType(typeOrdinal: Int): String = when (typeOrdinal) {
        ControllerType.PLAYSTATION.ordinal -> "VirtController DualSense"
        ControllerType.SWITCH.ordinal -> "VirtController Switch Pro"
        ControllerType.PC.ordinal -> "VirtController PC Keyboard & Mouse"
        ControllerType.KEYBOARD_MOUSE.ordinal -> "VirtController Keyboard & Mouse"
        ControllerType.ROKU_REMOTE.ordinal -> "VirtController Roku Remote"
        ControllerType.RETRO_PHONE.ordinal -> "VirtController Retro Phone"
        else -> "VirtController Xbox"
    }

    fun productIdForType(typeOrdinal: Int): Int = when (typeOrdinal) {
        ControllerType.PLAYSTATION.ordinal -> 0x5602
        ControllerType.SWITCH.ordinal -> 0x5603
        ControllerType.ROKU_REMOTE.ordinal -> 0x5604
        ControllerType.RETRO_PHONE.ordinal -> 0x5605
        else -> 0x5601
    }

    fun isKeyboardMouseType(typeOrdinal: Int): Boolean =
        typeOrdinal == ControllerType.PC.ordinal ||
        typeOrdinal == ControllerType.KEYBOARD_MOUSE.ordinal ||
        typeOrdinal == ControllerType.ROKU_REMOTE.ordinal ||
        typeOrdinal == ControllerType.RETRO_PHONE.ordinal

    /**
     * Builds exact binary `struct uhid_event` for UHID_CREATE2 (type 11) with any HID descriptor.
     */
    fun buildCreate2Event(
        name: String,
        vendorId: Int,
        productId: Int,
        descriptor: ByteArray = HID_REPORT_DESCRIPTOR,
        phys: String = "virtcontroller/0",
        uniq: String = "vc:00:00:00:56:01",
        bus: Int = BUS_BLUETOOTH
    ): ByteArray {
        val buf = ByteBuffer.allocate(UHID_EVENT_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(UHID_CREATE2) // offset 0

        // name[128] at offset 4
        val nameBytes = name.toByteArray(StandardCharsets.UTF_8)
        buf.position(4)
        buf.put(nameBytes, 0, nameBytes.size.coerceAtMost(127))

        // phys[64] at offset 132
        val physBytes = phys.toByteArray(StandardCharsets.UTF_8)
        buf.position(132)
        buf.put(physBytes, 0, physBytes.size.coerceAtMost(63))

        // uniq[64] at offset 196
        val uniqBytes = uniq.toByteArray(StandardCharsets.UTF_8)
        buf.position(196)
        buf.put(uniqBytes, 0, uniqBytes.size.coerceAtMost(63))

        // rd_size (uint16) at offset 260
        buf.position(260)
        buf.putShort(descriptor.size.toShort())

        // bus (uint16) at offset 262
        buf.putShort(bus.toShort())

        // vendor (uint32) at offset 264
        buf.putInt(vendorId)

        // product (uint32) at offset 268
        buf.putInt(productId)

        // version (uint32) at offset 272
        buf.putInt(0x0100)

        // country (uint32) at offset 276
        buf.putInt(0)

        // rd_data[4096] at offset 280
        buf.put(descriptor)

        return buf.array()
    }

    /**
     * Builds exact binary `struct uhid_event` for UHID_INPUT2 (type 12).
     */
    fun buildInput2Event(report: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(4 + 2 + report.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(UHID_INPUT2)
        buf.putShort(report.size.toShort())
        buf.put(report)
        return buf.array()
    }

    /**
     * Builds exact binary `struct uhid_event` for UHID_DESTROY (type 1).
     */
    fun buildDestroyEvent(): ByteArray {
        val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(UHID_DESTROY)
        return buf.array()
    }
}
