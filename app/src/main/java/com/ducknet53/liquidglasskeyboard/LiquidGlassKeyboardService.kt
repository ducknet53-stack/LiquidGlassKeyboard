package com.ducknet53.liquidglasskeyboard

import android.content.Context
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.util.Locale

class LiquidGlassKeyboardService : InputMethodService() {

    private lateinit var prefs: KeyboardPreferences
    private var shiftState = 0 // 0 = off, 1 = on (one shot), 2 = locked
    private var mode = Mode.LETTERS
    private var emojiOpen = false
    private var keysContainer: LinearLayout? = null
    private var emojiPanel: GridLayout? = null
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
        keysContainer = view.findViewById(R.id.keys_container)
        emojiPanel = view.findViewById(R.id.emoji_panel)
        emojiOpen = false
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

    private fun keyHeightPx(): Int {
        // Utility row (~44dp) + 4 rows + padding; clamp to a usable size.
        val perRow = (prefs.heightDp - 56) / 4
        return dpToPx(perRow.coerceIn(44, 64))
    }

    private fun buildKeyboard(context: Context) {
        val container = keysContainer ?: return
        container.removeAllViews()
        emojiPanel?.visibility = if (emojiOpen) View.VISIBLE else View.GONE
        container.visibility = if (emojiOpen) View.GONE else View.VISIBLE
        if (emojiOpen) return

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

    private fun buildUtilityRow(context: Context): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dpToPx(40)
            )
        }
        val langLabel = if (prefs.language == KeyboardPreferences.LANG_EN) "EN ⌄" else "TR ⌄"
        row.addView(makeKey(context, langLabel, weight = 1f, special = true, action = { toggleLanguage() }))
        row.addView(makeKey(context, "😀", weight = 1f, special = true, action = { toggleEmoji() }))
        // Spacer so the two controls sit on the left, like a glass toolbar.
        val spacer = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, dpToPx(40), 6f)
        }
        row.addView(spacer)
        val themeLabel = if (isDark()) "🌙" else "☀️"
        row.addView(makeKey(context, themeLabel, weight = 1f, special = true, action = { toggleTheme() }))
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
        val shiftLabel = if (shiftState == 2) "⇪" else "⇧"
        row.addView(makeKey(context, shiftLabel, weight = 1.5f, special = true, small = true, action = { onShift() }))
        for (letter in letters) {
            row.addView(makeLetterKey(context, letter))
        }
        row.addView(makeKey(context, "⌫", weight = 1.5f, special = true, action = { onBackspace() }, longAction = { onBackspaceWord() }))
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
        row.addView(makeKey(context, symbolsLabel, weight = 1.4f, special = true, small = true, action = { toggleSymbols() }))
        row.addView(makeKey(context, ",", weight = 1f, action = { commitText(",") }))
        row.addView(makeKey(context, " ", weight = 3.4f, action = { commitText(" ") }))
        row.addView(makeKey(context, ".", weight = 1f, action = { commitText(".") }))
        row.addView(makeKey(context, "⏎", weight = 1.6f, special = true, action = { onEnter() }))
        return row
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
        action: () -> Unit,
        longAction: (() -> Unit)? = null
    ): Button {
        val button = Button(context).apply {
            text = label
            textSize = if (small) 15f else 20f
            isAllCaps = false
            setTextColor(ContextCompat.getColor(context, R.color.key_text))
            background = ContextCompat.getDrawable(
                context,
                if (special) R.drawable.glass_special_key_selector else R.drawable.glass_key_selector
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
                setMargins(dpToPx(3), dpToPx(3), dpToPx(3), dpToPx(3))
            }
        }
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
        return button
    }

    private fun buildEmojiPanel(context: Context) {
        val panel = emojiPanel ?: return
        panel.removeAllViews()
        val back = TextView(context).apply {
            text = "⌨️"
            textSize = 22f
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

    private fun onBackspaceWord() {
        input()?.deleteSurroundingText(10, 0)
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
        buildKeyboard(themedContext())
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
        view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(60)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(70).start()
            }.start()
    }
}
