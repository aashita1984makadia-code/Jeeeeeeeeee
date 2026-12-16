package com.example.service

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

class JeelRemoteImeService : InputMethodService() {

    override fun onCreate() {
        super.onCreate()
        JeelInputBridge.attachIme(this)
    }

    override fun onDestroy() {
        JeelInputBridge.attachIme(null)
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val banner = TextView(this).apply {
            text = "JEEL Remote Keyboard Active — Controlled via Wireless Controller"
            setPadding(32, 24, 32, 24)
            textSize = 13f
            setTextColor(0xFF00E5FF.toInt())
        }
        return LinearLayout(this).apply {
            setBackgroundColor(0xFF0E1525.toInt())
            addView(banner)
        }
    }

    fun commitText(text: String): Boolean {
        val ic = currentInputConnection ?: return false
        return ic.commitText(text, 1)
    }

    fun sendKeyCode(keyCode: String): Boolean {
        val ic = currentInputConnection ?: return false
        return when (keyCode.uppercase()) {
            "BACKSPACE" -> ic.deleteSurroundingText(1, 0)
            "DELETE" -> ic.deleteSurroundingText(0, 1)
            "ENTER", "RETURN" -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                true
            }
            "TAB" -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_TAB))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_TAB))
                true
            }
            "SPACE" -> ic.commitText(" ", 1)
            "UP" -> sendAndroidKey(KeyEvent.KEYCODE_DPAD_UP)
            "DOWN" -> sendAndroidKey(KeyEvent.KEYCODE_DPAD_DOWN)
            "LEFT" -> sendAndroidKey(KeyEvent.KEYCODE_DPAD_LEFT)
            "RIGHT" -> sendAndroidKey(KeyEvent.KEYCODE_DPAD_RIGHT)
            "HOME" -> sendAndroidKey(KeyEvent.KEYCODE_MOVE_HOME)
            "END" -> sendAndroidKey(KeyEvent.KEYCODE_MOVE_END)
            "PGUP" -> sendAndroidKey(KeyEvent.KEYCODE_PAGE_UP)
            "PGDN" -> sendAndroidKey(KeyEvent.KEYCODE_PAGE_DOWN)
            else -> {
                if (keyCode.length == 1) ic.commitText(keyCode, 1)
                else false
            }
        }
    }

    fun handleModifiedKey(modifiers: List<String>, keyCode: String): Boolean {
        val ic = currentInputConnection ?: return false
        val mods = modifiers.map { it.uppercase() }
        if (mods.contains("CTRL")) {
            return when (keyCode.uppercase()) {
                "A" -> ic.performContextMenuAction(android.R.id.selectAll)
                "C" -> ic.performContextMenuAction(android.R.id.copy)
                "X" -> ic.performContextMenuAction(android.R.id.cut)
                "V" -> ic.performContextMenuAction(android.R.id.paste)
                else -> false
            }
        }
        return false
    }

    private fun sendAndroidKey(androidKeyCode: Int): Boolean {
        val ic = currentInputConnection ?: return false
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, androidKeyCode))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, androidKeyCode))
        return true
    }
}
