package com.example.service

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.local.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Custom Visitron AI Keyboard (InputMethodService).
 * Gives Visitron explicit, user-enabled keyboard access to type voice dictation,
 * latest AI replies, and personal-style snippets directly inside any app (WhatsApp,
 * Instagram, Gmail, Messages, etc.), with 1-tap switching back to the default keyboard.
 */
class VisitronKeyboardService : InputMethodService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var isShifted = false
    private var isSymbolMode = false

    private var statusBannerView: TextView? = null
    private var micButton: Button? = null
    private var pasteDraftButton: Button? = null
    private var autoReplyButton: Button? = null
    private var keyboardRowsContainer: LinearLayout? = null
    private var quickReplyRow: LinearLayout? = null

    private var autoReplyEnabled: Boolean = false
    private var lastDisplayedAutoReplyTimestamp: Long = 0L

    private var cachedQuickSnippets: List<String> = listOf(
        "Haanji, abhi check karta hoon 👍",
        "Thoda busy hoon, thodi der me call karta hoon",
        "Bilkul done hai Boss!",
        "Bas 5 minute me pahunch raha hoon"
    )

    override fun onCreate() {
        super.onCreate()
        VisitronKeyboardBus.attachService(this)
        observeStyleAndAutoReply()
    }

    override fun onDestroy() {
        VisitronKeyboardBus.detachService(this)
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        VisitronKeyboardBus.attachService(this)
        refreshAssistantBar()
        loadStyleSnippets()
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1020"))
            setPadding(dp(6), dp(8), dp(6), dp(10))
        }

        // 1. Top Visitron AI Control Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding(dp(4), 0, dp(4), dp(6))
        }

        val micBtn = makeActionPill("🎙 Voice", "#12304A", "#38E8FF") {
            toggleVoiceDictation()
        }
        micButton = micBtn

        val draftBtn = makeActionPill("✨ Draft", "#221942", "#C084FC") {
            typeLatestDraft()
        }
        pasteDraftButton = draftBtn

        val autoBtn = makeActionPill("⚡ Auto OFF", "#1A2234", "#94A3B8") {
            toggleAutoReplyFromKeyboard()
        }
        autoReplyButton = autoBtn

        val openAppBtn = makeActionPill("Visitron", "#19283D", "#E2E8F0") {
            openVisitronApp()
        }

        val switchBtn = makeActionPill("🌐", "#1A2234", "#94A3B8") {
            switchKeyboard()
        }

        topBar.addView(micBtn, pillParams(0.95f))
        topBar.addView(draftBtn, pillParams(0.9f))
        topBar.addView(autoBtn, pillParams(1.25f))
        topBar.addView(openAppBtn, pillParams(0.85f))
        topBar.addView(switchBtn, pillParams(0.55f))
        root.addView(topBar)

        // 2. Status line (shows dictation or typing feedback)
        val status = TextView(this).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(8), dp(6))
            text = "Visitron AI Keyboard ready • Tap Voice Type or pick a style reply"
        }
        statusBannerView = status
        root.addView(status)

        // 3. Scrollable Personal Style Quick-Replies Strip
        val snippetScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        val snippetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        quickReplyRow = snippetRow
        snippetScroll.addView(snippetRow)
        root.addView(snippetScroll)
        rebuildSnippetChips()

        // 4. Compact QWERTY / Symbols Keyboard Grid
        val rowsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        keyboardRowsContainer = rowsContainer
        root.addView(rowsContainer)
        rebuildKeyboardKeys()

        refreshAssistantBar()
        return root
    }

    fun commitTextIntoActiveApp(text: String): Boolean {
        val ic = currentInputConnection ?: return false
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val prefix = needsLeadingSpace(ic)
        ic.commitText(if (prefix) " $clean" else clean, 1)
        updateStatus("Typed: \"$clean\"")
        return true
    }

    private fun needsLeadingSpace(ic: android.view.inputmethod.InputConnection): Boolean {
        val before = ic.getTextBeforeCursor(1, 0)
        return !before.isNullOrEmpty() && !before.last().isWhitespace()
    }

    private fun typeLatestDraft() {
        val draft = VisitronKeyboardBus.latestDraftForTyping.value
        if (draft.isBlank()) {
            updateStatus("No Visitron reply drafted yet — tap Visitron or use Voice Type.")
            return
        }
        if (!commitTextIntoActiveApp(draft)) {
            updateStatus("Tap inside a text box first so Visitron can type.")
        }
    }

    private fun toggleVoiceDictation() {
        if (isListening) {
            stopVoiceDictation()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            updateStatus("Microphone permission needed — grant it inside Visitron.")
            openVisitronApp()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateStatus("Speech recognition unavailable on this device.")
            return
        }

        try {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    micButton?.text = "⏹ Listening..."
                    updateStatus("Boliye Boss — jo bolenge seedha type hoga...")
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    stopVoiceDictation()
                    updateStatus("Voice capture ended — tap Voice Type to dictate again.")
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        updateStatus("Hearing: $partial")
                    }
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                        .trim()
                    stopVoiceDictation()
                    if (spoken.isNotBlank()) {
                        commitTextIntoActiveApp(spoken)
                    } else {
                        updateStatus("Could not hear clearly — try Voice Type again.")
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            recognizer.startListening(intent)
        } catch (_: Exception) {
            stopVoiceDictation()
            updateStatus("Could not start voice dictation.")
        }
    }

    private fun stopVoiceDictation() {
        isListening = false
        micButton?.text = "🎙 Voice"
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    private fun toggleAutoReplyFromKeyboard() {
        val nextEnabled = !autoReplyEnabled
        autoReplyEnabled = nextEnabled
        updateAutoReplyButtonUi()
        serviceScope.launch {
            try {
                SettingsDataStore(applicationContext).setAutoReplyEnabled(nextEnabled)
            } catch (_: Exception) {
            }
        }
        if (nextEnabled) {
            val notifOk = VisitronNotificationListenerService.isNotificationAccessEnabled(this)
            if (notifOk) {
                updateStatus("⚡ Auto Reply ON — WhatsApp, IG, SMS & Gmail par aane wali chats ka reply khud jayega!")
            } else {
                updateStatus("⚡ Auto Reply ON — ab Notification Access allow karein taaki chats padhkar reply ho")
                VisitronNotificationListenerService.openNotificationAccessSettings(this)
            }
        } else {
            updateStatus("Auto Reply OFF — ab sirf aapke bolne ya ✨ Draft se reply jayega")
        }
    }

    private fun openVisitronApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun switchKeyboard() {
        try {
            val switched = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                switchToPreviousInputMethod()
            } else {
                false
            }
            if (!switched) {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        } catch (_: Exception) {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
    }

    private fun observeStyleAndAutoReply() {
        serviceScope.launch {
            try {
                SettingsDataStore(applicationContext).personalStyleFlow.collect { profile ->
                    autoReplyEnabled = profile.autoReplyEnabled
                    updateAutoReplyButtonUi()

                    val snippets = (profile.sampleMessages + listOf(
                        "Haanji, abhi dekhta hoon 👍",
                        "Thodi der me reply karta hoon",
                        "Bilkul done!"
                    )).map { it.trim() }.filter { it.isNotBlank() }.distinct().take(6)
                    if (snippets.isNotEmpty() && snippets != cachedQuickSnippets) {
                        cachedQuickSnippets = snippets
                        rebuildSnippetChips()
                    }
                }
            } catch (_: Exception) {
            }
        }
        serviceScope.launch {
            try {
                NotificationInboxBus.lastAutoReply.collect { record ->
                    if (record != null && record.timestamp > lastDisplayedAutoReplyTimestamp) {
                        lastDisplayedAutoReplyTimestamp = record.timestamp
                        updateStatus("⚡ Auto-replied to ${record.senderName} (${record.channel.shortLabel}): \"${record.sentReply}\"")
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun loadStyleSnippets() {
        serviceScope.launch {
            try {
                val store = SettingsDataStore(applicationContext)
                val profile = store.personalStyleFlow.first()
                autoReplyEnabled = profile.autoReplyEnabled
                updateAutoReplyButtonUi()
                val snippets = (profile.sampleMessages + listOf(
                    "Haanji, abhi dekhta hoon 👍",
                    "Thodi der me reply karta hoon",
                    "Bilkul done!"
                )).map { it.trim() }.filter { it.isNotBlank() }.distinct().take(6)
                if (snippets.isNotEmpty()) {
                    cachedQuickSnippets = snippets
                    rebuildSnippetChips()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun rebuildSnippetChips() {
        val container = quickReplyRow ?: return
        container.removeAllViews()
        cachedQuickSnippets.forEach { snippet ->
            val chip = Button(this).apply {
                isAllCaps = false
                text = if (snippet.length > 26) snippet.take(25) + "…" else snippet
                setTextColor(Color.parseColor("#E2E8F0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(12), dp(4), dp(12), dp(4))
                minimumHeight = 0
                minHeight = dp(32)
                background = roundedDrawable("#182238", "#3B82F6", 18f)
                setOnClickListener {
                    commitTextIntoActiveApp(snippet)
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(32)
            ).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
            container.addView(chip, lp)
        }
    }

    private fun rebuildKeyboardKeys() {
        val container = keyboardRowsContainer ?: return
        container.removeAllViews()

        val rows: List<List<String>> = if (isSymbolMode) {
            listOf(
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                listOf("@", "#", "₹", "_", "&", "-", "+", "(", ")", "/"),
                listOf("ABC", "*", "\"", "'", ":", ";", "!", "?", "⌫"),
                listOf("😊", ",", "SPACE", ".", "↵")
            )
        } else {
            val row1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
            val row2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
            val row3 = listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫")
            val row4 = listOf("?123", ",", "SPACE", ".", "↵")
            listOf(row1, row2, row3, row4).map { r ->
                r.map { key ->
                    if (isShifted && key.length == 1 && key[0].isLetter()) key.uppercase() else key
                }
            }
        }

        rows.forEachIndexed { rowIdx, keys ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, dp(3), 0, dp(3))
                }
            }
            if (rowIdx == 1 && !isSymbolMode) {
                rowLayout.setPadding(dp(14), 0, dp(14), 0)
            }

            keys.forEach { keyLabel ->
                val isSpecial = keyLabel in setOf("⇧", "⌫", "?123", "ABC", "↵")
                val weight = when (keyLabel) {
                    "SPACE" -> 4.2f
                    "⇧", "⌫", "?123", "ABC", "↵" -> 1.45f
                    else -> 1f
                }
                val bg = when {
                    keyLabel == "↵" -> "#1E40AF"
                    keyLabel == "⇧" && isShifted -> "#0E7490"
                    isSpecial -> "#1E293B"
                    else -> "#151D2E"
                }
                val display = when (keyLabel) {
                    "SPACE" -> "VISITRON SPACE"
                    else -> keyLabel
                }
                val btn = Button(this).apply {
                    isAllCaps = false
                    text = display
                    setTextColor(Color.parseColor("#F8FAFC"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (keyLabel == "SPACE") 11.5f else 15f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, 0, 0, 0)
                    minimumWidth = 0
                    minWidth = 0
                    background = roundedDrawable(bg, "#334155", 10f)
                    setOnClickListener { handleKeyPress(keyLabel) }
                }
                val lp = LinearLayout.LayoutParams(0, dp(42), weight).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
                rowLayout.addView(btn, lp)
            }
            container.addView(rowLayout)
        }
    }

    private fun handleKeyPress(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            "⇧" -> {
                isShifted = !isShifted
                rebuildKeyboardKeys()
            }
            "?123" -> {
                isSymbolMode = true
                rebuildKeyboardKeys()
            }
            "ABC" -> {
                isSymbolMode = false
                rebuildKeyboardKeys()
            }
            "⌫" -> {
                ic.deleteSurroundingText(1, 0)
            }
            "SPACE" -> {
                ic.commitText(" ", 1)
            }
            "↵" -> {
                val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
                    ?: EditorInfo.IME_ACTION_NONE
                if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                    ic.performEditorAction(action)
                } else {
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                }
            }
            else -> {
                ic.commitText(key, 1)
                if (isShifted) {
                    isShifted = false
                    rebuildKeyboardKeys()
                }
            }
        }
    }

    private fun refreshAssistantBar() {
        updateAutoReplyButtonUi()
        val draft = VisitronKeyboardBus.latestDraftForTyping.value
        pasteDraftButton?.alpha = if (draft.isBlank()) 0.65f else 1f
        if (autoReplyEnabled) {
            val notifOk = VisitronNotificationListenerService.isNotificationAccessEnabled(this)
            updateStatus(
                if (notifOk) {
                    "⚡ Auto Reply ON — incoming chats will get personal-style replies automatically"
                } else {
                    "⚡ Auto Reply ON — tap ⚡ Setup to allow Notification Access"
                }
            )
        } else if (draft.isNotBlank()) {
            updateStatus("Ready to type: \"${draft.take(42)}\"")
        }
    }

    private fun updateAutoReplyButtonUi() {
        val btn = autoReplyButton ?: return
        val notifOk = VisitronNotificationListenerService.isNotificationAccessEnabled(this)
        when {
            autoReplyEnabled && notifOk -> {
                btn.text = "⚡ Auto ON"
                btn.setTextColor(Color.parseColor("#34D399"))
                btn.background = roundedDrawable("#0C3B3E", "#34D399", 18f)
            }
            autoReplyEnabled -> {
                btn.text = "⚡ Setup"
                btn.setTextColor(Color.parseColor("#FBBF24"))
                btn.background = roundedDrawable("#3B290F", "#FBBF24", 18f)
            }
            else -> {
                btn.text = "⚡ Auto OFF"
                btn.setTextColor(Color.parseColor("#94A3B8"))
                btn.background = roundedDrawable("#1A2234", "#475569", 18f)
            }
        }
    }

    private fun updateStatus(message: String) {
        statusBannerView?.text = message
    }

    private fun makeActionPill(label: String, bgHex: String, textHex: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            isAllCaps = false
            text = label
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor(textHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), dp(2), dp(4), dp(2))
            minimumWidth = 0
            minWidth = 0
            minimumHeight = 0
            minHeight = dp(34)
            background = roundedDrawable(bgHex, textHex, 18f)
            setOnClickListener { onClick() }
        }
    }

    private fun pillParams(weight: Float): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, dp(34), weight).apply {
            setMargins(dp(2), 0, dp(2), 0)
        }
    }

    private fun roundedDrawable(fillHex: String, strokeHex: String, radiusDp: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}
