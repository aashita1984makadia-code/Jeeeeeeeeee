package com.example.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import com.example.model.PendingClipboardRequest
import com.example.model.WirePacket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

object JeelInputBridge {
    private var accessibilityService: JeelInputAccessibilityService? = null
    private var imeService: JeelRemoteImeService? = null

    private val _accessibilityConnected = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = _accessibilityConnected.asStateFlow()

    private val _imeConnected = MutableStateFlow(false)
    val imeConnected: StateFlow<Boolean> = _imeConnected.asStateFlow()

    private val _lastInjectedEvent = MutableStateFlow("Idle — ready for input")
    val lastInjectedEvent: StateFlow<String> = _lastInjectedEvent.asStateFlow()

    private val _pendingClipboard = MutableStateFlow<PendingClipboardRequest?>(null)
    val pendingClipboard: StateFlow<PendingClipboardRequest?> = _pendingClipboard.asStateFlow()

    // Virtual cursor position normalized 0..1 on receiver screen
    private var cursorNormX: Float = 0.5f
    private var cursorNormY: Float = 0.5f

    fun attachAccessibility(service: JeelInputAccessibilityService?) {
        accessibilityService = service
        _accessibilityConnected.value = service != null
    }

    fun attachIme(service: JeelRemoteImeService?) {
        imeService = service
        _imeConnected.value = service != null
    }

    fun isAccessibilityEnabledInSystem(context: Context): Boolean {
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val colonSplitter = TextUtils.SimpleStringSplitter(':')
        colonSplitter.setString(enabledServices)
        val expected = "${context.packageName}/${JeelInputAccessibilityService::class.java.name}"
        while (colonSplitter.hasNext()) {
            if (colonSplitter.next().equals(expected, ignoreCase = true)) return true
        }
        return accessibilityService != null
    }

    fun isImeEnabledInSystem(context: Context): Boolean {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return false
        return imm.enabledInputMethodList.any { it.packageName == context.packageName }
    }

    fun approvePendingClipboard(context: Context) {
        val req = _pendingClipboard.value ?: return
        writeClipboardDirect(context, req.text)
        _pendingClipboard.value = null
        _lastInjectedEvent.value = "Clipboard accepted from ${req.fromDeviceName}"
    }

    fun dismissPendingClipboard() {
        _pendingClipboard.value = null
    }

