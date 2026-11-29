package com.ducknet53.liquidglasskeyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import java.util.Locale

class LiquidGlassKeyboardService : InputMethodService() {

    private lateinit var prefs: KeyboardPreferences
    private var shiftState = 0 // 0 = off, 1 = on (one shot), 2 = locked
    private var mode = Mode.LETTERS
    private var emojiOpen = false
    private var clipboardOpen = false
    private var keysContainer: LinearLayout? = null
    private var emojiPanel: GridLayout? = null
    private var clipboardPanel: LinearLayout? = null
    private var clipboardItems: LinearLayout? = null
    private var rootView: View? = null

    private enum class Mode { LETTERS, SYMBOLS }

    override fun onCreate() {
        super.onCreate()
        prefs = KeyboardPreferences(this)
    }

    override fun onCreateInputView(): View {
        val themed = themedContext()
        val inflater = LayoutInflater.from(themed)
        val view = inflater.inflate(R.layout.keyboard_view, null)
        rootView = view
        applyNavBarPadding(view)
        keysContainer = view.findViewById(R.id.keys_container)
        emojiPanel = view.findViewById(R.id.emoji_panel)
        clipboardPanel = view.findViewById(R.id.clipboard_panel)
        clipboardItems = view.findViewById(R.id.clipboard_items)
        view.findViewById<Button>(R.id.clipboard_clear)?.setOnClickListener {
            prefs.clearClipboardHistory()
            refreshClipboardItems()
        }
        view.findViewById<Button>(R.id.clipboard_back)?.setOnClickListener { toggleClipboard() }
        emojiOpen = false
        clipboardOpen = false
        mode = Mode.LETTERS
        shiftState = 0
        buildEmojiPanel(themed)
        buildKeyboard(themed)
        return view
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Rebuild so a height / theme / language change in the app takes effect.
        rootView?.let { buildKeyboard(themedContext()) }
    }

    // ---- Theme -------------------------------------------------------------

    private fun isDark(): Boolean = when (prefs.theme) {
        KeyboardPreferences.THEME_DARK -> true
        KeyboardPreferences.THEME_LIGHT -> false
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun themedContext(): Context {
        return try {
            val config = Configuration(resources.configuration)
            val night = if (isDark()) {
                Configuration.UI_MODE_NIGHT_YES
            } else {
                Configuration.UI_MODE_NIGHT_NO
            }
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            createConfigurationContext(config)
        } catch (_: Exception) {
            this
        }
    }

    // ---- Building the keyboard --------------------------------------------

    private fun dpToPx(dp: Int): Int =
        (dp * resources.displayMetrics.density).toInt()

    /** Keyboard height actually used: the user's setting, capped to 42% of the
     *  device's usable screen height so rows can never overflow the screen,
     *  on any screen size or Android version. */
    private fun effectiveHeightDp(): Int {
        val screenDp = (resources.displayMetrics.heightPixels / resources.displayMetrics.density).toInt()
        val cap = (screenDp * 0.45).toInt()
        return prefs.heightDp.coerceAtMost(cap).coerceIn(180, 360)
    }

    private fun keyHeightPx(): Int {
        // Utility row (32dp) + 4 rows + top/bottom padding + nav-bar reserve.
        // Clamped so rows always fit inside the effective keyboard height.
        // Taller keys (48..60dp) are easier to hit than the old 44..56dp.
        val perRow = (effectiveHeightDp() - 56) / 4
        return dpToPx(perRow.coerceIn(48, 60))
    }

    /**
     * Gesture navigation / system nav bar area: the IME window sits above it,
     * but on gesture devices the bottom rows were flush with the screen edge.
     * Reserve the nav-bar inset as extra bottom padding so the space row
     * never collides with the gesture area. Falls back to the system
     * navigation_bar_height dimen on API < 30.
     */
    private fun applyNavBarPadding(view: View) {
        val baseBottomPx = dpToPx(10)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.setOnApplyWindowInsetsListener { v, insets ->
                val navBar = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
                v.setPadding(dpToPx(4), dpToPx(6), dpToPx(4), baseBottomPx + navBar)
                insets
            }
        } else {
            val resId = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            val navBar = if (resId > 0) resources.getDimensionPixelSize(resId) else 0
            view.setPadding(dpToPx(4), dpToPx(6), dpToPx(4), baseBottomPx + navBar)
        }
    }

