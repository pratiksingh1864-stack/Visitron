package com.example.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class KeyboardTypeResult(
    val typedDirectly: Boolean,
    val copiedToClipboard: Boolean,
    val text: String
)

/**
 * Coordinates cross-app typing between Visitron's AI/voice engine and [VisitronKeyboardService].
 */
object VisitronKeyboardBus {

    @Volatile
    private var activeService: VisitronKeyboardService? = null

    private val _isKeyboardConnected = MutableStateFlow(false)
    val isKeyboardConnected: StateFlow<Boolean> = _isKeyboardConnected.asStateFlow()

    private val _latestDraftForTyping = MutableStateFlow("")
    val latestDraftForTyping: StateFlow<String> = _latestDraftForTyping.asStateFlow()

    internal fun attachService(service: VisitronKeyboardService) {
        activeService = service
        _isKeyboardConnected.value = true
    }

    internal fun detachService(service: VisitronKeyboardService) {
        if (activeService === service) {
            activeService = null
            _isKeyboardConnected.value = false
        }
    }

    fun updateLatestDraft(text: String) {
        val clean = text.trim()
        if (clean.isNotBlank()) {
            _latestDraftForTyping.value = clean
        }
    }

    fun typeOrCopyText(context: Context, text: String): KeyboardTypeResult {
        val clean = text.trim()
        if (clean.isBlank()) {
            return KeyboardTypeResult(typedDirectly = false, copiedToClipboard = false, text = "")
        }
        _latestDraftForTyping.value = clean

        val service = activeService
        val typed = service?.commitTextIntoActiveApp(clean) == true
        if (typed) {
            return KeyboardTypeResult(typedDirectly = true, copiedToClipboard = false, text = clean)
        }

        val copied = try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Visitron Reply", clean))
            true
        } catch (_: Exception) {
            false
        }
        return KeyboardTypeResult(typedDirectly = false, copiedToClipboard = copied, text = clean)
    }

    fun isKeyboardEnabled(context: Context): Boolean {
        return try {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            val expectedPkg = context.packageName
            val expectedCls = VisitronKeyboardService::class.java.name
            imm.enabledInputMethodList.any { info ->
                info.packageName == expectedPkg &&
                    info.serviceName.equals(expectedCls, ignoreCase = true)
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isKeyboardSelected(context: Context): Boolean {
        return try {
            val expected = ComponentName(context, VisitronKeyboardService::class.java).flattenToShortString()
            val expectedFull = ComponentName(context, VisitronKeyboardService::class.java).flattenToString()
            val current = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD
            ).orEmpty()
            current.equals(expected, ignoreCase = true) || current.equals(expectedFull, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    fun openInputMethodSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun showInputMethodPicker(context: Context): Boolean {
        return try {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
            true
        } catch (_: Exception) {
            false
        }
    }
}