    fun writeClipboardDirect(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("JEEL Wireless", text))
    }

    fun readClipboardDirect(context: Context): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        val item = cm.primaryClip?.getItemAt(0) ?: return ""
        return item.coerceToText(context)?.toString().orEmpty()
    }

    fun handleIncomingPacket(
        context: Context,
        fromDevice: String,
        packet: WirePacket,
        clipboardConsentRequired: Boolean
    ) {
        when (packet.type) {
            "TV_REMOTE" -> handleTvRemote(context, packet.tvAction)
            "KEY_EVENT" -> handleKeyEvent(packet.keyCode, packet.modifiers)
            "TEXT_INPUT" -> handleTextInput(packet.text)
            "SHORTCUT" -> handleShortcut(context, packet.modifiers, packet.keyCode)
            "MOUSE_MOVE" -> {
                cursorNormX = (cursorNormX + packet.dx / 1200f).coerceIn(0.02f, 0.98f)
                cursorNormY = (cursorNormY + packet.dy / 1800f).coerceIn(0.02f, 0.98f)
                _lastInjectedEvent.value = "Cursor (${(cursorNormX * 100).toInt()}%, ${(cursorNormY * 100).toInt()}%)"
            }
            "MOUSE_CLICK" -> {
                if (packet.button == "RIGHT") {
                    accessibilityService?.performGlobalBack()
                    _lastInjectedEvent.value = "Right-click -> Back"
                } else {
                    accessibilityService?.performTapAt(cursorNormX, cursorNormY)
                    _lastInjectedEvent.value = "Click at (${(cursorNormX * 100).toInt()}%, ${(cursorNormY * 100).toInt()}%)"
                }
            }
            "MOUSE_SCROLL" -> {
                accessibilityService?.performScrollAt(cursorNormX, cursorNormY, packet.scrollY)
                _lastInjectedEvent.value = "Scroll dy=${packet.scrollY.toInt()}"
            }
            "MOUSE_DRAG" -> {
                val endX = (cursorNormX + packet.dx / 1200f).coerceIn(0.02f, 0.98f)
                val endY = (cursorNormY + packet.dy / 1800f).coerceIn(0.02f, 0.98f)
                accessibilityService?.performDrag(cursorNormX, cursorNormY, endX, endY)
                cursorNormX = endX
                cursorNormY = endY
                _lastInjectedEvent.value = "Drag gesture injected"
            }
            "CLIPBOARD_SET" -> {
                if (packet.text.isNotBlank()) {
                    if (clipboardConsentRequired) {
                        _pendingClipboard.value = PendingClipboardRequest(
                            id = UUID.randomUUID().toString().take(8),
                            fromDeviceName = fromDevice,
                            text = packet.text
                        )
                        _lastInjectedEvent.value = "Clipboard consent requested by $fromDevice"
                    } else {
                        writeClipboardDirect(context, packet.text)
                        _lastInjectedEvent.value = "Clipboard updated (${packet.text.length} chars)"
                    }
                }
            }
        }
    }

    private fun handleTvRemote(context: Context, action: String) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        when (action.uppercase()) {
            "VOL_UP" -> audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "VOL_DOWN" -> audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "MUTE" -> audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
            "PLAY_PAUSE" -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "STOP" -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_STOP)
            "NEXT" -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_NEXT)
            "PREV" -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "REWIND" -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_REWIND)
            "FAST_FORWARD" -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
            "BACK" -> accessibilityService?.performGlobalBack()
            "HOME" -> accessibilityService?.performGlobalHome()
            "MENU" -> accessibilityService?.performGlobalRecents()
            "UP" -> if (imeService?.sendKeyCode("UP") != true) accessibilityService?.performDpad("UP")
            "DOWN" -> if (imeService?.sendKeyCode("DOWN") != true) accessibilityService?.performDpad("DOWN")
            "LEFT" -> if (imeService?.sendKeyCode("LEFT") != true) accessibilityService?.performDpad("LEFT")
            "RIGHT" -> if (imeService?.sendKeyCode("RIGHT") != true) accessibilityService?.performDpad("RIGHT")
            "OK" -> if (imeService?.sendKeyCode("ENTER") != true) accessibilityService?.performDpad("CENTER")
        }
        _lastInjectedEvent.value = "TV Remote: $action"
    }

    private fun dispatchMediaKey(audio: AudioManager?, keyCode: Int) {
        if (audio == null) return
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private fun handleKeyEvent(keyCode: String, modifiers: List<String>) {
        if (modifiers.isNotEmpty()) {
            // Handle common shortcut combos directly if IME is active
            if (imeService?.handleModifiedKey(modifiers, keyCode) == true) {
                _lastInjectedEvent.value = "Key ${modifiers.joinToString("+")}+$keyCode via IME"
                return
            }
        }
        val handledIme = imeService?.sendKeyCode(keyCode) == true
        if (!handledIme) {
            when (keyCode.uppercase()) {
                "ESC", "ESCAPE" -> accessibilityService?.performGlobalBack()
                "HOME" -> accessibilityService?.performGlobalHome()
                "UP", "DOWN", "LEFT", "RIGHT", "ENTER" -> accessibilityService?.performDpad(keyCode.uppercase())
                else -> if (keyCode.length == 1) accessibilityService?.appendTextToFocused(keyCode)
            }
        }
        _lastInjectedEvent.value = "Key: $keyCode"
    }

    private fun handleTextInput(text: String) {
        if (text.isEmpty()) return
        if (imeService?.commitText(text) == true) {
            _lastInjectedEvent.value = "Typed ${text.length} chars via IME"
        } else {
            accessibilityService?.appendTextToFocused(text)
            _lastInjectedEvent.value = "Injected ${text.length} chars via Accessibility"
        }
    }

    private fun handleShortcut(context: Context, modifiers: List<String>, keyCode: String) {
        val mods = modifiers.map { it.uppercase() }
        if (mods.contains("ALT") && keyCode.equals("TAB", true)) {
            accessibilityService?.performGlobalRecents()
        } else if (mods.contains("WIN") && keyCode.equals("D", true)) {
            accessibilityService?.performGlobalHome()
        } else {
            imeService?.handleModifiedKey(mods, keyCode)
        }
        _lastInjectedEvent.value = "Shortcut: ${(mods + keyCode).joinToString("+")}"
    }
}