    private fun buildKeyboard(context: Context) {
        val container = keysContainer ?: return
        container.removeAllViews()
        emojiPanel?.visibility = if (emojiOpen) View.VISIBLE else View.GONE
        clipboardPanel?.visibility = if (clipboardOpen) View.VISIBLE else View.GONE
        container.visibility = if (emojiOpen || clipboardOpen) View.GONE else View.VISIBLE
        if (emojiOpen || clipboardOpen) return

        container.addView(buildUtilityRow(context))

        if (mode == Mode.LETTERS) {
            val rows = KeyboardLayouts.lettersFor(prefs.language)
            container.addView(buildLetterRow(context, rows[0]))
            container.addView(buildLetterRow(context, rows[1]))
            container.addView(buildBottomLetterRow(context, rows[2]))
        } else {
            for (row in KeyboardLayouts.symbols) {
                container.addView(buildLetterRow(context, row))
            }
        }
        container.addView(buildSpaceRow(context))
    }

    /** Top toolbar, like the reference: bare icons on the glass surface,
     *  no key backgrounds — only controls that really do something. */
    private fun buildUtilityRow(context: Context): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dpToPx(36)
            )
        }
        val langLabel = if (prefs.language == KeyboardPreferences.LANG_EN) "EN" else "TR"
        row.addView(makeKey(context, langLabel, weight = 1.2f, small = true, toolbar = true, action = { toggleLanguage() }))
        row.addView(makeIconKey(context, R.drawable.ic_emoji, weight = 1f, toolbar = true, action = { toggleEmoji() }))
        row.addView(makeIconKey(context, R.drawable.ic_clipboard, weight = 1f, toolbar = true, action = { toggleClipboard() }))
        row.addView(makeIconKey(context, R.drawable.ic_settings, weight = 1f, toolbar = true, action = { openSettings() }))
        val spacer = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, dpToPx(36), 2.8f)
        }
        row.addView(spacer)
        val themeIcon = if (isDark()) R.drawable.ic_moon else R.drawable.ic_sun
        row.addView(makeIconKey(context, themeIcon, weight = 1f, toolbar = true, action = { toggleTheme() }))
        return row
    }

    private fun buildLetterRow(context: Context, letters: List<String>): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                keyHeightPx()
            )
        }
        for (letter in letters) {
            row.addView(makeLetterKey(context, letter))
        }
        return row
    }

    private fun buildBottomLetterRow(context: Context, letters: List<String>): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                keyHeightPx()
            )
        }
        val shiftIcon = if (shiftState == 2) R.drawable.ic_shift_lock else R.drawable.ic_shift
        // Shift turns lavender while it is on / locked, like the reference.
        row.addView(makeIconKey(context, shiftIcon, weight = 1.5f, accent = shiftState > 0, action = { onShift() }))
        for (letter in letters) {
            row.addView(makeLetterKey(context, letter))
        }
        row.addView(makeIconKey(context, R.drawable.ic_backspace, weight = 1.5f, action = { onBackspace() }, longAction = { onBackspaceWord() }))
        return row
    }

    private fun buildSpaceRow(context: Context): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                keyHeightPx()
            )
        }
        val symbolsLabel = if (mode == Mode.SYMBOLS) "ABC" else "?123"
        row.addView(makeKey(context, symbolsLabel, weight = 1.2f, special = true, small = true, action = { toggleSymbols() }))
        // Globe opens the system keyboard picker (switch to another keyboard).
        row.addView(makeIconKey(context, R.drawable.ic_globe, weight = 1f, action = { showInputMethodPicker() }))
        row.addView(makeKey(context, ",", weight = 0.9f, action = { commitText(",") }))
        // Space bar shows the current language, like the reference.
        val spaceLabel = if (prefs.language == KeyboardPreferences.LANG_EN) "English" else "Türkçe"
        row.addView(
            makeKey(
                context, spaceLabel, weight = 2.8f, labelSizeSp = 13f, bold = true,
                textColorRes = R.color.key_text_muted, action = { commitText(" ") }
            )
        )
        row.addView(makeKey(context, ".", weight = 0.9f, action = { commitText(".") }))
        row.addView(makeIconKey(context, R.drawable.ic_enter, weight = 1.4f, accent = true, action = { onEnter() }))
        return row
    }

    private fun showInputMethodPicker() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }

    private fun makeLetterKey(context: Context, letter: String): Button {
        val locale = if (prefs.language == KeyboardPreferences.LANG_EN) {
            Locale.ENGLISH
        } else {
            Locale("tr", "TR")
        }
        val label = if (shiftState > 0 || mode == Mode.SYMBOLS) {
            letter.uppercase(locale)
        } else {
            letter
        }
        // Symbols are already symbols; uppercase() is a no-op for them.
        return makeKey(context, label, weight = 1f, action = {
            commitText(if (shiftState > 0) letter.uppercase(locale) else letter)
            if (shiftState == 1) {
                shiftState = 0
                buildKeyboard(themedContext())
            }
        })
    }

    private fun makeKey(
        context: Context,
        label: String,
        weight: Float,
        special: Boolean = false,
        small: Boolean = false,
        toolbar: Boolean = false,
        labelSizeSp: Float = 0f,
        bold: Boolean = false,
        textColorRes: Int = R.color.key_text,
        action: () -> Unit,
        longAction: (() -> Unit)? = null
    ): Button {
        val button = Button(context).apply {
            text = label
            textSize = when {
                labelSizeSp > 0f -> labelSizeSp
                small -> 15f
                else -> 20f
            }
            isAllCaps = false
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, textColorRes))
            // Soft shadow keeps the letter readable on the translucent glass.
            setShadowLayer(2f, 0f, 1f, ContextCompat.getColor(context, R.color.key_shadow))
            // Toolbar keys are bare icons/text on the glass surface, like the
            // reference; regular keys get the glass body plus a soft drop shadow.
            background = if (toolbar) {
                null
            } else {
                ContextCompat.getDrawable(
                    context,
                    if (special) R.drawable.glass_special_key_selector else R.drawable.glass_key_selector
                )
            }
            if (!toolbar) elevation = dpToPx(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
                setMargins(dpToPx(2), dpToPx(2), dpToPx(2), dpToPx(2))
            }
        }
        bindKey(button, action, longAction)
        return button
    }

    /** Icon key: a real vector drawable, centred, fixed size — never an emoji glyph. */
    private fun makeIconKey(
        context: Context,
        @DrawableRes iconRes: Int,
        weight: Float,
        special: Boolean = true,
        accent: Boolean = false,
        toolbar: Boolean = false,
        action: () -> Unit,
        longAction: (() -> Unit)? = null
    ): Button {
        val button = Button(context).apply {
            text = ""
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(context, R.color.key_text))
            background = when {
                toolbar -> null
                accent -> ContextCompat.getDrawable(context, R.drawable.glass_accent_key_selector)
                special -> ContextCompat.getDrawable(context, R.drawable.glass_special_key_selector)
                else -> ContextCompat.getDrawable(context, R.drawable.glass_key_selector)
            }
            if (!toolbar) elevation = dpToPx(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
                setMargins(dpToPx(2), dpToPx(2), dpToPx(2), dpToPx(2))
            }
        }
        val tintRes = if (accent) R.color.accent_key_text else R.color.key_text
        val iconSize = dpToPx(if (toolbar) 22 else 26)
        val icon: Drawable? = ContextCompat.getDrawable(context, iconRes)?.mutate()?.apply {
            DrawableCompat.setTint(this, ContextCompat.getColor(context, tintRes))
            setBounds(0, 0, iconSize, iconSize)
        }
        button.setCompoundDrawables(icon, null, null, null)
        bindKey(button, action, longAction)
        return button
    }

    private fun bindKey(button: Button, action: () -> Unit, longAction: (() -> Unit)?) {
        button.setOnClickListener {
            vibrate()
            animatePress(button)
            action()
        }
        if (longAction != null) {
            button.setOnLongClickListener {
                vibrate()
                longAction()
                true
            }
        }
    }

    private fun buildEmojiPanel(context: Context) {
        val panel = emojiPanel ?: return
        panel.removeAllViews()
        val back = TextView(context).apply {
            text = "ABC"
            textSize = 16f
            setTextColor(ContextCompat.getColor(context, R.color.key_text))
            gravity = android.view.Gravity.CENTER
            setOnClickListener { toggleEmoji() }
        }
        panel.addView(back)
        for (emoji in KeyboardLayouts.emojis) {
            val view = TextView(context).apply {
                text = emoji
                textSize = 24f
                gravity = android.view.Gravity.CENTER
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dpToPx(40)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
                setOnClickListener {
                    vibrate()
                    commitText(emoji)
                }
            }
            panel.addView(view)
        }
    }

    // ---- Actions -----------------------------------------------------------

    private fun input(): InputConnection? = currentInputConnection

    private fun commitText(text: String) {
        input()?.commitText(text, 1)
    }

    private fun onBackspace() {
        input()?.deleteSurroundingText(1, 0)
    }

    /** Long-press backspace: delete the whole word before the cursor. */
    private fun onBackspaceWord() {
        val ic = input() ?: return
        val before = try {
            ic.getTextBeforeCursor(50, 0)?.toString() ?: ""
        } catch (_: Exception) {
            ""
        }
        if (before.isEmpty()) {
            onBackspace()
            return
        }
        val trimmed = before.trimEnd()
        val lastSpace = trimmed.lastIndexOf(' ')
        val wordLength = if (lastSpace == -1) trimmed.length else trimmed.length - lastSpace - 1
        val trailingSpaces = before.length - trimmed.length
        ic.deleteSurroundingText(wordLength + trailingSpaces, 0)
    }

    private fun onEnter() {
        val ic = input() ?: return
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }

    private fun onShift() {
        shiftState = when (shiftState) {
            0 -> 1
            1 -> 2
            else -> 0
        }
        buildKeyboard(themedContext())
    }

    private fun toggleSymbols() {
        mode = if (mode == Mode.SYMBOLS) Mode.LETTERS else Mode.SYMBOLS
        shiftState = 0
        buildKeyboard(themedContext())
    }

    private fun toggleLanguage() {
        prefs.language = if (prefs.language == KeyboardPreferences.LANG_EN) {
            KeyboardPreferences.LANG_TR
        } else {
            KeyboardPreferences.LANG_EN
        }
        shiftState = 0
        buildKeyboard(themedContext())
    }

    private fun toggleEmoji() {
        emojiOpen = !emojiOpen
        if (emojiOpen) clipboardOpen = false
        buildKeyboard(themedContext())
    }

    private fun toggleClipboard() {
        clipboardOpen = !clipboardOpen
        if (clipboardOpen) {
            emojiOpen = false
            refreshClipboardItems()
        }
        buildKeyboard(themedContext())
    }

    /**
     * Clipboard is read ONLY when the user taps the clipboard key (explicit
     * action). Android 12+ shows its own access notice for this. The current
     * clip is added to the local history (max 10, private SharedPreferences);
     * Android itself only ever exposes the single current item.
     */
    private fun refreshClipboardItems() {
        val container = clipboardItems ?: return
        container.removeAllViews()
        val context = themedContext()
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val text = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
            if (!text.isNullOrBlank()) prefs.addClipboardItem(text)
        } catch (_: Exception) {
            // Clipboard access denied / unavailable: show stored history only.
        }
        val history = prefs.getClipboardHistory()
        if (history.isEmpty()) {
            container.addView(TextView(context).apply {
                setText(R.string.clipboard_empty)
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, R.color.key_text))
                setPadding(dpToPx(8), dpToPx(12), dpToPx(8), dpToPx(8))
            })
            return
        }
        for (item in history) {
            container.addView(Button(context).apply {
                text = item
                textSize = 15f
                isAllCaps = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(ContextCompat.getColor(context, R.color.key_text))
                background = ContextCompat.getDrawable(context, R.drawable.glass_key_selector)
                setPadding(dpToPx(10), dpToPx(8), dpToPx(10), dpToPx(8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, dpToPx(3), 0, dpToPx(3)) }
                setOnClickListener {
                    vibrate()
                    commitText(item)
                    clipboardOpen = false
                    buildKeyboard(themedContext())
                }
            })
        }
    }

    private fun openSettings() {
        try {
            requestHideSelf(0)
        } catch (_: Exception) {
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun toggleTheme() {
        prefs.theme = if (isDark()) {
            KeyboardPreferences.THEME_LIGHT
        } else {
            KeyboardPreferences.THEME_DARK
        }
        buildKeyboard(themedContext())
    }

    private fun vibrate() {
        if (!prefs.vibrationEnabled) return
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(15, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(15)
            }
        } catch (_: Exception) {
            // Vibration is best-effort; never break typing.
        }
    }

    private fun animatePress(view: View) {
        // Softer, deeper press: scale down with a light glow from the
        // pressed-state drawable, then spring back.
        view.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }.start()
    }
}
